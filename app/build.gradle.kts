plugins {
    alias(libs.plugins.agp.app)
}

android {
    // Unique ID for this module's APK. Change this if you want your own package name.
    namespace = "com.example.statusbarclockcustomizer"
    // Required by io.github.libxposed:service:102.0.0 (Android 17).
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.statusbarclockcustomizer"

        // libxposed modern API requires minSdk >= 26 (Android 8.0).
        minSdk = 26

        // Target SDK of the module APK. This is independent of the phone's Android version.
        targetSdk = 35

        // Current pre-release version. The first stable release will be 1.0.0.
        versionCode = 4
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            // Keep it simple for a first module. You can enable minify later.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // Debug build is what we will verify.
        }
    }

    compileOptions {
        // Java 17 is widely supported and sufficient for this module.
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            // IMPORTANT: keep the Xposed module metadata resources.
            merges += "META-INF/xposed/*"
        }
    }
}

dependencies {
    // The modern libxposed API. compileOnly = provided by the LSPosed framework at runtime.
    // Do NOT use `implementation` here, or you'll bundle the API into the APK unnecessarily.
    compileOnly(libs.libxposed.api)

    // Service helper used by the module's own Settings UI in the app process.
    // This one IS bundled: SystemUI never loads these UI classes, and the app needs
    // XposedService/XposedServiceHelper to talk to the LSPosed framework.
    implementation(libs.libxposed.service)

    // Local JVM unit tests only; JUnit is not included in the APK.
    testImplementation(libs.junit)
}
