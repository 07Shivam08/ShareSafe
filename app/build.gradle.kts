import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

// ABI splits only for release builds: each phone downloads only its own native ML code,
// which keeps the APK small. Debug installs stay a single universal APK.
// App bundles (.aab, for Google Play) are split per phone by Play itself, so not for bundle builds.
val isReleaseBuild = gradle.startParameter.taskNames.let { tasks ->
    tasks.any { it.contains("Release", ignoreCase = true) } && tasks.none { it.contains("bundle", ignoreCase = true) }
}

// Release signing with your own upload key, read from keystore.properties in the project root
// (gitignored; holds storeFile, storePassword, keyAlias, keyPassword). Without that file, release
// builds fall back to the debug key so they still install for testing; Play rejects those.
val uploadKey = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f ->
    Properties().apply { f.inputStream().use { load(it) } }
}

android {
    namespace = "com.sharesafe.app"
    compileSdk = 37

    defaultConfig {
        // The app's permanent ID on Google Play. The Kotlin package (namespace) stays com.sharesafe.app.
        applicationId = "com.shivamraj.sharesafe"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "network"
    productFlavors {
        create("standard") {
            dimension = "network"
            buildConfigField("boolean", "AIRGAPPED", "false")
        }
        create("airgapped") {
            dimension = "network"
            applicationIdSuffix = ".airgapped"
            versionNameSuffix = "-airgapped"
            buildConfigField("boolean", "AIRGAPPED", "true")
        }
    }

    signingConfigs {
        if (uploadKey != null) {
            create("upload") {
                storeFile = file(uploadKey.getProperty("storeFile"))
                storePassword = uploadKey.getProperty("storePassword")
                keyAlias = uploadKey.getProperty("keyAlias")
                keyPassword = uploadKey.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8: smaller APK, fewer classes in RAM, faster cold start on low-end phones.
            // Judge smoothness on release builds; debug Compose is much slower.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.getByName(if (uploadKey != null) "upload" else "debug")
        }
    }

    splits {
        abi {
            isEnable = isReleaseBuild
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // The APK is shipped from GitHub Releases (not Play), so compress the ML Kit native libraries:
        // a much smaller download. RAM use is the same either way (libraries are memory-mapped).
        jniLibs.useLegacyPackaging = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(project(":core:domain"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.exifinterface)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.play.services)

    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.face.detection)
    implementation(libs.mlkit.barcode.scanning)
    "standardImplementation"(libs.mlkit.entity.extraction)

    // Unit tests live in :core:domain (pure JVM). The app module keeps on-device tests only.
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

// Privacy guard (PRD FR11 / risk table): fail the build if any library merges INTERNET
// back into the airgapped flavour.
abstract class CheckNoInternetTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mergedManifest: RegularFileProperty

    @TaskAction
    fun check() {
        val text = mergedManifest.get().asFile.readText()
        if (text.contains("android.permission.INTERNET")) {
            throw GradleException("Airgapped build must not contain the INTERNET permission")
        }
        logger.lifecycle("OK: merged manifest has no INTERNET permission")
    }
}

androidComponents {
    onVariants(selector().withFlavor("network" to "airgapped")) { variant ->
        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val checkTask = tasks.register<CheckNoInternetTask>("check${variantName}NoInternet") {
            mergedManifest.set(variant.artifacts.get(com.android.build.api.artifact.SingleArtifact.MERGED_MANIFEST))
        }
        tasks.matching { it.name == "assemble$variantName" }.configureEach { finalizedBy(checkTask) }
    }
}

// Release guard: ML Kit creates its *Registrar classes by reflection. If R8 ever strips their
// constructors again, every ML Kit client silently fails in release only (debug + unit tests pass).
// R8's usage.txt lists everything it removed; fail the build if a registrar constructor is in it.
abstract class CheckMlKitKeptTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val usageReport: RegularFileProperty

    @TaskAction
    fun check() {
        var owner = ""
        val stripped = mutableListOf<String>()
        usageReport.get().asFile.forEachLine { line ->
            if (!line.startsWith(" ")) owner = line.trimEnd(':')
            else if (owner.endsWith("Registrar") && line.trim() == "public void <init>()") stripped += owner
        }
        if (stripped.isNotEmpty()) {
            throw GradleException("R8 removed ML Kit registrar constructors (see proguard-rules.pro): $stripped")
        }
        logger.lifecycle("OK: ML Kit registrars kept by R8")
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val variantName = variant.name.replaceFirstChar { it.uppercase() }
        val checkTask = tasks.register<CheckMlKitKeptTask>("check${variantName}MlKitKept") {
            usageReport.set(layout.buildDirectory.file("outputs/mapping/${variant.name}/usage.txt"))
            dependsOn("minify${variantName}WithR8")
        }
        tasks.matching { it.name == "minify${variantName}WithR8" }.configureEach { finalizedBy(checkTask) }
    }
}
