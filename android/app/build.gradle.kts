import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "de.ratio.themes"
    compileSdk = 36

    defaultConfig {
        applicationId = "de.ratio.themes"
        minSdk = 31
        targetSdk = 36
        versionCode = (System.getenv("RT_VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("RT_VERSION_NAME") ?: "0.0-lokal"
    }

    // Signaturschlüssel: liegt verschlüsselt im Repo (keystore/release.jks.enc), die CI entschlüsselt ihn
    // mit dem Secret KEYSTORE_PASSWORD. Ohne Schlüssel wird mit dem Debug-Schlüssel signiert.
    val ks = System.getenv("RT_KEYSTORE")
    signingConfigs {
        create("ratio") {
            if (ks != null) {
                storeFile = file(ks)
                storePassword = System.getenv("RT_KEYSTORE_PASSWORD")
                keyAlias = "ratiothemes"
                keyPassword = System.getenv("RT_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (ks != null) signingConfigs.getByName("ratio") else signingConfigs.getByName("debug")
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

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.hiddenapibypass)

    testImplementation(libs.junit)
}
