plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "app.xnotifier"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.xnotifier"
        minSdk = 26
        targetSdk = 34
        versionCode = 4
        versionName = "4.0"
    }

    // One fixed key for every build, so a new build always installs over the old app
    // (GitHub creates a different random debug key on every run otherwise -> "signature changed").
    signingConfigs {
        create("fixed") {
            storeFile = file("keystore.jks")
            storePassword = "tweetnotifier"
            keyAlias = "key"
            keyPassword = "tweetnotifier"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("fixed")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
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
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.work:work-runtime:2.9.1")
}
