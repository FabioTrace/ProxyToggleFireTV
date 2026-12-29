plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

val permanentStorePath = System.getenv("PROXY_KEYSTORE_FILE")
val permanentStorePassword = System.getenv("PROXY_KEYSTORE_PASSWORD")

android {
    namespace = "com.firetv.proxytoggle"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.firetv.proxytoggle"
        minSdk = 22
        targetSdk = 28
        versionCode = 4
        versionName = "1.2.1"
    }

    signingConfigs {
        create("permanentRelease") {
            if (!permanentStorePath.isNullOrBlank()) {
                storeFile = file(permanentStorePath)
            }
            storePassword = permanentStorePassword
            keyPassword = permanentStorePassword
            keyAlias = "proxy-fire-tv"
            storeType = "PKCS12"
        }
    }

    buildTypes {
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("permanentRelease")
        }
        create("migration") {
            initWith(getByName("release"))
            isDebuggable = true
            signingConfig = signingConfigs.getByName("permanentRelease")
            matchingFallbacks += listOf("release")
        }
    }

    // Distribuicao por ADB no Fire OS: a exigencia de target SDK do Google Play
    // nao se aplica. Todos os demais avisos e erros de lint continuam ativos.
    lint {
        disable += "ExpiredTargetSdkVersion"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
