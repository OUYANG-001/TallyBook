plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.example.tallybook"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.tallybook"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    // ML Kit 文本识别（用于拍照记账 OCR）
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Room 核心库
    implementation ("androidx.room:room-runtime:2.6.1")
    implementation ("androidx.room:room-ktx:2.6.1")
    // 使用 KSP 替代 Kapt，支持 Kotlin 2.0+
    ksp ("androidx.room:room-compiler:2.6.1")
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    implementation("androidx.viewpager2:viewpager2:1.0.0")
    implementation("com.google.android.material:material:1.9.0")
    // ViewModel 和 LiveData 的 Kotlin 扩展（包含 viewModelScope）
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.6.2")
    // Activity 的 Kotlin 扩展（包含 viewModels() 委托）
    implementation("androidx.activity:activity-ktx:1.7.2")
    // 协程核心库
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.fragment:fragment-ktx:1.6.2")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("org.apache.poi:poi-ooxml:5.4.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}