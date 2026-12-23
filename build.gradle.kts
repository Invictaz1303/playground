// Root build script. Intentionally has NO plugins block: plugin versions live in
// settings.gradle.kts (pluginManagement.plugins) so that the Android Gradle Plugin
// is only resolved when the :app module is included.

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
