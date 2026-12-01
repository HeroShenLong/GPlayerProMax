plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.gaorfan.gplayerpromax"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.gaorfan.gplayerpromax"
        minSdk = 26
        targetSdk = 36
        versionCode = 730
        versionName = "7.3.0"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            excludes += setOf("lib/x86/**", "lib/x86_64/**")
        }
    }

    androidResources {
        noCompress += listOf("onnx", "json", "txt", "tsv")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "2048m"
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val media3Version = "1.10.1"

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
    implementation("androidx.media3:media3-exoplayer:$media3Version")
    implementation("androidx.media3:media3-ui:$media3Version")
    // LibVLC provides the broad codec fallback for WMV/VC-1, HEVC variants and older containers.
    implementation("org.videolan.android:libvlc-all:3.7.5")
    // V7.0 Offline AI Real-Time Subtitle Engine: Sherpa-ONNX (static ORT) + ONNX Runtime Android (MarianMT/FuguMT)
    implementation(files("libs/sherpa-onnx-static-link-onnxruntime-2.0.3.aar"))
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.20.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.20.0")
}
