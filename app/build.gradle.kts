plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    // The in-app language picker switches between all bundled locales, so the AAB must not split
    // string resources by language: Play would install only the device's languages.
    bundle {
        language {
            enableSplit = false
        }
    }
    sourceSets.getByName("androidTest").assets.srcDir("schemas")
    namespace = "dev.folio.notes"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.folio.notes"
        minSdk = 26
        targetSdk = 36
        versionCode = 12
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("review") {
            initWith(getByName("release"))
            applicationIdSuffix = ".review"
            matchingFallbacks += "release"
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    lint {
        abortOnError = true
        warningsAsErrors = false
        checkReleaseBuilds = false
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.animation)
    implementation(libs.fluent.icons)
    implementation(libs.expressive.motion)
    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}

// Root documents are the single source of truth for their in-app copies: PRIVACY.md becomes
// res/raw/privacy_policy and LICENSE (the GPLv3 text) becomes res/raw/project_license, byte for byte.
abstract class CopyBundledDocuments : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val privacyPolicy: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val projectLicense: RegularFileProperty

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun copy() {
        val raw = outputDir.get().asFile.resolve("raw").apply { mkdirs() }
        privacyPolicy.get().asFile.copyTo(raw.resolve("privacy_policy.md"), overwrite = true)
        projectLicense.get().asFile.copyTo(raw.resolve("project_license.txt"), overwrite = true)
    }
}

val copyBundledDocuments = tasks.register<CopyBundledDocuments>("copyBundledDocuments") {
    privacyPolicy.set(rootProject.layout.projectDirectory.file("PRIVACY.md"))
    projectLicense.set(rootProject.layout.projectDirectory.file("LICENSE"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.res?.addGeneratedSourceDirectory(copyBundledDocuments, CopyBundledDocuments::outputDir)
    }
}

// JVM tests compare the bundled copies with their root sources.
tasks.withType<Test>().configureEach {
    val bundled = copyBundledDocuments.flatMap { it.outputDir }
    inputs.dir(bundled).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("bundledDocuments")
    doFirst { systemProperty("folio.bundledDocuments", bundled.get().asFile.absolutePath) }
}

apply(from = rootProject.file("gradle/dependency-policy.gradle"))
