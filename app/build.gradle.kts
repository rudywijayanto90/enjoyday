plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.weblauncher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.enjoyday.tv"
        minSdk = 21
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }

    // Kunci tanda tangan tetap: APK versi baru bisa langsung menimpa versi lama di TV
    // tanpa perlu uninstall. (Untuk penggunaan pribadi; jangan dipakai untuk rilis Play Store.)
    signingConfigs {
        create("enjoyday") {
            storeFile = file("enjoyday.keystore")
            storePassword = "enjoyday123"
            keyAlias = "enjoyday"
            keyPassword = "enjoyday123"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("enjoyday")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("enjoyday")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
