plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.onion.yesmyesmdm"
    compileSdk = 34

    val keystore = file("keystore/yesmyes.p12")

    signingConfigs {
        if (keystore.exists()) {
            create("releaseCi") {
                storeFile = keystore
                storePassword = "yesmyes"
                keyAlias = "yesmyes"
                keyPassword = "yesmyes"
                storeType = "PKCS12"
            }
        }
    }

    defaultConfig {
        applicationId = "com.onion.yesmyesmdm"
        minSdk = 24
        targetSdk = 34
        versionCode = 4
        versionName = "1.2.0-findhub"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystore.exists()) {
                signingConfig = signingConfigs.getByName("releaseCi")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("com.github.MuntashirAkon:libadb-android:3.1.1")
    implementation("org.conscrypt:conscrypt-android:2.5.3")
    implementation("org.bouncycastle:bcprov-jdk15to18:1.81")
    implementation("org.bouncycastle:bcpkix-jdk15to18:1.81")
    implementation("com.google.zxing:core:3.5.3")
}
