import com.android.build.api.dsl.ApplicationExtension

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.google.ksp)
    alias(libs.plugins.kotlin.android)
}

configure<ApplicationExtension> {
    namespace = "com.example.zhangwu"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.zhangwu"
        minSdk = 36
        targetSdk = 36
        versionCode = 5
        versionName = "1.5.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // 新增：release 开启 R8 代码压缩与资源压缩，减小安装包体积
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // 新增：release 用本机调试签名，保证手机上的已有安装能直接覆盖升级（换签名=必须卸载，会丢数据）。
            // 若以后要上应用商店，再单独建正式 keystore 并接受一次卸载重装。
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        // 新增：设置页要读 BuildConfig.VERSION_NAME 显示版本号
        buildConfig = true
    }

    testOptions {
        unitTests {
            // 新增：Robolectric 跑 Room 迁移单测需要真实资源与资源 id
            isIncludeAndroidResources = true
        }
    }
}

// 新增：Room schema 导出目录（exportSchema=true 后必须指定，否则编译期报错）
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.material)
    implementation(libs.coil.compose)
    implementation("androidx.compose.material:material-icons-extended")
    implementation("sh.calvin.reorderable:reorderable:3.0.0")
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.6.1")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("androidx.datastore:datastore-preferences:1.0.0")
    // WebDAV 坚果云同步
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // 监听 APP 前后台切换（用于自动同步）
    implementation("androidx.lifecycle:lifecycle-process:2.6.1")
    // 快速添加：ML Kit 中文离线 OCR（bundle 版自带模型，~10MB，已获用户同意）
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    // 新增（P4）：WorkManager 每日检查到期提醒（本地通知，不联网）
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    // 新增：迁移单测要在 JVM 上跑真实 SQLite（Robolectric 提供），不依赖真机
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.6.1")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
android {
    kotlinOptions {
        jvmTarget = "11"
    }
}
