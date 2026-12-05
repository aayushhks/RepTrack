import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// The Wear OS companion app. It has the same application id as the phone app and is signed
// with the same key, which is what lets the two talk over the Wear OS Data Layer.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "edu.bu.reptrack.wear"
    compileSdk = 36

    defaultConfig {
        applicationId = "edu.bu.reptrack"
        // Wear OS 3 and newer.
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    // Compose for Wear OS. Not the phone's Material 3: the watch has its own components.
    implementation(libs.androidx.wear.compose.foundation)
    implementation(libs.androidx.wear.compose.material3)
    // The Data Layer, to hear from the phone, and Health Services, for heart rate.
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.androidx.health.services.client)

    testImplementation(libs.junit)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
