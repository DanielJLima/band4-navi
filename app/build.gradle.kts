plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Optionaler eigener Signaturschluessel, siehe README. Ohne ihn signiert Android
// mit einem Debug-Schluessel, der auf jedem Rechner anders ist.
val keystorePath: String? = System.getenv("SIGNING_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

android {
    namespace = "io.github.danieljlima.band4navi"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.danieljlima.band4navi"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "0.1.0"
    }

    signingConfigs {
        if (keystorePath != null) {
            create("own") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("SIGNING_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            if (keystorePath != null) signingConfig = signingConfigs.getByName("own")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
