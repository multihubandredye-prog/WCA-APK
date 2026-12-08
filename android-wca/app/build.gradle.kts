plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.wca.independente"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.wca.automations"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.1.24"
    }
    signingConfigs {
        create("wcaRelease") {
            val path = System.getenv("WCA_APK_KEYSTORE_PATH")
            val storePass = System.getenv("WCA_APK_STORE_PASSWORD")
            val alias = System.getenv("WCA_APK_KEY_ALIAS")
            val keyPass = System.getenv("WCA_APK_KEY_PASSWORD")
            if (!path.isNullOrBlank()) {
                require(!storePass.isNullOrBlank() && !alias.isNullOrBlank() && !keyPass.isNullOrBlank()) {
                    "Credenciais de assinatura WCA incompletas."
                }
                storeFile = file(path)
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
            }
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName("wcaRelease") }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
        // `continue` dentro de runCatching {} (retomada da agenda) e' aceito pelo
        // compilador da IDE, mas o compilador do CI recusa sem esta opcao.
        freeCompilerArgs += "-Xinline-lambdas-continue-break"
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// Dependências exclusivas de testes locais; não integram o APK.
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
}
