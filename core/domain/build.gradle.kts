// Pure-Kotlin module: detectors, text index, merging, policy, performance budget, metrics.
// It has no Android dependency at all, so "domain never imports android.*" is enforced by the
// compiler rather than by review, and its tests run on the plain JVM in seconds.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation(libs.junit)
}
