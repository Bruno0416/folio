plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}
android {
    namespace = "dev.folio.qa.visual"
    compileSdk = 37
    defaultConfig {
        applicationId = "dev.folio.qa.visual"
        minSdk = 26
        targetSdk = 36
    }
    buildFeatures { compose = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}
dependencies {
    implementation(libs.androidx.activity.compose)
    implementation("androidx.compose.ui:ui:1.12.1")
    implementation("androidx.compose.foundation:foundation:1.12.1")
}

// Match the RC2 dependency-policy receipt for the shared UI, runtime and text modules.
configurations.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group in setOf("androidx.compose.ui", "androidx.compose.runtime",
                "androidx.compose.animation", "androidx.compose.foundation")) useVersion("1.12.1")
    }
}
