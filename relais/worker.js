/**
 * Relais d'IA de CO-PILOTE (Cloudflare Worker) pour la commande « aide ».
 * - La clé éventuelle (GROQ_KEY) est un secret du Worker : elle n'est jamais dans l'application.
 * - N'accepte que { question, langue, version, fonctions, categories } : aucun agenda, aucune tâche.
 * - Fournisseur principal : Workers AI (modèle ouvert, quota gratuit, sans clé) ; repli : Groq.
 * - Limite : 20 appels par appareil et par jour ; délai court.
 */
const MAX_PAR_JOUR = 20;
const DELAI_MS = 8000;
const MODELE_CF = "@cf/meta/llama-3.1-8b-instruct";
const MODELE_GROQ = "llama-3.1-8b-instant";

export default {
  async fetch(requete, env) {
    if (requete.method !== "POST") return reponse({ erreur: "méthode" }, 405);
    const appareil = (requete.headers.get("X-Appareil") || "").slice(0, 64);
    if (!/^[0-9a-f-]{36}$/.test(appareil)) return reponse({ erreur: "appareil" }, 400);
    if (!(await autorise(env, appareil))) return reponse({ erreur: "quota" }, 429);

    let corps;
    try { corps = await requete.json(); } catch { return reponse({ erreur: "json" }, 400); }
    const question = String(corps.question || "").slice(0, 300);
    const fonctions = liste(corps.fonctions, 30, 200);
    const categories = liste(corps.categories, 300, 80);
    if (!question || fonctions.length === 0) return reponse({ erreur: "contenu" }, 400);

    const messages = [
      {
        role: "system",
        content:
          "Tu es l'aide de CO-PILOTE, secrétaire numérique sur téléphone. Réponds en français simple, " +
          "en 5 phrases au plus. Ne décris QUE les fonctions de la liste fournie ; ne promets rien d'autre. " +
          "Ne demande aucune donnée personnelle.",
      },
      {
        role: "user",
        content:
          `Question : ${question}\nFonctions réelles :\n- ${fonctions.join("\n- ")}\n` +
          `Thèmes de questions possibles : ${[...new Set(categories)].slice(0, 40).join(", ")}`,
      },
    ];
    const texte = (await workersAI(env, messages)) || (await groq(env, messages));
    return texte ? reponse({ texte }) : reponse({ erreur: "indisponible" }, 503);
  },
};

function liste(v, max, long) {
  return Array.isArray(v) ? v.slice(0, max).map((x) => String(x).slice(0, long)) : [];
}

async function autorise(env, appareil) {
  if (!env.LIMITES) return true;
  const cle = `${appareil}:${new Date().toISOString().slice(0, 10)}`;
  const n = parseInt((await env.LIMITES.get(cle)) || "0", 10);
  if (n >= MAX_PAR_JOUR) return false;
  await env.LIMITES.put(cle, String(n + 1), { expirationTtl: 172800 });
  return true;
}

async function workersAI(env, messages) {
  if (!env.AI) return null;
  try {
    const r = await Promise.race([
      env.AI.run(MODELE_CF, { messages, max_tokens: 300 }),
      new Promise((_, rejet) => setTimeout(() => rejet(new Error("délai")), DELAI_MS)),
    ]);
    return (r && r.response && r.response.trim()) || null;
  } catch { return null; }
}

async function groq(env, messages) {
  if (!env.GROQ_KEY) return null;
  try {
    const r = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: { Authorization: `Bearer ${env.GROQ_KEY}`, "Content-Type": "application/json" },
      body: JSON.stringify({ model: MODELE_GROQ, messages, max_tokens: 300 }),
      signal: AbortSignal.timeout(DELAI_MS),
    });
    if (!r.ok) return null;
    const j = await r.json();
    return j.choices?.[0]?.message?.content?.trim() || null;
  } catch { return null; }
}

function reponse(objet, statut = 200) {
  return new Response(JSON.stringify(objet), {
    status: statut,
    headers: { "Content-Type": "application/json; charset=utf-8" },
  });
}
