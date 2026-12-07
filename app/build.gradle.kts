plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "de.robinrehbein.punkt"
    compileSdk = 36

    defaultConfig {
        // Sichtbarer Name ist seit v2.15 "Dottie." — die Paket-ID bleibt
        // trotzdem de.robinrehbein.pointless: Sie ist im Play-Eintrag mit
        // laufendem internem Test registriert und fuer Nutzer unsichtbar
        // (nur in der Store-URL). Ein ID-Wechsel wuerde den kompletten
        // Play-Eintrag samt Testern verwerfen. (Historie: bis v2.13 hiess
        // die App "PUNKT.", deren Paket-ID ist ohne den verlorenen
        // Original-Key fuer immer blockiert.)
        applicationId = "de.robinrehbein.pointless"
        minSdk = 28
        targetSdk = 36
        // v2.18: 21 Punkt-Skins (gemustert, bewegt, auf den Lauf
        // reagierend), der Himmel im Tag-Nacht-Umlauf, und der
        // Rewarded-Spot schaltet einen Skin-Tagespass frei statt
        // Weiterspielen — der Tod bleibt endgueltig. Werbung ist aktiv.
        //
        // Zur Zaehlung: 28 wurde zweimal gebaut und verteilt (Build 101
        // mit Skins und Umlauf, Build 108 zusaetzlich mit Tagespass),
        // deshalb sprang main auf 29 — und 29 ging als Build 110 raus.
        // Der Uhr-Abgleich bekommt daher 30. Jeder verteilte Build muss
        // seinen eigenen Code haben, sonst haelt Android zwei
        // verschiedene Staende faelschlich fuer dieselbe Fassung.
        //
        // v2.19: Abgleich mit der Uhr ueber den Wearable Data Layer.
        // v2.20: Versteckte Diagnose-Zeile (langer Druck auf den Titel).
        // Main-Builds aus GitHub Actions erhalten mit der Workflow-Nummer
        // automatisch einen neuen Play-versionCode. Lokal bleibt die nächste
        // Version fest, damit Debug-Builds auch ohne CI reproduzierbar sind.
        val ciRunNumber = if (System.getenv("GITHUB_REF") == "refs/heads/main") {
            System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        } else null
        versionCode = ciRunNumber ?: 46
        versionName = ciRunNumber?.let { "2.37.$it" } ?: "2.37"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            // Ein über PUNKT_KEYSTORE_FILE gesetzter Keystore (CI nach der
            // Rotation, siehe PUBLISHING.md) gewinnt immer; dann sind alle
            // Credentials Pflicht und es gibt keinen Fallback. Ohne diese
            // Variable signiert der eingecheckte Test-Keystore, dessen
            // Passwort öffentlich ist — er darf NIE in den Play Store.
            fun env(name: String): String? =
                System.getenv(name)?.takeUnless { it.isBlank() }

            val envStorePath = env("PUNKT_KEYSTORE_FILE")
            if (envStorePath != null) {
                storeFile = file(envStorePath)
                storePassword = env("PUNKT_KEYSTORE_PASSWORD")
                    ?: error("PUNKT_KEYSTORE_FILE gesetzt, aber PUNKT_KEYSTORE_PASSWORD fehlt")
                keyAlias = env("PUNKT_KEY_ALIAS") ?: "punkt"
                keyPassword = env("PUNKT_KEY_PASSWORD")
                    ?: error("PUNKT_KEYSTORE_FILE gesetzt, aber PUNKT_KEY_PASSWORD fehlt")
            } else {
                storeFile = file("../punkt-release-key.keystore")
                storePassword = "punktapp123"
                keyAlias = "punkt"
                keyPassword = "punktapp123"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    
    bundle {
        language {
            enableSplit = true
        }
        density {
            enableSplit = true
        }
        abi {
            enableSplit = true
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
        // Fuer die versteckte Diagnose-Zeile: Sie nennt Versionsname und
        // -code, damit beim Geraetetest nie wieder unklar ist, welcher
        // Build gerade laeuft.
        buildConfig = true
    }
}

dependencies {

    implementation(project(":core"))
    implementation(project(":ui"))
    implementation(project(":sync"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    // Play Games Services v2 (Bestenlisten) — inaktiv, bis in
    // res/values/games.xml echte IDs stehen (siehe PUBLISHING.md).
    implementation(libs.play.services.games)
    // Monetarisierung: AdMob (Rewarded + Interstitial), UMP-Consent und
    // Play Billing ("Werbung entfernen") — inaktiv, bis in
    // res/values/ads.xml echte IDs stehen (siehe PUBLISHING.md).
    implementation(libs.play.services.ads)
    implementation(libs.ump)
    implementation(libs.billing)
    // Nutzungsstatistik (Firebase Analytics, ab v2.30) — inaktiv, bis in
    // res/values/analytics.xml ein Projekt steht, und dann nur mit
    // Einwilligung (siehe analytics/GameAnalytics.kt, PUBLISHING.md).
    // Bewusst ohne google-services-Plugin: Das bräuchte die JSON-Datei
    // schon zum Bauen, und ohne sie ließe sich die App nicht mehr bauen.
    implementation(libs.firebase.analytics)
    // Dynamische Werbe-Schwellen (Firebase Remote Config) & Google Play In-App Review —
    // beide ohne google-services-Plugin; ohne analytics.xml bzw. Play-Dienste komplett harmlos.
    implementation(libs.firebase.config)
    implementation(libs.play.review.ktx)
    // WorkManager für die tägliche Daily-Challenge-Erinnerung
    implementation(libs.androidx.work.runtime)

    // ViewModel und Lifecycle
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    // Coroutines
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    // DataStore für Settings
    implementation("androidx.datastore:datastore-preferences:1.0.0")
    // Compose Animation
    implementation("androidx.compose.animation:animation:1.5.4")


    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
