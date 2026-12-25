import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun loadProperties(name: String) = Properties().apply {
    rootProject.file(name).takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

val localProperties = loadProperties("local.properties")
val keystoreProperties = loadProperties("keystore.properties")

fun setting(name: String, default: String = ""): String =
    localProperties.getProperty(name)?.takeIf { it.isNotBlank() }
        ?: providers.gradleProperty(name).orNull?.takeIf { it.isNotBlank() }
        ?: default

fun quoted(value: String) = "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "org.gdgcu.tapbattle"
    compileSdk = 36

    defaultConfig {
        // Differs from the workshop starter so both can be installed on one phone.
        applicationId = "org.gdgcu.tapbattle.live"
        minSdk = 26
        targetSdk = 36
        // Shown to people as versionName. This hidden number must always go up, or phones refuse the update.
        versionCode = 9
        versionName = "1.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "FIREBASE_DATABASE_URL", quoted(setting("firebaseDatabaseUrl")))
        buildConfigField("String", "FIREBASE_WEB_API_KEY", quoted(setting("firebaseWebApiKey")))
        buildConfigField("String", "AUTH_BASE_URL", quoted("https://identitytoolkit.googleapis.com"))
        buildConfigField("String", "TOKEN_BASE_URL", quoted("https://securetoken.googleapis.com"))
    }

    signingConfigs {
        if (keystoreProperties.getProperty("storeFile") != null) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            // Lets a debug build talk to the local Firebase Emulator Suite. Release always uses production hosts.
            providers.gradleProperty("emulatorDatabaseUrl").orNull?.let {
                buildConfigField("String", "FIREBASE_DATABASE_URL", quoted(it))
            }
            providers.gradleProperty("emulatorAuthUrl").orNull?.let {
                buildConfigField("String", "AUTH_BASE_URL", quoted("$it/identitytoolkit.googleapis.com"))
                buildConfigField("String", "TOKEN_BASE_URL", quoted("$it/securetoken.googleapis.com"))
                buildConfigField("String", "FIREBASE_WEB_API_KEY", quoted("emulator"))
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Without keystore.properties the APK is signed with this machine's debug key:
            // fine for sideloading, not accepted by Play.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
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
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.10.00"))
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
