plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val keystore: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "lk.nelum.home"
    compileSdk = 36

    defaultConfig {
        applicationId = "lk.nelum.home"
        minSdk = 23
        targetSdk = 36
        versionCode = 1 // Raise by 1 for every new Play Store upload.
        versionName = "1.0"
    }

    signingConfigs {
        if (keystore != null) create("upload") {
            storeFile = file(keystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = "upload"
            keyPassword = System.getenv("KEYSTORE_PASSWORD")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystore != null) signingConfig = signingConfigs.getByName("upload")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // Keep all three languages in every download, because the app switches language itself.
    bundle { language { enableSplit = false } }
    lint { checkReleaseBuilds = false }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}
