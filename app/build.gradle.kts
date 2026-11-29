import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Firma propia: la clave vive fuera del repositorio (~/.local/share/pixelcaps/firma.properties).
val firma = Properties().also { p ->
    val f = file("${System.getProperty("user.home")}/.local/share/pixelcaps/firma.properties")
    if (f.exists()) f.inputStream().use { p.load(it) }
}

android {
    namespace = "com.geol.pixelcaps"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.geol.pixelcaps"
        minSdk = 33
        targetSdk = 37
        versionCode = 4
        versionName = "1.2"
    }

    signingConfigs {
        if (firma.getProperty("archivo") != null) {
            create("propia") {
                storeFile = file(firma.getProperty("archivo"))
                storePassword = firma.getProperty("clave")
                keyAlias = firma.getProperty("alias")
                keyPassword = firma.getProperty("clave")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("propia")
        }
        debug {
            // La misma clave: así se puede pasar de depuración a optimizada sin desinstalar.
            signingConfigs.findByName("propia")?.let { signingConfig = it }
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

    androidResources {
        // Las fuentes se leen directo del APK, sin descomprimir.
        noCompress += listOf("ttf")
        // Solo español: no empaquetar traducciones de las librerías.
        localeFilters += listOf("es")
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.dynamicanimation)
    implementation(libs.androidx.datastore.preferences)
    // Aplica el perfil de arranque (baseline-prof.txt) al instalar: la isla corre compilada desde el primer uso.
    implementation(libs.androidx.profileinstaller)

    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
}
