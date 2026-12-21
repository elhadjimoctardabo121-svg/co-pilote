package app.brasdroit.feature.demarrage

/**
 * Famille du téléphone, lue dans le nom du fabricant. Seules les marques qui retiennent les applications
 * au démarrage ont une ligne « démarrage automatique » : ailleurs, l'assistant ne la montre pas.
 */
enum class Marque(
    val nom: String,
    val demarrage: String?,
) {
    TRANSSION(
        "Tecno, Infinix ou itel",
        "HiOS bloque les applications au redémarrage : activez CO-PILOTE dans « Démarrage automatique ».",
    ),
    XIAOMI(
        "Xiaomi, Redmi ou Poco",
        "MIUI bloque les applications au redémarrage : activez CO-PILOTE dans « Démarrage automatique ».",
    ),
    SAMSUNG(
        "Samsung",
        "Dans Batterie, vérifiez que CO-PILOTE n'est pas dans « Applications en veille ».",
    ),
    OPPO(
        "Oppo, Realme ou OnePlus",
        "ColorOS bloque les applications au redémarrage : autorisez le « Démarrage automatique » de CO-PILOTE.",
    ),
    VIVO(
        "Vivo",
        "Autorisez CO-PILOTE dans « Démarrage automatique » (ou « Arrière-plan »).",
    ),
    HUAWEI(
        "Huawei ou Honor",
        "Dans « Lancement d'applications », passez CO-PILOTE en gestion manuelle, tout activé.",
    ),
    AUTRE("", null),
    ;

    companion object {
        private val FAMILLES =
            mapOf(
                TRANSSION to listOf("tecno", "infinix", "itel", "transsion"),
                XIAOMI to listOf("xiaomi", "redmi", "poco"),
                SAMSUNG to listOf("samsung"),
                OPPO to listOf("oppo", "realme", "oneplus"),
                VIVO to listOf("vivo", "iqoo"),
                HUAWEI to listOf("huawei", "honor"),
            )

        fun detecter(fabricant: String?): Marque {
            val f = fabricant.orEmpty().lowercase()
            return FAMILLES.entries.firstOrNull { (_, noms) -> noms.any { it in f } }?.key ?: AUTRE
        }
    }
}
