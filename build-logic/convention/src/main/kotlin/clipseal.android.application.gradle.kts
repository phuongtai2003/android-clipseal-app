plugins {
    id("com.android.application")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

configureAndroid()

android {
    defaultConfig {
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
    }
    buildFeatures.compose = true
    buildTypes {
        release {
            optimization { enable = true }
        }
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

dependencies {
    "implementation"(platform(lib("androidx-compose-bom")))
    "implementation"(lib("androidx-activity-compose"))
    "implementation"(lib("androidx-compose-ui"))
    "implementation"(lib("androidx-compose-material3"))
    "implementation"(lib("hilt-android"))
    "ksp"(lib("hilt-compiler"))
    "testImplementation"(platform(lib("androidx-compose-bom")))
    "testImplementation"(lib("androidx-compose-ui-test-junit4"))
    "testImplementation"(lib("junit"))
    "testImplementation"(lib("robolectric"))
}
