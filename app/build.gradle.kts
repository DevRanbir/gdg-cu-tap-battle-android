plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProperties = java.util.Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val databaseUrl = localProperties.getProperty("firebaseDatabaseUrl")
    ?.takeIf { it.isNotBlank() }
    ?: providers.gradleProperty("firebaseDatabaseUrl").orElse("").get()

android {
    namespace = "org.gdgcu.tapbattle"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.gdgcu.tapbattle"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        val escapedDatabaseUrl = databaseUrl.replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "FIREBASE_DATABASE_URL", "\"$escapedDatabaseUrl\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.10.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
