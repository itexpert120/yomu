plugins {
    alias(libs.plugins.android.library)
}

// Open Reader's reading page: foliate-js in a WebView, and the page curl. No Readium; the app talks to it through a small Kotlin API.
android {
    namespace = "com.itexpert120.yomu.reader"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions.unitTests.isReturnDefaultValues = true
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.webkit)
    testImplementation(libs.junit)
}
