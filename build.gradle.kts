plugins {
    alias(libs.plugins.runPaper) apply false
    alias(libs.plugins.paperweight.userdev) apply false
    alias(libs.plugins.flyway) apply false
    alias(libs.plugins.lombok) apply false
    alias(libs.plugins.shadow) apply false
}

subprojects {
    tasks.withType<Test>().configureEach {
        useJUnitPlatform()

        // Silences JDK warnings caused by the SQLite driver and Byte Buddy (used by MockBukkit)
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        if (JavaVersion.current() >= JavaVersion.VERSION_23) {
            jvmArgs("--sun-misc-unsafe-memory-access=allow")
        }
    }
}
