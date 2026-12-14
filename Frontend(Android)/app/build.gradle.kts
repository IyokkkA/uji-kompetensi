import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

/**
 * Kunci penandatanganan release dibaca dari `keystore.properties` di root proyek
 * (tidak ikut di-commit). Kalau berkas itu tidak ada, build release tetap berjalan
 * tetapi APK-nya belum ditandatangani — cukup untuk demo, bukan untuk distribusi.
 *
 * Cara membuatnya ada di docs/release-build.md.
 */
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
val hasReleaseKeystore = keystorePropertiesFile.exists()

android {
    namespace = "com.example.nutridietapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.nutridietapp"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        // ML Kit membawa pustaka native untuk empat arsitektur. Dua di antaranya
        // (x86, x86_64) hanya dipakai emulator, tetapi ikut masuk APK dan menyumbang
        // sekitar 35 MB. APK untuk HP cukup arm64-v8a + armeabi-v7a.
        // Kalau perlu menjalankan di emulator x86, hapus blok ndk di bawah.
        ndk {
            // Saat menguji di emulator x86_64: ./gradlew assembleDebug -PwithEmulatorAbi
            abiFilters += if (project.hasProperty("withEmulatorAbi")) {
                listOf("arm64-v8a", "armeabi-v7a", "x86_64")
            } else {
                listOf("arm64-v8a", "armeabi-v7a")
            }
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Client ID OAuth "Web application" dari Google Cloud Console.
        // Isi di gradle.properties: GOOGLE_WEB_CLIENT_ID=xxxx.apps.googleusercontent.com
        // Tanpa nilai ini tombol Google disembunyikan (bukan tombol palsu).
        val googleClientId = (project.findProperty("GOOGLE_WEB_CLIENT_ID") as String?) ?: ""
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleClientId\"")
    }

    buildFeatures {
        buildConfig = true
    }

    // Harus dideklarasikan sebelum buildTypes supaya `signingConfigs.getByName("release")`
    // sudah ada saat blok buildTypes dievaluasi.
    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 menyusutkan kode dan membuang resource yang tidak dipakai. Tanpa ini
            // APK rilis berisi seluruh kode debug (dan nama kelas asli tetap terbaca).
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation(libs.androidx.activity)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.mlkit.barcode)
    implementation(libs.mlkit.image.labeling)
    implementation(libs.guava)
    implementation(libs.androidx.constraintlayout)
    // Health Connect: satu API untuk steps, kalori, tidur, berat, sesi olahraga.
    // Sintaks tetap dipakai walau Health Connect belum ada di perangkat.
    implementation(libs.androidx.health.connect)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)
    testImplementation(libs.junit)
    // Implementasi org.json asli untuk unit test (bawaan Android hanya stub).
    testImplementation("org.json:json:20240303")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}