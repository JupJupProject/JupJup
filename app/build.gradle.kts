plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
}

android {
    namespace = "com.jupjup.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.jupjup.app"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    // Firebase 라이브러리 버전 관리
    implementation(platform("com.google.firebase:firebase-bom:34.7.0"))

// 로그인 및 사용자 인증
    implementation("com.google.firebase:firebase-auth")

// 데이터 저장 및 조회
    implementation("com.google.firebase:firebase-firestore")
}