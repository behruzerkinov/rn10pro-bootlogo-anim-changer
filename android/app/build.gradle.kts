plugins {
    alias(libs.plugins.agp.app)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.sweetlogostudio.app"
    compileSdk = 37
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "dev.sweetlogostudio.app"
        minSdk = 33
        targetSdk = 37
        versionCode = 15
        versionName = "0.2.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    // Android only installs an update signed with the same key as the installed app.
    // From v0.2.0 releases are signed with the "sweetlogostudio" release keystore (certificate
    // SHA-256 3f2d39a3…4e1fcc), kept outside the repo. Set the SLS_* variables to it when building
    // a release; without them the build falls back to this machine's debug key, which won't
    // install over a release build.
    val releaseKeystore = System.getenv("SLS_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }

    signingConfigs {
        if (releaseKeystore != null) {
            fun required(name: String): String =
                requireNotNull(System.getenv(name)?.takeIf { it.isNotBlank() }) {
                    "$name must be set when SLS_KEYSTORE_FILE is set"
                }

            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = required("SLS_KEYSTORE_PASSWORD")
                keyAlias = required("SLS_KEY_ALIAS")
                keyPassword = required("SLS_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName(if (releaseKeystore != null) "release" else "debug")
            applicationIdSuffix = ".release"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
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
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.documentfile)
    implementation(libs.miuix.ui.android)
    implementation(libs.miuix.blur.android)
    implementation(libs.libsu.core)
    implementation(libs.libsu.io)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.apng4android.awebp)
    implementation(libs.apng4android.gif)
    testImplementation(libs.junit)
}
