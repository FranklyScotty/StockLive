plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.stocklive"
    compileSdk {
        version = release(37)
    }
    defaultConfig {
        applicationId = "com.example.stocklive"
        minSdk = 31
        targetSdk = 37
        versionCode = 11
        versionName = "1.10"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    testImplementation(libs.junit)
}
