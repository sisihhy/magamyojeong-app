package com.jsh.magamyojeong.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.storage.FirebaseStorage
import com.jsh.magamyojeong.BuildConfig

/** Explicit build environment selects local demo services or the configured online project. */
class FirebaseBackend(context: Context) {
    companion object {
        private val configuredEmulators = java.util.WeakHashMap<FirebaseApp, Boolean>()
    }

    val auth: FirebaseAuth
    val db: FirebaseFirestore
    val storage: FirebaseStorage

    init {
        val app =
            if (BuildConfig.USE_FIREBASE_EMULATORS) {
                FirebaseApp.getApps(context).find { it.name == "midterm-demo" }
                    ?: FirebaseApp.initializeApp(
                        context,
                        FirebaseOptions.Builder()
                            .setProjectId(BuildConfig.FIREBASE_EMULATOR_PROJECT)
                            .setApplicationId("1:123456789:android:1234567890abcdef")
                            .setApiKey("demo-api-key")
                            .setStorageBucket(
                                "${BuildConfig.FIREBASE_EMULATOR_PROJECT}.appspot.com"
                            )
                            .build(),
                        "midterm-demo",
                    )
            } else {
                FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
                    ?: FirebaseApp.initializeApp(
                        context,
                        FirebaseOptions.fromResource(context) ?: error("Firebase 설정 파일이 필요합니다."),
                    )
            }
        auth = FirebaseAuth.getInstance(app)
        db = FirebaseFirestore.getInstance(app)
        storage = FirebaseStorage.getInstance(app)
        storage.maxUploadRetryTimeMillis = 30_000
        storage.maxDownloadRetryTimeMillis = 30_000
        storage.maxOperationRetryTimeMillis = 20_000
        if (BuildConfig.USE_FIREBASE_EMULATORS)
            synchronized(configuredEmulators) {
                if (configuredEmulators[app] != true) {
                    auth.useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, BuildConfig.FIREBASE_AUTH_PORT)
                    db.useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, BuildConfig.FIREBASE_FIRESTORE_PORT)
                    db.firestoreSettings =
                        FirebaseFirestoreSettings.Builder()
                            .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                            .build()
                    storage.useEmulator(BuildConfig.FIREBASE_EMULATOR_HOST, BuildConfig.FIREBASE_STORAGE_PORT)
                    configuredEmulators[app] = true
                }
            }
    }
}
