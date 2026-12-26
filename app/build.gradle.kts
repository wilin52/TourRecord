import java.io.StringReader
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// 高德 Key 不写进仓库：优先读取 local.properties 中的 amap.api.key，
// 其次读取 Gradle 属性（-Pamap.api.key=...）或环境变量 AMAP_API_KEY。
val localPropertiesText = providers.fileContents(
    rootProject.layout.projectDirectory.file("local.properties")
).asText.orNull.orEmpty()
val localProperties = Properties().apply {
    if (localPropertiesText.isNotBlank()) load(StringReader(localPropertiesText))
}
val amapApiKey: String = providers.gradleProperty("amap.api.key").orNull
    ?: localProperties.getProperty("amap.api.key")
    ?: System.getenv("AMAP_API_KEY")
    ?: ""
val escapedAmapApiKey = amapApiKey.replace("\\", "\\\\").replace("\"", "\\\"")

android {
    namespace = "com.wilin.tourrecord"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.wilin.tourrecord"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 高德 SDK 从 Manifest 读取 Key；未配置时为空字符串，地图会显示配置提示。
        manifestPlaceholders["amapApiKey"] = amapApiKey
        buildConfigField("String", "AMAP_API_KEY", "\"$escapedAmapApiKey\"")
    }

    signingConfigs {
        // 使用仓库内自带的调试证书，保证在任意环境（CI/沙箱）都能直接构建。
        getByName("debug") {
            storeFile = rootProject.file("keystore/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.exifinterface)
    implementation(libs.coil.compose)
    implementation(libs.gson)

    // 高德地图 + 逆地理编码（POI 名称）
    implementation(libs.amap.map)
    implementation(libs.amap.geocode)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
