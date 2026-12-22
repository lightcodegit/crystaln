import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    // Kotlin — built-in в AGP 9 (org.jetbrains.kotlin.android больше не нужен).
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.crystaln.vpn"
    // biometric 1.4.0 requires 36.1+; Kyant Backdrop's Compose UI 1.13 requires 37.1+.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.crystaln.vpn"
        minSdk = 24
        targetSdk = 35
        versionCode = (project.findProperty("appVersionCode") as String? ?: "1").toInt()
        versionName = project.findProperty("appVersion") as String? ?: "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Native cores (Xray, wireguard-go) ship for every ABI; per-ABI APKs keep
    // typical installs small. A universal APK is still produced.
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")
            isUniversalApk = true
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

    packaging {
        jniLibs {
            // libovpnexec.so (OpenVPN core) is executed as a child process and
            // must be extracted to nativeLibraryDir, not loaded from the APK.
            useLegacyPackaging = true
        }
    }

    testOptions {
        unitTests {
            // Let Robolectric look up its Android resources/config.
            isIncludeAndroidResources = true
        }
    }
}

// kotlinOptions {} удалён в Kotlin 2.5 — compilerOptions DSL (https://kotl.in/u1r8ln).
kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // core-ktx 1.19+ требует AGP 9.1 — вернуть после апгрейда тулчейна.
    implementation("androidx.core:core-ktx:1.13.1")
implementation("androidx.biometric:biometric:1.4.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")

    // BOM 2026.12.00: Compose 1.13.1 + material3 1.5.0 — coherent set with
    // Kyant Backdrop (its transitive Compose 1.13 otherwise skews versions
    // and crashes at runtime, e.g. FlowRow NoSuchMethodError in the editor).
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")

    // Haze — real hardware-accelerated backdrop blur / liquid glass
    // (frosted surfaces that blur the content behind them).
    implementation("dev.chrisbanes.haze:haze:1.6.4")
    implementation("dev.chrisbanes.haze:haze-materials:1.6.4")

    // Kyant Backdrop — настоящий liquid glass (рефракция фона шейдером);
    // включается настройкой «Стекло: Liquid» (альтернатива — своё стекло в ui/glass).
    implementation("io.github.kyant0:backdrop:2.0.2")

    // Xray core bindings (VMess, VLESS, Trojan, Shadowsocks, SOCKS, HTTP, ...).
    implementation(files("libs/libv2ray.aar"))
    // AmneziaWG core (amneziawg-go), built from third_party/amneziawg-android.
    implementation(files("libs/amneziawg.aar"))

    // Camera + bundled QR scanner for the "import from QR code" flow
    // (bundled ML Kit works fully offline).
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")

    // QR encoder for the "share profile" dialog (pure JVM, no Android deps).
    implementation("com.google.zxing:core:3.5.4")

    // Pure-JVM tests for parsers/config builders. Robolectric supplies the
    // android.* implementations (Uri/Base64/org.json) on the host JVM.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")
}
