import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.tvpanel"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.tvpanel"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "0.2"
    }
    // İmza anahtarı depoda tutulmaz; yoksa release APK imzasız derlenir.
    val signing = rootProject.file("../araclar/imza/imza.properties")
    if (signing.exists()) {
        val values = Properties().apply { signing.inputStream().use { load(it) } }
        signingConfigs {
            create("release") {
                storeFile = signing.resolveSibling(values.getProperty("storeFile"))
                storePassword = values.getProperty("storePassword")
                keyAlias = values.getProperty("keyAlias")
                keyPassword = values.getProperty("keyPassword")
            }
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("dev.mobile:dadb:2.0.0")
}
