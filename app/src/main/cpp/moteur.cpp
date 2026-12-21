// Pont JNI minimal vers llama.cpp : charger un modèle GGUF, compléter un texte sous grammaire GBNF.
// Aucune donnée n'est gardée entre deux appels (un contexte neuf par demande), rien n'est écrit sur disque.
#include <android/log.h>
#include <jni.h>
#include <algorithm>
#include <chrono>
#include <cstdlib>
#include <fstream>
#include <sched.h>
#include <sys/system_properties.h>
#include <mutex>
#include <string>
#include <vector>
#include <sys/resource.h>
#include <unistd.h>

#include "common.h"
#include "llama.h"
#include "sampling.h"

#define TAG "BrasDroitLlm"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

namespace {
std::mutex g_verrou;
llama_model *g_modele = nullptr;
bool g_backend_pret = false;

constexpr int TAILLE_CONTEXTE = 1024;
constexpr int TAILLE_LOT = 256;

using Horloge = std::chrono::steady_clock;

// Échéance de la demande en cours : au-delà, le calcul est interrompu (même au milieu de la lecture de l'invite).
bool delai_depasse(void *donnees) {
    return Horloge::now() > *static_cast<Horloge::time_point *>(donnees);
}

// Les cœurs les plus rapides (fréquence maximale la plus haute). Sur un processeur big.LITTLE, mêler cœurs rapides et
// lents ralentit tout : le travail est partagé à parts égales et chacun attend le plus lent.
cpu_set_t coeurs_rapides(int &nombre) {
    const int coeurs = (int) sysconf(_SC_NPROCESSORS_CONF);
    std::vector<long> freq(coeurs, 0);
    long max = 0;
    for (int c = 0; c < coeurs; c++) {
        std::ifstream f("/sys/devices/system/cpu/cpu" + std::to_string(c) + "/cpufreq/cpuinfo_max_freq");
        if (f >> freq[c]) max = std::max(max, freq[c]);
    }
    cpu_set_t ens;
    CPU_ZERO(&ens);
    nombre = 0;
    for (int c = 0; c < coeurs && max > 0; c++) {
        if (freq[c] == max) { CPU_SET(c, &ens); nombre++; }
    }
    return ens;
}

// Réglage de mesure, posé par adb (`setprop debug.copilote.fils 6`) : 0 s'il est absent ou invalide.
int propriete(const char *nom) {
    char valeur[PROP_VALUE_MAX] = {0};
    if (__system_property_get(nom, valeur) <= 0) return 0;
    return std::max(0, std::min(16, atoi(valeur)));
}

// Par défaut : tous les cœurs sauf deux, au plus quatre (mesuré sur Helio G99 : 4 fils mêlés valent mieux que les
// 2 seuls gros cœurs). Le découpage du calcul de llama.cpp répartit le travail entre fils inégaux.
int nb_threads(int rapides) {
    const int force = propriete("debug.copilote.fils");
    if (force > 0) return force;
    if (rapides >= 2) return std::min(4, rapides);
    const int coeurs = (int) sysconf(_SC_NPROCESSORS_ONLN);
    return std::max(1, std::min(4, coeurs - 2));
}

std::string texte(JNIEnv *env, jstring s) {
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string r(c);
    env->ReleaseStringUTFChars(s, c);
    return r;
}

// Évalue la durée d'un appel : retourne la phrase générée, ou chaîne vide en cas d'échec (code dans `erreur`).
std::string calculer(const std::string &invite, const std::string &grammaire, int max_jetons,
                     Horloge::time_point &echeance, int fils, int &erreur);

std::string generer(const std::string &invite, const std::string &grammaire, int max_jetons, int delai_ms, int &erreur) {
    erreur = 0;
    Horloge::time_point echeance = Horloge::now() + std::chrono::milliseconds(delai_ms);
    // Priorité presque normale : quelqu'un attend la réponse. Les threads de calcul héritent de celle-ci.
    setpriority(PRIO_PROCESS, 0, 2);
    // Les fils de calcul naissent du fil appelant et héritent de son affinité : on la restreint le temps de l'appel.
    int rapides = 0;
    const cpu_set_t ens = coeurs_rapides(rapides);
    cpu_set_t avant;
    const bool epingle = propriete("debug.copilote.epingle") == 1 && rapides >= 2 && sched_getaffinity(0, sizeof(avant), &avant) == 0 &&
                         sched_setaffinity(0, sizeof(ens), &ens) == 0;
    const int fils = nb_threads(epingle ? rapides : 0);
    std::string sortie = calculer(invite, grammaire, max_jetons, echeance, fils, erreur);
    if (epingle) sched_setaffinity(0, sizeof(avant), &avant);
    return sortie;
}

std::string calculer(const std::string &invite, const std::string &grammaire, int max_jetons,
                     Horloge::time_point &echeance, int fils, int &erreur) {
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = TAILLE_CONTEXTE;
    cp.n_batch = TAILLE_LOT;
    cp.n_ubatch = TAILLE_LOT;
    cp.n_threads = fils;
    cp.n_threads_batch = fils;
    llama_context *ctx = llama_init_from_model(g_modele, cp);
    if (!ctx) { erreur = 1; return ""; }
    llama_set_abort_callback(ctx, delai_depasse, &echeance);

    const llama_vocab *vocab = llama_model_get_vocab(g_modele);
    std::vector<llama_token> jetons = common_tokenize(vocab, invite, false, true);
    if (jetons.empty() || (int) jetons.size() + max_jetons >= TAILLE_CONTEXTE) {
        llama_free(ctx);
        erreur = 2;
        return "";
    }

    common_params_sampling sp;
    sp.temp = 0.0f;  // glouton : même phrase, même réponse
    sp.top_k = 1;
    sp.grammar = common_grammar(COMMON_GRAMMAR_TYPE_USER, grammaire);
    common_sampler *echantillonneur = common_sampler_init(g_modele, sp);
    if (!echantillonneur) { llama_free(ctx); erreur = 3; return ""; }

    const auto debut_invite = Horloge::now();
    common_batch lot(ctx);
    // Lecture de l'invite par paquets ; les sorties (logits) ne sont demandées que pour le dernier jeton.
    for (size_t i = 0; i < jetons.size(); i += TAILLE_LOT) {
        const size_t n = std::min((size_t) TAILLE_LOT, jetons.size() - i);
        lot.clear();
        for (size_t j = 0; j < n; j++) {
            lot.add(jetons[i + j], (llama_pos) (i + j), 0, i + j == jetons.size() - 1);
        }
        if (llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, lot.get()) != 0) {
            common_sampler_free(echantillonneur);
            llama_free(ctx);
            erreur = 4;
            return "";
        }
    }

    const auto fin_invite = Horloge::now();
    LOGI("invite : %d jetons en %lld ms (%d fils)", (int) jetons.size(),
         (long long) std::chrono::duration_cast<std::chrono::milliseconds>(fin_invite - debut_invite).count(),
         fils);
    std::string sortie;
    int produits = 0;
    llama_pos pos = (llama_pos) jetons.size();
    for (int k = 0; k < max_jetons; k++) {
        const llama_token t = common_sampler_sample(echantillonneur, ctx, -1);
        common_sampler_accept(echantillonneur, t, true);
        if (llama_vocab_is_eog(vocab, t)) break;
        if (delai_depasse(&echeance)) { erreur = 6; break; }
        sortie += common_token_to_piece(vocab, t, false);
        produits++;
        lot.clear();
        lot.add(t, pos++, 0, true);
        if (llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, lot.get()) != 0) { erreur = 5; break; }
    }
    LOGI("génération : %d jetons en %lld ms", produits,
         (long long) std::chrono::duration_cast<std::chrono::milliseconds>(Horloge::now() - fin_invite).count());
    common_sampler_free(echantillonneur);
    llama_free(ctx);
    return erreur == 0 ? sortie : "";
}
}  // namespace

extern "C" JNIEXPORT jint JNICALL
Java_app_brasdroit_langage_PontLlama_charger(JNIEnv *env, jobject, jstring chemin) {
    std::lock_guard<std::mutex> garde(g_verrou);
    if (!g_backend_pret) { llama_backend_init(); g_backend_pret = true; }
    if (g_modele) { llama_model_free(g_modele); g_modele = nullptr; }
    llama_model_params mp = llama_model_default_params();
    mp.n_gpu_layers = 0;
    const std::string c = texte(env, chemin);
    g_modele = llama_model_load_from_file(c.c_str(), mp);
    if (!g_modele) { LOGE("chargement impossible"); return 1; }
    LOGI("modèle chargé");
    return 0;
}

// Retourne null si aucun modèle n'est chargé ou si la génération échoue ; le code d'erreur est dans le journal.
extern "C" JNIEXPORT jstring JNICALL
Java_app_brasdroit_langage_PontLlama_completer(JNIEnv *env, jobject, jstring invite, jstring grammaire, jint max_jetons, jint delai_ms) {
    std::lock_guard<std::mutex> garde(g_verrou);
    if (!g_modele) return nullptr;
    int erreur = 0;
    const std::string r = generer(texte(env, invite), texte(env, grammaire), max_jetons, delai_ms, erreur);
    if (erreur != 0) { LOGE("génération en échec, code %d", erreur); return nullptr; }
    return env->NewStringUTF(r.c_str());
}

extern "C" JNIEXPORT void JNICALL
Java_app_brasdroit_langage_PontLlama_liberer(JNIEnv *, jobject) {
    std::lock_guard<std::mutex> garde(g_verrou);
    if (g_modele) { llama_model_free(g_modele); g_modele = nullptr; }
}

extern "C" JNIEXPORT jstring JNICALL
Java_app_brasdroit_langage_PontLlama_infoSysteme(JNIEnv *env, jobject) {
    return env->NewStringUTF(llama_print_system_info());
}
