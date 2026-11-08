plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.rangermobu.memegen"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.rangermobu.memegen"
        minSdk = 29 // RELATIVE_PATH MediaStore (album Memegen) sans permission de stockage
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug") // à remplacer par une clé fixe avant publication
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2") // tests JVM seulement : rien d'embarqué dans l'APK
}
