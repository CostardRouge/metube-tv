plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// package.json is the one place the version is written (CLAUDE.md, rule 4).
val appVersion = Regex("\"version\":\\s*\"(\\d+)\\.(\\d+)\\.(\\d+)\"").find(rootProject.file("package.json").readText())
    ?.groupValues ?: error("package.json holds no x.y.z version")

android {
    namespace = "com.costardrouge.metubetv"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.costardrouge.metubetv"
        minSdk = 26
        targetSdk = 34
        versionCode = appVersion.drop(1).fold(0) { code, part -> code * 100 + part.toInt() }
        versionName = appVersion.drop(1).joinToString(".")
    }

    buildTypes {
        release {
            // R8 and the libraries' baseline profiles: Compose runs far
            // smoother than in a debug build. Signed with the debug key so it
            // installs over the debug build, and so the launcher's answer on
            // the card (pinned to the certificate) stays.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("debug")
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
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.tv:tv-material:1.1.0")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.20.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("androidx.media3:media3-exoplayer:1.4.1")
    implementation("androidx.media3:media3-ui:1.4.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Installs the baseline profiles shipped by Compose and Media3 at install time.
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for unit tests: Android's copy is a stub off-device.
    testImplementation("org.json:json:20240303")
}
