import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.androidx.baselineprofile)
}

android {
    namespace = "de.minipc.appdialer.nxt"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.minipc.appdialer.nxt"
        minSdk = 26
        targetSdk = 35
        versionCode = 37
        versionName = "0.15.3"
    }

    // F-Droid: kein von Google verschluesselter Abhaengigkeits-Block im APK
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    // Release-Schluessel nur mit -PreleaseSigned=true (Werte aus der Umgebung). Ohne Property bleibt das APK
    // unsigniert - so baut F-Droid.
    val releaseSigned = providers.gradleProperty("releaseSigned").orNull == "true"
    signingConfigs {
        if (releaseSigned) {
            create("release") {
                storeFile = file(System.getenv("APPDIALER_KEYSTORE"))
                storePassword = System.getenv("APPDIALER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("APPDIALER_KEY_ALIAS")
                keyPassword = System.getenv("APPDIALER_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // bewusst ohne applicationIdSuffix: die App ist eigenstaendig (kein Original daneben)
        }
        release {
            if (releaseSigned) signingConfig = signingConfigs.getByName("release")
            // Git-Stand nicht ins APK schreiben, sonst ist der Build nicht reproduzierbar
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    packaging {
        // Nicht strippen: sonst haengt das APK davon ab, ob ein NDK installiert ist (F-Droid hat keins)
        jniLibs.keepDebugSymbols += "**/*.so"
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

baselineProfile {
    saveInSrc = true
}

dependencies {
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    val composeBom = platform(libs.compose.bom)
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.activity.compose)

    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)

    implementation(libs.datastore.preferences)

    debugImplementation(libs.compose.ui.tooling)

    // Reine Kotlin-Logik (T9-Mapping, Ranking) wird per JUnit abgesichert - kein Geraet noetig
    testImplementation(libs.junit)
}
