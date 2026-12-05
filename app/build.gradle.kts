plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.jtliaw.yuyin"
    compileSdk = 34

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
            // 个人自用：正式版也用调试签名，免去另外做密钥
            signingConfig = signingConfigs.getByName("debug")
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
