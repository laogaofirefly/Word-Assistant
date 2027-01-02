plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.vocabapp"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.vocabapp"
        minSdk = 24
        targetSdk = 34
        versionCode = 48
        versionName = "1.0.0"

        // 只打包手机/平板通用的 arm 架构，去掉 x86/x86_64 模拟器库，控制 ML Kit 模型体积
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    // 固定 debug 签名密钥，保证本地与 GitHub Actions 每次编译出的 APK 签名一致，可直接覆盖安装
    signingConfigs {
        getByName("debug") {
            storeFile = file("vocab-debug.jks")
            storePassword = "vocabdebug"
            keyAlias = "vocabdebug"
            keyPassword = "vocabdebug"
        }
    }

    buildTypes {
        release {
            // 正式版沿用同一固定签名，老版本可直接覆盖安装、不丢学习数据
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = false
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
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }
    // 内置真人录音需按偏移直接读取（AssetFileDescriptor），不能被 AAPT 压缩
    androidResources {
        noCompress += "default_audio.bin"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    // 离线图片文字识别引擎：ML Kit（中文+英文模型随包内置，不依赖 Google 服务）为主，
    // Tesseract4Android + eng/chi_sim 训练数据作为兜底
    implementation("com.google.mlkit:text-recognition-chinese:16.0.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation(files("libs/tesseract4android-4.8.0.aar"))

    debugImplementation("androidx.compose.ui:ui-tooling")
}
