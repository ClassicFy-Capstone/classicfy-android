plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.classicfy.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.classicfy.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        create("deviceRegression") {
            initWith(getByName("debug"))
            applicationIdSuffix = ".testdebug"
        }
        create("nonDebugRegression") {
            initWith(getByName("debug"))
            isDebuggable = false
            applicationIdSuffix = ".nondebugtest"
        }
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    // deviceRegression reuses the debug-only cover artwork; nonDebugRegression and release do not.
    sourceSets {
        getByName("deviceRegression") {
            res.srcDir("src/debug/res")
        }
    }
    // Keep the normal debug test target unchanged unless device regression is requested.
    if (providers.gradleProperty("classicfy.deviceRegression").orNull == "true") {
        testBuildType = "deviceRegression"
    }
    if (providers.gradleProperty("classicfy.nonDebugRegression").orNull == "true") {
        testBuildType = "nonDebugRegression"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.navigation.compose)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    add("deviceRegressionImplementation", libs.androidx.compose.ui.test.manifest)
    add("nonDebugRegressionImplementation", libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
