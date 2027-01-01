import java.util.Properties

plugins { id("com.android.application") }

// The release key lives outside the project. Without it, release builds come out unsigned.
val signingFile = File(System.getProperty("user.home"), ".android/tapittv-signing.properties")
val signing = Properties().apply { if (signingFile.exists()) signingFile.inputStream().use(::load) }

android {
    namespace = "com.tvtap.remote"
    compileSdk { version = release(36) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "com.tvtap.remote"
        minSdk = 30
        targetSdk = 36
        // Test builds before 1.0 used the numbers up to 13, and Android refuses to go backwards.
        versionCode = 15
        versionName = "1.1"
    }
    signingConfigs {
        if (signingFile.exists()) create("release") {
            storeFile = file(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("storePassword")
        }
    }
    buildTypes {
        // A separate ID, because a debug build cannot update an installed release build.
        debug { applicationIdSuffix = ".debug" }
        release { signingConfig = signingConfigs.findByName("release") }
    }
    packaging { resources.excludes += "META-INF/*.kotlin_module" }
}

dependencies {
    implementation("dev.mobile:dadb:2.0.0")
    implementation("com.squareup.okio:okio:3.19.0")
    testImplementation("junit:junit:4.13.2")
}
