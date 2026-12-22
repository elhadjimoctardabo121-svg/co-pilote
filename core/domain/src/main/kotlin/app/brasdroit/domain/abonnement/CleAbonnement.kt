package app.brasdroit.domain.abonnement

/**
 * Clé PUBLIQUE des codes d'abonnement (ECDSA P-256, forme X.509 en base 64). Elle vérifie les codes et ne permet
 * pas d'en fabriquer : ce n'est pas un secret. Le générateur s'en sert pour vérifier chaque code qu'il signe.
 * La clé privée correspondante n'existe que dans cle-abonnement.properties (hors de git), lue par le générateur.
 * Créée par scripts/creer-cle-abonnement.sh.
 */
object CleAbonnement {
    const val PUBLIQUE =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEGxnDeTDMazdAD0hT4bPac5U2rzd9f0U5Hf6grcZo5IfNMV47VJzvecpGzSpgip9N" +
            "NcTZ7oumoOx2oP4xmx+mNQ=="
}
