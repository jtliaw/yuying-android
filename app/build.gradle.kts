plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.jtliaw.yuyin"
    compileSdk = 34

    signingConfigs {
        create("release") {
            storeFile = file("../keystore/release.keystore")
            storePassword = "8add58361378131e2d31c40f"
            keyAlias = "yuyinrelease"
            keyPassword = "8add58361378131e2d31c40f"
        }
    }

    defaultConfig {
        applicationId = "com.jtliaw.yuyin"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    flavorDimensions += "variant"
    productFlavors {
        create("full") {
            dimension = "variant"
        }
        // 诊断版：没有无障碍服务，用来判断手机是不是因为无障碍服务而拦截安装
        create("diag") {
            dimension = "variant"
            applicationIdSuffix = ".diag"
            versionNameSuffix = "-diag"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // 用专属证书签名（不是人人都一样的 Android Debug 证书），减少被误判的概率
            signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}
