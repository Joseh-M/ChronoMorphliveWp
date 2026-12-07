import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Optional release signing: supplied by the GitHub workflow through environment variables.
val ksPath: String? = System.getenv("KEYSTORE_FILE")
val hasKeystore = ksPath != null && File(ksPath).exists()

android {
    namespace = "com.chronomorph.livewp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.chronomorph.livewp"
        minSdk = 26
        targetSdk = 36
        versionCode = 30100
        versionName = "3.1.0"
    }

    signingConfigs {
        if (hasKeystore) {
            create("release") {
                storeFile = File(ksPath!!)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Falls back to the debug key so the APK is installable even without your own keystore.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
