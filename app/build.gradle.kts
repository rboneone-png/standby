plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val appVersion = providers.gradleProperty("appVersion").get()
val (major, minor, patch) = appVersion.split(".").map { it.toInt() }

android {
    namespace = "io.github.rboneone.standby"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.rboneone.standby"
        minSdk = 29
        targetSdk = 36
        versionName = appVersion
        versionCode = major * 10000 + minor * 100 + patch
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // 自用 App：固定金鑰放在 repo，確保新版能直接覆蓋安裝。
    signingConfigs {
        create("release") {
            storeFile = rootProject.file("signing/standby.jks")
            storePassword = "796b5dcb9b17fc0306ecc905ebb9c7dd"
            keyAlias = "standby"
            keyPassword = "796b5dcb9b17fc0306ecc905ebb9c7dd"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        aidl = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.09.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2025.09.00"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}
