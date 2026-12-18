// Pont JNI minimal vers llama.cpp : charger un modèle GGUF, compléter un texte sous grammaire GBNF.
// Aucune donnée n'est gardée entre deux appels (un contexte neuf par demande), rien n'est écrit sur disque.
#include <android/log.h>
#include <jni.h>
#include <algorithm>
#include <chrono>
#include <mutex>
#include <string>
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

int nb_threads() {
    const int coeurs = (int) sysconf(_SC_NPROCESSORS_ONLN);
    return std::max(1, std::min(2, coeurs - 2));
}

std::string texte(JNIEnv *env, jstring s) {
    const char *c = env->GetStringUTFChars(s, nullptr);
    std::string r(c);
    env->ReleaseStringUTFChars(s, c);
    return r;
}

// Évalue la durée d'un appel : retourne la phrase générée, ou chaîne vide en cas d'échec (code dans `erreur`).
std::string generer(const std::string &invite, const std::string &grammaire, int max_jetons, int delai_ms, int &erreur) {
    erreur = 0;
    Horloge::time_point echeance = Horloge::now() + std::chrono::milliseconds(delai_ms);
    // Priorité basse : les threads de calcul héritent de celle-ci, l'interface et le système restent fluides.
    setpriority(PRIO_PROCESS, 0, 10);
    llama_context_params cp = llama_context_default_params();
    cp.n_ctx = TAILLE_CONTEXTE;
    cp.n_batch = TAILLE_LOT;
    cp.n_ubatch = TAILLE_LOT;
    cp.n_threads = nb_threads();
    cp.n_threads_batch = nb_threads();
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

    std::string sortie;
    llama_pos pos = (llama_pos) jetons.size();
    for (int k = 0; k < max_jetons; k++) {
        const llama_token t = common_sampler_sample(echantillonneur, ctx, -1);
        common_sampler_accept(echantillonneur, t, true);
        if (llama_vocab_is_eog(vocab, t)) break;
        if (delai_depasse(&echeance)) { erreur = 6; break; }
        sortie += common_token_to_piece(vocab, t, false);
        lot.clear();
        lot.add(t, pos++, 0, true);
        if (llama_process(ctx, LLAMA_PROCESS_TYPE_DECODE, lot.get()) != 0) { erreur = 5; break; }
    }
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
