plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.aperture.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.aperture.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 18
        versionName = "2.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        val safeOnlyBuild = (project.findProperty("safeOnly") as String?)?.toBoolean() == true
        buildConfigField("boolean", "SAFE_ONLY", safeOnlyBuild.toString())

        val traktClientId = System.getenv("TRAKT_CLIENT_ID")?.trim().orEmpty()
        buildConfigField("String", "TRAKT_CLIENT_ID", "\"${traktClientId.replace("\"", "\\\"")}\"")
        val simklEnvClientId = System.getenv("SIMKL_CLIENT_ID")?.trim().orEmpty()
        buildConfigField("String", "SIMKL_CLIENT_ID", "\"${simklEnvClientId.replace("\"", "\\\"")}\"")
        val aniListEnvClientId = System.getenv("ANILIST_CLIENT_ID")?.trim().orEmpty()
        buildConfigField("String", "ANILIST_CLIENT_ID", "\"${aniListEnvClientId.replace("\"", "\\\"")}\"")
        buildConfigField("boolean", "IS_TV_BUILD", "false")
    }

    flavorDimensions += "device"
    productFlavors {
        val simklEnvOverride = System.getenv("SIMKL_CLIENT_ID")?.trim().orEmpty()
        create("mobile") {
            dimension = "device"
            buildConfigField("boolean", "IS_TV_BUILD", "false")
            val mobileSimklId = simklEnvOverride.ifBlank {
                "bf60df69aff4152112dad1118d7afde1c4b8e977f203d98bfdc802c2ed642da0"
            }
            buildConfigField("String", "SIMKL_CLIENT_ID", "\"${mobileSimklId.replace("\"", "\\\"")}\"")
        }
        create("tv") {
            dimension = "device"
            buildConfigField("boolean", "IS_TV_BUILD", "true")
            val tvSimklId = simklEnvOverride.ifBlank {
                "cf260673fa63381be73430b83fdc09b45187a40313346a82cb1e7588bf71e371"
            }
            buildConfigField("String", "SIMKL_CLIENT_ID", "\"${tvSimklId.replace("\"", "\\\"")}\"")
            // Keep com.aperture.app by default so Firebase Google Sign-In & google-services.json work without re-registration.
            // Pass -PtvSeparateAppId=true once com.aperture.app.tv is registered in Firebase Console.
            if ((project.findProperty("tvSeparateAppId") as String?)?.toBoolean() == true) {
                applicationIdSuffix = ".tv"
            }
        }
    }

    signingConfigs {
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            val keystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
            if (!keystorePath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            signingConfig = signingConfigs.getByName("debugConfig")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
            excludes += "/META-INF/INDEX.LIST"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.splashscreen)
    implementation(libs.material)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.okhttp.core)
    // implementation(libs.okhttp.logging) // Unused
    implementation(libs.jsoup)
    implementation(libs.ksoup)
    implementation(libs.rhino)
    implementation(libs.fuzzywuzzy)
    implementation(libs.kotlin.reflect)
    implementation(libs.kotlinx.datetime)
    implementation(libs.kotlinx.io.core)
    implementation(libs.kotlinx.atomicfu)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.cryptography.core)
    implementation(libs.cryptography.provider.optimal)
    implementation(libs.gson)
    implementation(libs.ktor.http)
    implementation(libs.jackson.databind)
    implementation(libs.jackson.module.kotlin)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.datastore.preferences)
    implementation(libs.coil.compose)

    implementation(libs.media3.exoplayer)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.smoothstreaming)
    // implementation(libs.media3.exoplayer.rtsp) // Unused
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    implementation(libs.media3.common)
    implementation(libs.media3.datasource.okhttp)
    implementation(libs.media3.ffmpeg.decoder)

    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    implementation(libs.zxing.core)
    implementation(libs.haze)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.ui.tooling)
}
