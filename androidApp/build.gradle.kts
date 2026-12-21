plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
}

val appVersion: String = providers.gradleProperty("vaani.version").get()

android {
    namespace = "app.vaani.android"
    compileSdk = 35
    defaultConfig {
        applicationId = "app.vaani.android"
        minSdk = 26
        targetSdk = 35
        versionName = appVersion
        versionCode = appVersion.split(".").let { (a, b, c) -> a.toInt() * 10000 + b.toInt() * 100 + c.toInt() }
    }
    signingConfigs {
        create("release") {
            val ks = System.getenv("VAANI_KEYSTORE")
            if (ks != null && file(ks).exists()) {
                storeFile = file(ks)
                storePassword = System.getenv("VAANI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("VAANI_KEY_ALIAS") ?: "vaani"
                keyPassword = System.getenv("VAANI_KEY_PASSWORD") ?: System.getenv("VAANI_KEYSTORE_PASSWORD")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (System.getenv("VAANI_KEYSTORE") != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/INDEX.LIST", "META-INF/io.netty.versions.properties", "DebugProbesKt.bin") }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.activity.compose)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.ktor.okhttp)
    implementation(libs.coroutines.android)
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")
    implementation("androidx.core:core-ktx:1.15.0")
}
