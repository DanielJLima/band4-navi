import java.security.KeyStore

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Optionaler eigener Signaturschluessel, siehe README. Ohne ihn signiert Android
// mit einem Debug-Schluessel, der auf jedem Rechner anders ist.
val keystorePath: String? = System.getenv("SIGNING_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

// Windows vergibt den Namen des Schluessels selbst, deshalb wird er hier nachgeschlagen.
fun findKeyAlias(path: String, password: String): String {
    val store = KeyStore.getInstance("PKCS12")
    File(path).inputStream().use { store.load(it, password.toCharArray()) }
    return store.aliases().toList().first { store.isKeyEntry(it) }
}

// Dieselbe Nummer steht in der App, in den Android-Einstellungen und im Dateinamen der APK.
// Die Baunummer zaehlt GitHub bei jedem Bau hoch, so ist jeder Download eindeutig.
val buildNumber: String? = System.getenv("GITHUB_RUN_NUMBER")
// Wird derselbe Bau wiederholt, kommt der Versuch dazu: build6, build6.2, build6.3.
val buildAttempt: String = System.getenv("GITHUB_RUN_ATTEMPT")?.takeIf { it != "1" }?.let { ".$it" }.orEmpty()

// Die naechste Version, die veroeffentlicht werden soll. Ein Release-Tag muss dazu passen.
val releaseVersion = "1.2.0"

// Bei einem Tag wie v1.0.0 ist es eine veroeffentlichte Version, sonst ein Testbau.
val releaseTag: String? = System.getenv("GITHUB_REF_NAME")?.takeIf { System.getenv("GITHUB_REF_TYPE") == "tag" }
val appVersion = when {
    releaseTag != null -> {
        check(releaseTag == "v$releaseVersion") { "Tag $releaseTag passt nicht zu releaseVersion $releaseVersion" }
        releaseVersion
    }
    else -> "$releaseVersion-" + (buildNumber?.let { "build$it$buildAttempt" } ?: "lokal")
}

base {
    archivesName.set("band4-navi-$appVersion")
}

android {
    namespace = "io.github.danieljlima.band4navi"
    compileSdk = 34

    defaultConfig {
        applicationId = "io.github.danieljlima.band4navi"
        minSdk = 26
        targetSdk = 34
        versionCode = (buildNumber ?: "1").toInt()
        versionName = appVersion
    }

    signingConfigs {
        if (keystorePath != null) {
            create("own") {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                storePassword = System.getenv("SIGNING_KEYSTORE_PASSWORD")
                keyAlias = findKeyAlias(keystorePath, System.getenv("SIGNING_KEYSTORE_PASSWORD"))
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
