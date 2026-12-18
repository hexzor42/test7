plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
    id("com.google.gms.google-services")
}
android {
    namespace = "com.messenger.app"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.messenger.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "3.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "API_BASE_URL", "\"https://api.caducei.ru/\"")
    }
    buildTypes {
        release { isMinifyEnabled = false }
        debug {}
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.10" }
}

dependencies {
    val composeBom = "2024.04.00"
    implementation(platform("androidx.compose:compose-bom:$composeBom"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")
    // Networking
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("androidx.datastore:datastore-preferences:1.0.0")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("androidx.media3:media3-exoplayer:1.2.1")
    implementation("io.socket:socket.io-client:2.1.0") { exclude(group = "org.json", module = "json") }
    implementation("androidx.compose.material:material-icons-extended:1.6.7")
    // Room offline cache
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    // Firebase Push
    implementation(platform("com.google.firebase:firebase-bom:33.1.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-analytics")
    // WebRTC for voice/video calls — maintained fork (org.webrtc:google-webrtc 1.0.32006 no longer on Maven Central since JCenter shutdown)
    implementation("io.getstream:stream-webrtc-android:1.3.10")
    // Accompanist permissions for camera/mic
    implementation("com.google.accompanist:accompanist-permissions:0.32.0")
    // WorkManager for offline queue (п.3/14 ТЗ)
    implementation("androidx.work:work-runtime-ktx:2.9.0")
    // TZ 02/04: camera/compression
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.media3:media3-transformer:1.2.1")
}

// Удаляем старые wav если остались в ветке test6 — иначе дубль raw/msg_* (APK-21/23)
tasks.whenTaskAdded {
    if (name == "mergeDebugResources" || name == "mergeReleaseResources") {
        doFirst {
            val rawDir = file("src/main/res/raw")
            val wavs = rawDir.listFiles { f -> f.extension == "wav" } ?: emptyArray()
            if (wavs.isNotEmpty()) {
                println("[Caducei] removing duplicate wav: ${wavs.map{it.name}}")
                wavs.forEach { it.delete() }
            }
        }
    }
}

