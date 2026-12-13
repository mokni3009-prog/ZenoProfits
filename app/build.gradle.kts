plugins {
    id("com.android.application")
}

val keystorePath = (project.findProperty("keystorePath") as String?) ?: System.getenv("KEYSTORE_PATH")
val keystorePassword = (project.findProperty("keystorePassword") as String?) ?: System.getenv("KEYSTORE_PASSWORD")
val keyAlias = (project.findProperty("keyAlias") as String?) ?: System.getenv("KEY_ALIAS")
val keyPassword = (project.findProperty("keyPassword") as String?) ?: System.getenv("KEY_PASSWORD") ?: keystorePassword

android {
    namespace = "com.zeno.profits"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.zeno.profits"
        minSdk = 23
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    signingConfigs {
        create("release") {
            if (!keystorePath.isNullOrBlank()) {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (!keystorePath.isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
