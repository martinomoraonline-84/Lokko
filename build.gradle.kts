// Lokko 2.1 — build script raíz
// Android 17 (API 37) · AGP 8.13.x · Kotlin 2.1.x · Firebase
plugins {
    id("com.android.application") version "8.13.2" apply false
    id("org.jetbrains.kotlin.android") version "2.1.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21" apply false
    // Firebase: procesa app/google-services.json
    id("com.google.gms.google-services") version "4.5.0" apply false
}
