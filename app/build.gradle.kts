plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.arcadiagames.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.arcadiagames.tv"
        minSdk = 23
        targetSdk = 35
        // Número da versão cresce a cada build do GitHub: o Android instala por cima, sem desinstalar.
        val run = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toIntOrNull() ?: 1
        versionCode = 100 + run
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionName = "0.3.$run"

        // Chave de desenvolvedor do ScreenScraper: vem dos segredos do GitHub (nunca fica no código).
        fun secret(name: String) = (System.getenv(name) ?: "").replace("\\", "\\\\").replace("\"", "\\\"")
        buildConfigField("String", "SS_DEVID", "\"${secret("SS_DEVID")}\"")
        buildConfigField("String", "SS_DEVPASSWORD", "\"${secret("SS_DEVPASSWORD")}\"")
    }

    // Assinatura fixa do Arcadia: todas as versões têm a mesma chave, então atualizam por cima.
    signingConfigs {
        create("arcadia") {
            storeFile = file("arcadia.keystore")
            storePassword = "arcadia2026"
            keyAlias = "arcadia"
            keyPassword = "arcadia2026"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("arcadia")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("arcadia")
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
        jniLibs {
            useLegacyPackaging = true
        }
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty("roborazzi.test.record", "true")
                it.maxHeapSize = "3g"
                System.getenv("ES_THEMES_DIR")?.let { d -> it.environment("ES_THEMES_DIR", d) }
                System.getenv("ROBO_DIR")?.let { d ->
                    it.systemProperty("robolectric.offline", "true")
                    it.systemProperty("robolectric.dependency.dir", d)
                }
            }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.6.2")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-svg:2.7.0")
    implementation("com.google.mlkit:translate:17.0.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.40.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.40.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
    implementation("androidx.media3:media3-exoplayer:1.5.0")
    implementation("androidx.media3:media3-ui:1.5.0")
    implementation("androidx.media3:media3-datasource:1.5.0")

    // Motor de emulação (frontend libretro) usado também pelo Lemuroid — GPL-3.0
    implementation("com.github.Swordfish90:LibretroDroid:0.14.0")
}
