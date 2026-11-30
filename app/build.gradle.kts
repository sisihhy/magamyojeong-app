import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

if (file("google-services.json").exists()) { apply(plugin = "com.google.gms.google-services") }

// Normal installs share the online project. Emulator tests must opt in explicitly.
val firebaseEnvironment = providers.gradleProperty("firebaseEnvironment").getOrElse("online")
check(firebaseEnvironment in setOf("online", "emulator")) { "firebaseEnvironment must be online or emulator" }
val useFirebaseEmulators = firebaseEnvironment == "emulator"

android {
    namespace = "com.jsh.magamyojeong"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.jsh.magamyojeong"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { buildConfig = true; viewBinding = true }

    buildTypes {
        debug {
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", useFirebaseEmulators.toString())
            buildConfigField("int", "FIREBASE_AUTH_PORT", providers.gradleProperty("firebaseAuthPort").getOrElse("9099"))
            buildConfigField("int", "FIREBASE_FIRESTORE_PORT", providers.gradleProperty("firebaseFirestorePort").getOrElse("8080"))
            buildConfigField("int", "FIREBASE_STORAGE_PORT", providers.gradleProperty("firebaseStoragePort").getOrElse("9199"))
            buildConfigField("String", "FIREBASE_EMULATOR_PROJECT", "\"${providers.gradleProperty("firebaseEmulatorProject").getOrElse("demo-magamyojung")}\"")
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"${providers.gradleProperty("firebaseEmulatorHost").getOrElse("10.0.2.2")}\"")
        }
        release {
            buildConfigField("boolean", "USE_FIREBASE_EMULATORS", "false")
            buildConfigField("int", "FIREBASE_AUTH_PORT", "9099")
            buildConfigField("int", "FIREBASE_FIRESTORE_PORT", "8080")
            buildConfigField("int", "FIREBASE_STORAGE_PORT", "9199")
            buildConfigField("String", "FIREBASE_EMULATOR_PROJECT", "\"\"")
            buildConfigField("String", "FIREBASE_EMULATOR_HOST", "\"\"")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_11)
    }
}

dependencies {
    // Same XML/Fragment Navigation and RecyclerView APIs as the class exercises.
    implementation("androidx.navigation:navigation-fragment-ktx:2.6.0")
    implementation("androidx.navigation:navigation-ui-ktx:2.6.0")
    implementation("androidx.recyclerview:recyclerview:1.2.1")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation("androidx.test.espresso:espresso-intents:3.7.0")
    implementation(platform("com.google.firebase:firebase-bom:34.19.0"))
    implementation("com.google.firebase:firebase-analytics")
    // Required by the four midterm flows; debug routes all data and files to local emulators.
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-storage")
}

// A production build must have its own reviewed Firebase service configuration.
tasks.matching { it.name == "preReleaseBuild" }.configureEach {
    doFirst { check(file("google-services.json").exists()) { "Release requires app/google-services.json and approved Firebase service setup." } }
}

// An online APK must never silently connect to the local demo backend.
tasks.matching { it.name == "preDebugBuild" }.configureEach {
    doFirst {
        if (!useFirebaseEmulators) check(file("google-services.json").exists()) {
            "Online debug requires app/google-services.json. Use -PfirebaseEnvironment=emulator for local tests."
        }
    }
}
