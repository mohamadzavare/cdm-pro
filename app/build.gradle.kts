plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.cdm.pro"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.cdm.pro"
        minSdk = 26
        targetSdk = 34
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        versionCode = 10
        versionName = "3.4"
    }

    // ONE fixed signing key for every build (debug + release), committed in
    // keystore/cdm-pro.jks, so updates always install over the previous
    // version. NEVER replace or lose this keystore.
    signingConfigs {
        create("cdmpro") {
            storeFile = file("../keystore/cdm-pro.jks")
            storePassword = (project.findProperty("CDM_STORE_PASSWORD") as String?) ?: "cdmpro123"
            keyAlias = (project.findProperty("CDM_KEY_ALIAS") as String?) ?: "cdmpro"
            keyPassword = (project.findProperty("CDM_KEY_PASSWORD") as String?) ?: "cdmpro123"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("cdmpro")
        }
        release {
            signingConfig = signingConfigs.getByName("cdmpro")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.4")
    implementation("androidx.navigation:navigation-compose:2.7.7")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    // BitTorrent engine (libtorrent via jlibtorrent, arm64 + arm native libs)
    implementation("com.frostwire:jlibtorrent:1.2.0.18")
    implementation("com.frostwire:jlibtorrent-android-arm64:1.2.0.18")
    implementation("com.frostwire:jlibtorrent-android-arm:1.2.0.18")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
