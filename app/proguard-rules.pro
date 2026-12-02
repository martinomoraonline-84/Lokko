-keep class com.lokko.applock.** { *; }
-keepclassmembers class * extends android.accessibilityservice.AccessibilityService { *; }
-keepclassmembers class * extends android.app.admin.DeviceAdminReceiver { *; }

# ===== Credential Manager + Google Sign-In =====
-keep class androidx.credentials.** { *; }
-keep interface androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keepattributes Signature,InnerClasses,EnclosingMethod

# ===== Firebase (Auth / Firestore / Remote Config) =====
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
