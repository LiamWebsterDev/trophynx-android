plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val upstream = rootProject.file("external/TrophyNX")
val generatedAssets = layout.buildDirectory.dir("generated/tnxAssets")

android {
    namespace = "dev.tnxport.android"
    compileSdk = 35
    ndkVersion = "27.2.12479018"

    defaultConfig {
        applicationId = "dev.tnxport.android"
        minSdk = 30          // "All files access" (MANAGE_EXTERNAL_STORAGE) exists from Android 11
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }   // Peanuts is arm64 only; x86_64 for the emulator
        externalNativeBuild { cmake { arguments += "-DANDROID_STL=c++_static" } }
    }

    externalNativeBuild {
        cmake {
            path = file("../engine/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with the debug key so a release build installs straight away; use your own key to publish.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }

    sourceSets["main"].assets.srcDir(generatedAssets)
}

// TrophyNX's achievement lists (romfs/games/*.json) are bundled as assets/games, unchanged.
val copyLists by tasks.registering(Copy::class) {
    from(upstream.resolve("romfs/games")) { include("*.json") ; into("games") }
    from(upstream.resolve("LICENSE")) { rename { "TROPHYNX_LICENSE.txt" } }
    into(generatedAssets)
}
tasks.named("preBuild") { dependsOn(copyLists) }
