plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.idea90.localfiles"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.idea90.localfiles"
        minSdk = 29
        targetSdk = 35
        // Raise both for every release (F-Droid reads them from here), then push a tag like v1.0.0.
        versionCode = 10
        versionName = "1.0.0"
    }

    signingConfigs {
        // A private key comes from the environment (GitHub secrets in CI). Without one, the
        // build falls back to the test key in the repo so each build still installs over the last.
        create("localfiles") {
            val env = System.getenv()
            storeFile = file(env["LOCALFILES_KEYSTORE"] ?: "localfiles.keystore")
            storePassword = env["LOCALFILES_STORE_PASSWORD"] ?: "localfiles"
            keyAlias = env["LOCALFILES_KEY_ALIAS"] ?: "localfiles"
            keyPassword = env["LOCALFILES_KEY_PASSWORD"] ?: "localfiles"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("localfiles")
        }
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("localfiles")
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
    }
    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    // Music and video playback from files on the phone. No streaming code is used.
    val media3 = "1.5.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("com.google.guava:guava:33.3.1-android")

    // Shizuku: runs file commands with adb's rights, through the Shizuku app on the phone. Talks only to that app.
    val shizuku = "13.1.5"
    implementation("dev.rikka.shizuku:api:$shizuku")
    implementation("dev.rikka.shizuku:provider:$shizuku")

    testImplementation("junit:junit:4.13.2")
}
