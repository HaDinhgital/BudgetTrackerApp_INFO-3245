plugins {
    alias(libs.plugins.android.application)
    // KSP generates the Room database code from our @Entity/@Dao classes
    alias(libs.plugins.ksp)
    // Reads app/google-services.json so the app knows which Firebase project to use
    alias(libs.plugins.google.services)
}

android {
    namespace = "com.example.budgettrackerapp"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.budgettrackerapp"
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
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.fragment:fragment-ktx:1.8.5")
    implementation("androidx.coordinatorlayout:coordinatorlayout:1.2.0")
    // Pie chart on the Home screen
    implementation(libs.mpandroidchart)
    // Room: local SQLite database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    // Firebase Authentication (email + password login). The BoM picks matching Firebase versions.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    // Firestore: cloud database for "Back up to cloud" / "Restore from cloud"
    implementation(libs.firebase.firestore)
    // Adds .await() so coroutines can wait for Firebase tasks
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
}