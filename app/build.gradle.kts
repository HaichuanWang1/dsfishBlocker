plugins {
    id("com.android.application")
}

android {
    namespace = "dev.dsfish.blocker"
    compileSdk = 37

    defaultConfig {
        applicationId = "dev.dsfish.blocker"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = "0.2.0"
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    flavorDimensions += "api"
    productFlavors {
        // 新框架（libxposed 101/102）+ 旧框架回落
        create("hybrid") {
            dimension = "api"
        }
        // 只带经典 Xposed 入口，给 LSPosed 1.x / API 100 及以下
        create("legacy") {
            dimension = "api"
            applicationIdSuffix = ".legacy"
            versionNameSuffix = "-legacy"
        }
    }

    sourceSets {
        getByName("hybrid") {
            assets.srcDirs("src/hybrid/assets")
            resources.srcDirs("src/hybrid/resources")
        }
        getByName("legacy") {
            assets.srcDirs("src/legacy/assets")
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // 开发期用 debug 签名，方便 adb install -r 覆盖安装
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    packaging {
        resources {
            merges += "META-INF/xposed/*"
        }
    }

    lint {
        abortOnError = false
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:102.0.0")
    compileOnly("de.robv.android.xposed:api:82")
    implementation("io.github.libxposed:service:102.0.0")

    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.preference:preference-ktx:1.2.1")

    // 设置页：Material 3 组件 + 列表
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.core:core-ktx:1.13.1")

    testImplementation("junit:junit:4.13.2")
    // Android 的 org.json 在 JVM 单测里是桩，换成真实实现
    testImplementation("org.json:json:20240303")
}
