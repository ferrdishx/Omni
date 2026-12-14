import java.io.File
import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.ksp)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

val engineResources = layout.buildDirectory.dir("generated/engineResources")
val bundleDownloadEngine by tasks.registering {
    val binary = engineResources.map { it.file("raw/ytdlp") }
    outputs.file(binary)
    doLast {
        val target = binary.get().asFile
        target.parentFile.mkdirs()
        val temporary = File(target.parentFile, "ytdlp.tmp")
        try {
            val connection = URI(
                "https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.06/yt-dlp"
            ).toURL().openConnection().apply {
                connectTimeout = 30_000
                readTimeout = 60_000
            }
            connection.getInputStream().use { input ->
                temporary.outputStream().use { output -> input.copyTo(output) }
            }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(temporary.readBytes())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(digest == "72dc239eb5d7706361f166198753981d5353ef2d44672d0a5034a57ce595b26d") {
                "Download engine checksum does not match"
            }
            check(temporary.renameTo(target)) { "Could not install the bundled download engine" }
        } finally {
            temporary.delete()
        }
    }
}
tasks.named("preBuild") { dependsOn(bundleDownloadEngine) }

val previewKeystore = providers.gradleProperty("omni.previewKeystore").orNull

android {
    sourceSets.getByName("main").res.srcDir(engineResources.get().asFile)
    namespace = "com.omni.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.omni.app"
        minSdk = 31
        targetSdk = 36
        versionCode = 16
        versionName = "1.9.0"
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

    if (previewKeystore != null) {
        signingConfigs.getByName("debug").storeFile = file(previewKeystore)
    }

    buildTypes {
        debug {
            applicationIdSuffix = if (previewKeystore != null) ".preview" else ".ci"
            versionNameSuffix = "-preview"
            manifestPlaceholders["omniAppLabel"] = if (previewKeystore != null) "Omni Preview" else "Omni CI Preview"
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
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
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
    implementation("io.github.neoruaa.glasmio:glasmio-ui:0.1.6")
    implementation("io.github.kyant0:backdrop:1.0.6")
    implementation("io.github.kyant0:shapes:1.2.0")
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
