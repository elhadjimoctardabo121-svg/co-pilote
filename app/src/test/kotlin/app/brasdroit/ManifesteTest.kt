package app.brasdroit

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Android ignore SANS RIEN DIRE ce qu'une application oublie de déclarer. Le 24/12/2026, faute d'une déclaration,
 * aucune demande de synchronisation de Google Agenda n'était suivie. Ce test surveille les déclarations vitales.
 */
class ManifesteTest {
    private val racine: Element =
        DocumentBuilderFactory
            .newInstance()
            .newDocumentBuilder()
            .parse(File("src/main/AndroidManifest.xml"))
            .documentElement

    private fun noms(balise: String): Set<String> {
        val n = racine.getElementsByTagName(balise)
        return (0 until n.length).map { (n.item(it) as Element).getAttribute("android:name") }.toSet()
    }

    private fun exige(
        balise: String,
        vararg attendus: String,
    ) = attendus.forEach { assertTrue("Déclaration absente du manifeste : <$balise> $it", it in noms(balise)) }

    @Test
    fun `Google Agenda, la voix et la dictee sont declares`() {
        val q = racine.getElementsByTagName("queries")
        assertTrue("Bloc <queries> absent", q.length == 1)
        exige("package", "com.google.android.calendar")
        exige(
            "action",
            "android.content.SyncAdapter",
            "android.intent.action.TTS_SERVICE",
            "android.speech.RecognitionService",
        )
    }

    @Test
    fun `les autorisations des rappels et de l'agenda sont la`() =
        exige(
            "uses-permission",
            "android.permission.READ_CALENDAR",
            "android.permission.WRITE_CALENDAR",
            "android.permission.POST_NOTIFICATIONS",
            "android.permission.USE_EXACT_ALARM",
            "android.permission.RECEIVE_BOOT_COMPLETED",
            "android.permission.RECORD_AUDIO",
            "android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK",
            "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
        )

    @Test
    fun `les rappels survivent au redemarrage et a la mise a jour`() =
        exige("action", "android.intent.action.BOOT_COMPLETED", "android.intent.action.MY_PACKAGE_REPLACED")

    @Test
    fun `le partage de taches passe et repond en arriere-plan`() =
        exige("receiver", ".partage.PassageReceiver", ".partage.ReponsePartageReceiver")

    @Test
    fun `la sonnette recoit les signaux et n'appelle pas Google d'elle-meme`() {
        exige("service", ".partage.ServiceSonnette")
        exige("action", "com.google.firebase.MESSAGING_EVENT")
        exige("meta-data", "firebase_messaging_auto_init_enabled")
    }

    /** Google Play Protect bloque l'installation hors Play Store d'une application qui demande l'un de ces accès. */
    @Test
    fun `rien ne demande un acces que Play Protect bloque`() {
        val texte = File("src/main/AndroidManifest.xml").readText().replace(Regex("<!--[\\s\\S]*?-->"), "")
        listOf("BIND_NOTIFICATION_LISTENER", "READ_SMS", "RECEIVE_SMS", "BIND_ACCESSIBILITY").forEach {
            assertTrue("$it bloquerait l'installation", it !in texte)
        }
    }
}
