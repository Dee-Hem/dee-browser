# ---- WebView / JavascriptInterface ----------------------------------------
# The engine calls these methods from web content through reflection-based
# WebView dispatch, so the annotation and method names must survive R8.
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.deehem.browser.core.PageBridge { *; }
-keep interface com.deehem.browser.core.PageEvents { *; }
-keep class android.webkit.** { *; }
-dontwarn android.webkit.**

# ---- androidx.webkit -------------------------------------------------------
-keep class androidx.webkit.** { *; }
-dontwarn androidx.webkit.**

# ---- Room ------------------------------------------------------------------
# Entities, DAOs and the generated RoomDatabase_Impl are resolved by name.
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keepclassmembers class * {
    @androidx.room.* <methods>;
}
-keep class androidx.room.** { *; }
-dontwarn androidx.room.paging.**

# ---- Compose / Material ----------------------------------------------------
# Library consumer rules cover most of this; these keep the reflective runtime
# and platform entry points used by the UI layer.
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.platform.** { *; }
-keep class androidx.compose.material.** { *; }
-keep class androidx.compose.material3.** { *; }
-dontwarn androidx.compose.**

# ---- Kotlin / coroutines ---------------------------------------------------
-keep class kotlin.Metadata { *; }
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.**

# ---- App models ------------------------------------------------------------
-keepclassmembers class com.deehem.browser.model.** { *; }

# ---- zxing -----------------------------------------------------------------
-keep class com.google.zxing.** { *; }
-dontwarn com.google.zxing.**
