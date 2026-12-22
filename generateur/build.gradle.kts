import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Générateur de codes d'abonnement : application PRIVÉE du vendeur, jamais publiée.
// La clé privée est lue dans cle-abonnement.properties (racine, exclu de git ; scripts/creer-cle-abonnement.sh).
// Sans ce fichier le générateur se construit mais refuse de produire des codes.
fun proprietes(nom: String) =
    Properties().apply {
        rootProject
            .file(nom)
            .takeIf { it.exists() }
            ?.inputStream()
            ?.use { load(it) }
    }

val clePrivee: String = proprietes("cle-abonnement.properties").getProperty("privee", "").trim()

android {
    namespace = "app.brasdroit.generateur"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "app.brasdroit.generateur"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "CLE_PRIVEE", "\"$clePrivee\"")
    }

    val cle = proprietes("keystore.properties")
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
            isMinifyEnabled = false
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
    implementation(project(":core:ui"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
}
