// Eigenständige Wear-OS-App: Timing-Spiel für runde Uhren, nutzt die
// Spiellogik aus :core — Classic- und Daily-Modus plus freischaltbare
// Skins. Bewusst abgespeckt gegenüber :app bleiben nur Teilen und
// Notifications — siehe README.md.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val wearShots = System.getenv("SHOTS_DIR") != null

android {
    namespace = "de.robinrehbein.punkt.wear"
    compileSdk = 36

    defaultConfig {
        // Gleiche applicationId wie :app: Play Console führt Phone- und
        // Wear-APK unter einem gemeinsamen Store-Eintrag (Multi-Form-Factor-
        // Listing) — nötig für den späteren gemeinsamen Play-Eintrag.
        applicationId = "de.robinrehbein.pointless"
        minSdk = 30
        targetSdk = 35
        // Play verlangt eindeutige versionCodes über ALLE Artefakte einer
        // Paket-ID hinweg. Die Phone-App zählt ab 25 aufwärts, Wear bekommt
        // deshalb einen eigenen Bereich ab 100001 — so kollidieren die
        // beiden Zähler nie.
        // 100005 ging bereits als Build 110 raus (Augen-Kontur), der
        // Uhr-Abgleich bekommt deshalb 100006.
        val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = ciRunNumber?.let { 100000 + it } ?: 100020
        versionName = ciRunNumber?.let { "0.2.21-wear.$it" } ?: "0.2.21-wear"
    }

    signingConfigs {
        // Gleiche Logik wie in :app: Ein über PUNKT_KEYSTORE_FILE gesetzter
        // Keystore (CI über GitHub Actions Secrets) ist für signierte
        // Release-Builds Pflicht; ohne Variable bleibt die Release-Signatur
        // ungesetzt (Debug-Builds und Unit-Tests laufen unberührt).
        fun env(name: String): String? =
            System.getenv(name)?.takeUnless { it.isBlank() }

        val envStorePath = env("PUNKT_KEYSTORE_FILE")
        if (envStorePath != null) {
            create("release") {
                storeFile = file(envStorePath)
                storePassword = env("PUNKT_KEYSTORE_PASSWORD")
                    ?: error("PUNKT_KEYSTORE_FILE gesetzt, aber PUNKT_KEYSTORE_PASSWORD fehlt")
                keyAlias = env("PUNKT_KEY_ALIAS") ?: "punkt"
                keyPassword = env("PUNKT_KEY_PASSWORD")
                    ?: error("PUNKT_KEYSTORE_FILE gesetzt, aber PUNKT_KEY_PASSWORD fehlt")
            }
        }
    }

    buildTypes {
        release {
            // R8 ist für Compose kein Größen-, sondern ein Tempo-Thema:
            // Compose kommt als Bibliothek mit, nicht mit dem System, und
            // ohne R8 läuft jeder Frame durch ungekürzte Lambdas,
            // Debug-Prüfungen und Composer-Aufrufe. Google nennt R8 plus
            // Release-Build deshalb als ersten Schritt gegen Ruckeln.
            // Bewusst OHNE ein Keep auf androidx.compose.** (wie es in
            // :app steht) — das nähme R8 genau die Optimierung wieder weg.
            // Behalten werden nur die eigenen Klassen: Enum-Namen und
            // Sync-Felder müssen zwischen Uhr und Telefon gleich heißen.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
    }

    // Store-Bilder der Uhr (WearStoreShots): ein Werkzeug, kein Prüfstein.
    // Robolectric zeichnet darin den echten WearGameScreen und lädt dafür
    // ein ganzes Android-Abbild nach — deshalb nur, wenn jemand die Bilder
    // mit SHOTS_DIR anfordert, nie in den normalen Tests oder der CI.
    if (wearShots) {
        sourceSets.getByName("test").java.srcDir("src/shots/java")
        testOptions.unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":sync"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // Wear-Compose bringt eigene Artefakt-Versionen mit (siehe
    // libs.versions.toml) — nicht Teil der androidx.compose-BOM.
    implementation(libs.androidx.wear.compose.material)
    implementation(libs.androidx.wear.compose.foundation)

    // Play Billing, hier ausschliesslich LESEND (WearPatron): Der
    // Goenner-Kauf haengt am Google-Konto, nicht am Geraet, und Wear- und
    // Phone-APK teilen sich die Paket-ID — die Uhr fragt ihn deshalb
    // selbst ab, statt sich ein faelschbares Flag schicken zu lassen.
    // Gleiche Version wie in :app (libs.versions.toml).
    implementation(libs.billing)

    constraints {
        implementation("androidx.fragment:fragment:1.8.6") {
            because("play-services-basement pulls deprecated 1.1.0; Play Console requires 1.2.1+")
        }
    }

    testImplementation(libs.junit)
    if (wearShots) testImplementation(libs.robolectric)
}
