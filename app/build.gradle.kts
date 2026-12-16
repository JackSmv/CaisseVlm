import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.caisse.vlm"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.caisse.vlm"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Association Google Sheet connection, built into the app so every new install syncs without typing it.
        // Kept out of git: set caisse.syncUrl and caisse.syncSecret in local.properties (empty = not configured).
        val local = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        }
        fun quoted(key: String) = "\"" + local.getProperty(key, "").trim().replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        buildConfigField("String", "DEFAULT_SYNC_URL", quoted("caisse.syncUrl"))
        buildConfigField("String", "DEFAULT_SYNC_SECRET", quoted("caisse.syncSecret"))
        buildConfigField("boolean", "SANDBOX", "false")
    }

    // Release signing: keystore.properties (not in git) at the project root. Without it, the release APK is unsigned.
    val signing = Properties().apply {
        rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    signingConfigs {
        if (signing.getProperty("storeFile") != null) {
            create("release") {
                storeFile = file(signing.getProperty("storeFile"))
                storePassword = signing.getProperty("storePassword")
                keyAlias = signing.getProperty("keyAlias")
                keyPassword = signing.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Debug builds use the same key when it is available: "Run" from Android Studio then updates a phone
        // that installed the release APK (Android refuses an update signed with another key).
        debug {
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // Test copy of the app, installed next to the real one (other id, own database): never connected
        // to the association's sheet, filled with demo data. ./gradlew installSandbox
        create("sandbox") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".sandbox"
            versionNameSuffix = "-sandbox"
            matchingFallbacks += "debug"
            buildConfigField("String", "DEFAULT_SYNC_URL", "\"\"")
            buildConfigField("String", "DEFAULT_SYNC_SECRET", "\"\"")
            buildConfigField("boolean", "SANDBOX", "true")
        }
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.work.runtime.ktx)
    // Connection QR codes: scanning (Google Play services, no camera permission) and drawing.
    implementation(libs.gms.code.scanner)
    implementation(libs.zxing.core)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
