import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// Identifiant OAuth Gmail : lu dans local.properties (jamais commité), vide = fonction désactivée.
val local =
    Properties().apply {
        rootProject
            .file("local.properties")
            .takeIf { it.exists() }
            ?.inputStream()
            ?.use { load(it) }
    }
// Connexion Google à Gmail (OAuth) : « -PsansGmail=true » la retire (gradle.properties : sansGmail=false depuis 0.22.1).
val sansGmail: Boolean = project.findProperty("sansGmail")?.toString() == "true"
val gmailClientId: String = if (sansGmail) "" else local.getProperty("gmail.clientId", "").trim()
val gmailRedirectScheme: String =
    local.getProperty("gmail.redirectScheme")?.trim()?.takeIf { it.isNotEmpty() }
        ?: gmailClientId
            .removeSuffix(".apps.googleusercontent.com")
            .takeIf { gmailClientId.endsWith(".apps.googleusercontent.com") }
            ?.let { "com.googleusercontent.apps.$it" }
        ?: "app.brasdroit.gmail.nonconfigure"

// Adresse du relais d'IA pour la commande « aide » (publique, sans secret). Vide : aide fixe seulement.
val relaisAide: String = local.getProperty("aide.relais", "").trim()

// Abonnement : numéro marchand (Wave / Orange Money) affiché au client, et numéro WhatsApp du vendeur au format
// international sans « + » (ex. 221771234567). Lus dans local.properties ; vides : l'écran dit « pas encore ouvert ».
val abonnementPaiement: String = local.getProperty("abonnement.paiement", "").trim()
val abonnementWhatsapp: String = local.getProperty("abonnement.whatsapp", "").filter { it.isDigit() }

// Partage de tâches : adresse du serveur et clé publique (elle n'ouvre que les trois opérations de serveur/partage.sql).
// Vides : la fonction n'apparaît pas. Jamais de clé secrète ici : la construction s'arrête si c'en est une.
val partageUrl: String = local.getProperty("partage.url", "").trim()
val partageCle: String = local.getProperty("partage.cle", "").trim()
require(partageCle.isEmpty() || partageCle.startsWith("sb_publishable_")) {
    "partage.cle doit être la clé publique (sb_publishable_…), jamais une clé secrète."
}

// Sonnette du partage (Firebase) : lue dans google-services.json, à la racine et hors de git. Absent : pas de sonnette,
// le téléphone vérifie chaque minute. Ce fichier ne contient que des identifiants publics ; un compte de service, qui
// est une vraie clé secrète, arrête la construction.
val sonnette: Map<String, String> =
    rootProject
        .file("google-services.json")
        .takeIf { it.exists() }
        ?.let { fichier ->
            val texte = fichier.readText()
            require(
                "private_key" !in texte,
            ) { "google-services.json contient une clé secrète : ce n'est pas le bon fichier." }
            val racine = JsonSlurper().parseText(texte) as Map<*, *>
            val projet = racine["project_info"] as Map<*, *>
            val client =
                (racine["client"] as List<*>).map { it as Map<*, *> }.first {
                    val info = (it["client_info"] as Map<*, *>)["android_client_info"] as? Map<*, *>
                    info?.get("package_name") == "app.brasdroit"
                }
            mapOf(
                "PROJET" to projet["project_id"].toString(),
                "EXPEDITEUR" to projet["project_number"].toString(),
                "APPLICATION" to (client["client_info"] as Map<*, *>)["mobilesdk_app_id"].toString(),
                "CLE" to ((client["api_key"] as List<*>).first() as Map<*, *>)["current_key"].toString(),
            )
        }.orEmpty()

android {
    namespace = "app.brasdroit"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.brasdroit"
        minSdk = 26
        targetSdk = 36
        versionCode = 35
        versionName = "0.24.1"
        buildConfigField("String", "GMAIL_CLIENT_ID", "\"$gmailClientId\"")
        buildConfigField("boolean", "GMAIL_DISPONIBLE", (gmailClientId.isNotBlank()).toString())
        buildConfigField("String", "GMAIL_REDIRECT_SCHEME", "\"$gmailRedirectScheme\"")
        buildConfigField("String", "RELAIS_AIDE", "\"$relaisAide\"")
        buildConfigField("String", "PARTAGE_URL", "\"$partageUrl\"")
        buildConfigField("String", "PARTAGE_CLE", "\"$partageCle\"")
        listOf("PROJET", "EXPEDITEUR", "APPLICATION", "CLE").forEach {
            buildConfigField("String", "SONNETTE_$it", "\"${sonnette[it].orEmpty()}\"")
        }
        buildConfigField("String", "ABONNEMENT_PAIEMENT", "\"$abonnementPaiement\"")
        buildConfigField("String", "ABONNEMENT_WHATSAPP", "\"$abonnementWhatsapp\"")
        // Lecture des e-mails par les notifications : retirée en 0.22.1 (service non déclaré, voir le manifeste).
        buildConfigField("boolean", "LECTURE_NOTIFICATIONS", "false")
        manifestPlaceholders["appAuthRedirectScheme"] = gmailRedirectScheme
        // Moteur de langage local (llama.cpp) : téléphone réel (arm64) et émulateur (x86_64) seulement.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        externalNativeBuild {
            cmake { arguments += listOf("-DCMAKE_BUILD_TYPE=Release", "-DANDROID_STL=c++_shared") }
        }
    }

    ndkVersion = "28.2.13676358"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.31.6"
        }
    }

    // Signature de diffusion : lue dans keystore.properties (jamais commité, voir scripts/creer-cle.ps1).
    val cle =
        Properties().apply {
            rootProject
                .file("keystore.properties")
                .takeIf { it.exists() }
                ?.inputStream()
                ?.use { load(it) }
        }
    signingConfigs {
        if (cle.containsKey("storeFile")) {
            create("diffusion") {
                storeFile = rootProject.file(cle.getProperty("storeFile"))
                storePassword = cle.getProperty("storePassword")
                keyAlias = cle.getProperty("keyAlias")
                keyPassword = cle.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("diffusion")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(libs.vosk.android)
    implementation(libs.appauth)
    implementation(libs.firebase.messaging)
    implementation(libs.glance.appwidget)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(testFixtures(project(":core:domain")))
}
