import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.ksp)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

android {
    namespace = "com.omni.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.omni.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1_beta"
        manifestPlaceholders["omniAppLabel"] = "@string/app_name"
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-preview"
            manifestPlaceholders["omniAppLabel"] = "Omni Preview"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            val props = Properties()
            val propFile = file("../local.properties")
            if (propFile.exists()) {
                val input = propFile.inputStream()
                props.load(input)
                input.close()
            }

            if (props.containsKey("keystore.path")) {
                println("OMNI BUILD: Applying official RELEASE signature.")
                signingConfig = signingConfigs.create("release") {
                    storeFile = file(props.getProperty("keystore.path"))
                    storePassword = props.getProperty("keystore.password")
                    keyAlias = props.getProperty("key.alias")
                    keyPassword = props.getProperty("key.password")
                }
            } else {
                println("OMNI BUILD: Keystore not found in local.properties. Using DEBUG key.")
                signingConfig = signingConfigs.getByName("debug")
            }

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        jniLibs.useLegacyPackaging = true
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.youtubedl.android)
    implementation(libs.ffmpeg.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.compose.fonts)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.text)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.androidx.palette)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.mediarouter)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.media3.common)

    debugImplementation(libs.androidx.ui.tooling)
}
