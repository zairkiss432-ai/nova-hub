plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val apiUrl: String = (project.findProperty("novaApiUrl") as String?) ?: "http://10.0.2.2:8080"

android {
    namespace = "com.novahub.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.novahub.app"
        minSdk = 29            // Android 10+
        targetSdk = 35
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = run
        versionName = "1.0.$run"
        buildConfigField("String", "API_URL", "\"$apiUrl\"")
        // Solo se permite tráfico http si el servidor configurado es http (desarrollo local)
        manifestPlaceholders["cleartext"] = if (apiUrl.startsWith("http://")) "true" else "false"
    }

    signingConfigs {
        // Clave fija (de depuración) incluida en el repositorio: así cada versión nueva se instala encima de la anterior.
        getByName("debug") {
            storeFile = file("nova-debug.jks")
            storePassword = "novahub123"
            keyAlias = "nova"
            keyPassword = "novahub123"
        }
        // Firma de release propia si defines estas variables de entorno; si no, se firma con la clave debug
        // para que el APK sea instalable directamente.
        if (System.getenv("NOVA_KEYSTORE") != null) {
            create("nova") {
                storeFile = file(System.getenv("NOVA_KEYSTORE"))
                storePassword = System.getenv("NOVA_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("NOVA_KEY_ALIAS")
                keyPassword = System.getenv("NOVA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (System.getenv("NOVA_KEYSTORE") != null)
                signingConfigs.getByName("nova") else signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.animation:animation")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // OCR en el dispositivo (escáner y lector de PDF escaneados)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Códigos QR: generar (ZXing) y escanear (escáner de Google, sin permiso de cámara)
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
}
