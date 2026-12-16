plugins {
    alias(libs.plugins.aapps.lib)
}

dependencies {
    // Compose-Compiler kommt aus aapps.lib, das Modul selbst nutzt kein Compose
    compileOnly(libs.compose.runtime)
    testCompileOnly(libs.compose.runtime)
    implementation(libs.play.review)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
}
