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
        "HiOS ferme les applications en arrière-plan. 1) Activez CO-PILOTE dans « Démarrage automatique ». " +
            "2) Dans les applications récentes, appuyez longuement sur CO-PILOTE et touchez le cadenas " +
            "(« Verrouiller »). 3) Dans Phone Master (ou Gestion de l'alimentation), excluez CO-PILOTE du nettoyage.",
    ),
    XIAOMI(
        "Xiaomi, Redmi ou Poco",
        "MIUI ferme les applications en arrière-plan : activez CO-PILOTE dans « Démarrage automatique », " +
            "puis verrouillez-le dans les applications récentes (cadenas).",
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
