import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

// 发布者可将配置与密钥一同保存在仓库外。显式指定的路径无效时不要静默生成未签名包。
val signingProps = Properties().apply {
    val path = providers.environmentVariable("INTHESEA_SIGNING_PROPERTIES").orNull
    val f = rootProject.file(path ?: "signing.properties")
    if (path != null || f.isFile) f.inputStream().use { load(it) }
}

// 内置入口口令的 SHA-256（小写十六进制），只存摘要不存原文。
// 换口令：先算 `printf '%s' '新口令' | sha256sum`，把结果填到这里重新打包。
val unlockDigest = "068db5511a8c44d9203b2c493e1d2c186b00f0a99b24e01f159a1949231ab634"

android {
    namespace = "com.ricebaby.video"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.ricebaby.inthesea"
        minSdk = 26
        targetSdk = 37
        versionCode = 39
        versionName = "0.28.3-M28d"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // 站点地址内置在安装包里，新用户不必再手输；口令只存摘要，原文不进仓库。
        buildConfigField("String", "DEFAULT_BASE_URL", "\"https://ricebaby-video.pages.dev\"")
        buildConfigField("String", "UNLOCK_SHA256", "\"$unlockDigest\"")
    }

    signingConfigs {
        val storePath = signingProps.getProperty("RELEASE_STORE_FILE")
        if (storePath != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = signingProps.getProperty("RELEASE_STORE_PASSWORD")
                keyAlias = signingProps.getProperty("RELEASE_KEY_ALIAS")
                keyPassword = signingProps.getProperty("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.hilt.android)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    ksp(libs.hilt.compiler)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.exoplayer.dash)
    implementation(libs.androidx.media3.datasource.okhttp)
    implementation(libs.androidx.media3.ui)

    testImplementation(libs.junit)
    testImplementation(libs.mockwebserver)
}
