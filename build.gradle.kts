// Root build file. Plugin versions are declared in gradle/libs.versions.toml.
// The actual app configuration lives in app/build.gradle.kts.
plugins {
    alias(libs.plugins.agp.app) apply false
}
