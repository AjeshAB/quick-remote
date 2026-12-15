plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

android {
    namespace = "com.widgetremote"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.widgetremote"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }
    // Release signing: a real key when CI or the developer provides one (WR_KEYSTORE, WR_KEYSTORE_PASSWORD,
    // WR_KEY_ALIAS, WR_KEY_PASSWORD as environment variables or Gradle properties); otherwise the debug key, so a
    // local release build still installs.
    val keystore = (findProperty("WR_KEYSTORE") ?: System.getenv("WR_KEYSTORE"))?.toString()?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (keystore != null) create("release") {
            fun secret(name: String) = (findProperty(name) ?: System.getenv(name))?.toString()
            storeFile = file(keystore)
            storePassword = secret("WR_KEYSTORE_PASSWORD")
            keyAlias = secret("WR_KEY_ALIAS")
            keyPassword = secret("WR_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            // Smallest APK: R8 shrinks, optimizes and obfuscates the code; unused resources are removed.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    // Only English text from the libraries (the app itself is English only).
    androidResources { localeFilters += listOf("en") }

    packaging {
        resources {
            excludes += listOf(
                "META-INF/*.version", "META-INF/**/*.kotlin_module", "META-INF/*.kotlin_builtins",
                "kotlin/**", "DebugProbesKt.bin", "META-INF/com.android.tools/**", "META-INF/LICENSE*", "META-INF/NOTICE*",
                "META-INF/androidx/**",
            )
        }
        // Compress code and native libraries inside the APK: the smallest download, at the cost of Android
        // extracting them once at install.
        dex { useLegacyPackaging = true }
        jniLibs { useLegacyPackaging = true }
    }

    // The dependency list Google Play reads is not needed in a sideloaded APK.
    dependenciesInfo { includeInApk = false; includeInBundle = false }

    buildFeatures { compose = true; buildConfig = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":shared"))
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.glance:glance-appwidget:1.1.1")
}
