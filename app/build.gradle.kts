plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.galeri.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.galeri.app"
        minSdk = 30
        targetSdk = 35
        versionCode = 10
        versionName = "1.9"

        // Hanya bahasa yang dipakai, supaya APK lebih kecil
        resourceConfigurations += listOf("id", "en")
    }

    // Kunci tetap dari GitHub Secrets. Kalau tidak ada, APK memakai kunci debug.
    val keyFile = System.getenv("GALERI_KEYSTORE")?.let { file(it) }?.takeIf { it.exists() }
    signingConfigs {
        if (keyFile != null) {
            create("tetap") {
                storeFile = keyFile
                storePassword = System.getenv("GALERI_KEYSTORE_PASSWORD")
                keyAlias = "galeri"
                keyPassword = System.getenv("GALERI_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 + hapus resource tak terpakai = APK kecil
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.findByName("tetap") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-video:2.7.0")

    // Potong video dan kolase
    implementation("androidx.media3:media3-transformer:1.8.1")
    implementation("androidx.media3:media3-effect:1.8.1")
    implementation("androidx.media3:media3-common:1.8.1")
}
