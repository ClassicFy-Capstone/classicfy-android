plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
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

        // Backend API origin, supplied at build time (-Pclassicfy.apiBaseUrl=https://host/).
        // Empty means "not configured": the network layer then refuses to start.
        val apiBaseUrl = providers.gradleProperty("classicfy.apiBaseUrl").orNull.orEmpty().trim()
        if (apiBaseUrl.isNotEmpty()) {
            require(Regex("https://[A-Za-z0-9.-]+(:[0-9]{1,5})?/[A-Za-z0-9._~/-]*").matches(apiBaseUrl)) {
                "classicfy.apiBaseUrl must be an https URL with a trailing path, no credentials or query"
            }
        }
        buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")

        // Supabase Auth origin and Publishable Key, supplied at build time. Both are public client
        // settings (never a secret/service-role key). Empty means "not configured". The regexes
        // admit no quote or backslash, so the values are safe inside a Java string literal, and the
        // error messages never repeat the input. The app validates the pair again at runtime.
        val supabaseUrl = providers.gradleProperty("classicfy.supabaseUrl").orNull.orEmpty().trim()
        val supabasePublishableKey =
            providers.gradleProperty("classicfy.supabasePublishableKey").orNull.orEmpty().trim()
        if (supabaseUrl.isNotEmpty()) {
            require(Regex("https://[A-Za-z0-9.-]+/?").matches(supabaseUrl)) {
                "classicfy.supabaseUrl must be an https origin (host only, no credentials, port, path or query)"
            }
        }
        if (supabasePublishableKey.isNotEmpty()) {
            require(Regex("sb_publishable_[A-Za-z0-9_-]{16,200}").matches(supabasePublishableKey)) {
                "classicfy.supabasePublishableKey must be a Supabase publishable key (sb_publishable_...)"
            }
        }
        buildConfigField("String", "SUPABASE_URL", "\"$supabaseUrl\"")
        buildConfigField("String", "SUPABASE_PUBLISHABLE_KEY", "\"$supabasePublishableKey\"")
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
        buildConfig = true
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
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.supabase.auth)
    implementation(libs.ktor.client.android)
    testImplementation(libs.junit)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.ktor.client.mock)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    add("deviceRegressionImplementation", libs.androidx.compose.ui.test.manifest)
    add("nonDebugRegressionImplementation", libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
