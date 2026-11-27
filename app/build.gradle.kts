plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.tactplan.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.tactplan.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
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
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    sourceSets {
        getByName("main") {
            assets.srcDir(layout.buildDirectory.dir("generated/firebaseConfigAssets"))
        }
    }
}

val syncFirebaseConfigAssets by tasks.registering(Copy::class) {
    val cfg = rootProject.file("firebase-applet-config.json")
    if (cfg.exists()) {
        from(cfg)
    }
    into(layout.buildDirectory.dir("generated/firebaseConfigAssets"))
}

tasks.named("preBuild").configure {
    dependsOn(syncFirebaseConfigAssets)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":modules:database"))
    implementation(project(":modules:map"))
    implementation(project(":modules:drawing"))
    implementation(project(":modules:layer"))
    implementation(project(":modules:symbol"))
    implementation(project(":modules:project"))
    implementation(project(":modules:measurement"))
    implementation(project(":modules:export"))
    implementation(project(":modules:drive"))
    implementation(project(":modules:ui"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.maplibre.android)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
