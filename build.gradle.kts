// AGP 9 compiles Kotlin itself. Putting KGP on the classpath picks the Kotlin version it uses
// (otherwise AGP falls back to its bundled minimum). Keep it equal to the Compose compiler plugin.
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
