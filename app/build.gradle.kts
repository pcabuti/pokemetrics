import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// La clave de Pokemetrics, solo en el robot de GitHub: el workflow saca el
// fichero del secreto POKEMETRICS_KEYSTORE_BASE64 y pasa aquí su ruta. Sin ella
// (una compilación local), el release se firma con la clave de depuración.
val appKeystore: String? = System.getenv("POKEMETRICS_KEYSTORE")

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.pokemetrics.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.pokemetrics.app"
        minSdk = 26
        targetSdk = 35
        // Cada entrega: versionCode +1 SIEMPRE (es lo que compara Android) y
        // versionName la versión nueva. El robot de GitHub publica v<versionName>.
        versionCode = 36
        versionName = "0.18.0"
    }

    signingConfigs {
        if (appKeystore != null) {
            create("pokemetrics") {
                storeFile = file(appKeystore)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // No puede cambiar NUNCA: si cambia, el APK nuevo no se instala encima
            // del viejo. El robot comprueba su huella (CERT_SHA256, apk.yml).
            signingConfig = signingConfigs.findByName("pokemetrics") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests {
            // Las capturas de pantalla (src/testDebug) leen los datos de la app.
            isIncludeAndroidResources = true
            all {
                // Robolectric baja su Android de Maven Central: por el espejo de
                // Google, que a los servidores de GitHub no les dice 429.
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2/",
                )
                // Copias de pantalla con el dibujado "de verdad" (sombras, recortes...).
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                it.maxHeapSize = "3g"
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.kotlinx.serialization.json)

    // Las imágenes de los Pokémon: se cargan de internet y se guardan en el
    // móvil (Coil, con los GIF animados de Negro y Blanco).
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.svg)

    // Pruebas (las pasa el robot de GitHub antes de publicar): leen el mismo
    // fichero de datos de la app (src/main/assets/pokedex.json).
    testImplementation(libs.junit)

    // Capturas de pantalla (solo src/testDebug, las hace el robot): cada
    // pantalla dibujada de verdad con Robolectric, para revisar el diseño.
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
