// La sonnette de CO-PILOTE : appelée par la base à chaque enveloppe déposée, elle envoie par Firebase un signal vide
// au téléphone qui l'attend. Elle ne connaît ni la tâche, ni les noms.
//
// Secret attendu : FIREBASE_COMPTE, le fichier JSON du compte de service Firebase. Jamais dans git ni dans l'application.

type Compte = { project_id: string; client_email: string; private_key: string };

const compte: Compte | null = JSON.parse(Deno.env.get("FIREBASE_COMPTE") ?? "null");
const base = Deno.env.get("SUPABASE_URL")!;
const cleServeur = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ??
  JSON.parse(Deno.env.get("SUPABASE_SECRET_KEYS") ?? "{}").default;

let acces: { jeton: string; fin: number } | null = null;

const base64 = (o: Uint8Array) =>
  btoa(String.fromCharCode(...o)).replaceAll("+", "-").replaceAll("/", "_").replaceAll("=", "");
const texte = (o: unknown) => base64(new TextEncoder().encode(JSON.stringify(o)));

/** Autorisation Google valable une heure, gardée tant que la fonction reste chargée. */
async function autorisation(c: Compte): Promise<string> {
  const maintenant = Math.floor(Date.now() / 1000);
  if (acces && acces.fin > maintenant + 60) return acces.jeton;
  const pem = c.private_key.replace(/-----[^-]+-----/g, "").replace(/\s/g, "");
  const cle = await crypto.subtle.importKey(
    "pkcs8",
    Uint8Array.from(atob(pem), (x) => x.charCodeAt(0)),
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["sign"],
  );
  const demande = `${texte({ alg: "RS256", typ: "JWT" })}.${
    texte({
      iss: c.client_email,
      scope: "https://www.googleapis.com/auth/firebase.messaging",
      aud: "https://oauth2.googleapis.com/token",
      iat: maintenant,
      exp: maintenant + 3600,
    })
  }`;
  const signature = await crypto.subtle.sign("RSASSA-PKCS1-v1_5", cle, new TextEncoder().encode(demande));
  const r = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: `${demande}.${base64(new Uint8Array(signature))}`,
    }),
  });
  if (!r.ok) throw new Error(`autorisation refusée (${r.status})`);
  const j = await r.json();
  acces = { jeton: j.access_token, fin: maintenant + j.expires_in };
  return acces.jeton;
}

async function appeler(fonction: string, corps: unknown): Promise<unknown> {
  const entetes: Record<string, string> = { "Content-Type": "application/json", apikey: cleServeur };
  if (!cleServeur.startsWith("sb_")) entetes.Authorization = `Bearer ${cleServeur}`;
  const r = await fetch(`${base}/rest/v1/rpc/${fonction}`, {
    method: "POST",
    headers: entetes,
    body: JSON.stringify(corps),
  });
  if (!r.ok) throw new Error(`${fonction} : ${r.status}`);
  return r.status === 204 ? null : await r.json();
}

Deno.serve(async (requete) => {
  const id = (await requete.json().catch(() => null))?.id;
  if (!Number.isSafeInteger(id)) return new Response(null, { status: 400 });
  if (!compte) return new Response(null, { status: 503 });
  try {
    const jeton = await appeler("a_sonner", { p_id: id });
    if (typeof jeton !== "string") return new Response(null, { status: 204 });
    const r = await fetch(`https://fcm.googleapis.com/v1/projects/${compte.project_id}/messages:send`, {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${await autorisation(compte)}` },
      body: JSON.stringify({
        message: {
          token: jeton,
          data: { courrier: "1" },
          android: { priority: "high", ttl: "86400s", collapse_key: "courrier" },
        },
      }),
    });
    // Application désinstallée ou jeton remplacé : on oublie ce jeton.
    if (r.status === 404) await appeler("jeton_perdu", { p_jeton: jeton });
    else if (!r.ok) console.error(`Firebase : ${r.status}`);
    else await r.body?.cancel();
  } catch (e) {
    console.error(e instanceof Error ? e.message : "échec");
  }
  // Même réponse dans tous les cas : un curieux n'apprend rien.
  return new Response(null, { status: 204 });
});
