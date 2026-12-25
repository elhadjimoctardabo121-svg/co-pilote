plugins {
    alias(libs.plugins.kotlin.jvm)
    // Téléphones simulés du partage, utilisés par les tests de ce module et par ceux de l'application.
    `java-test-fixtures`
}

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(17)) }
}

dependencies {
    implementation(libs.kotlinx.coroutines.core)
    testFixturesImplementation(libs.kotlinx.coroutines.core)
    testImplementation(libs.junit)
}
