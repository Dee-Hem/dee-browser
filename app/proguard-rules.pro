# Keep @JavascriptInterface bridges (the engine resolves them reflectively).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.deehem.browser.core.JsBridge { *; }
-keep class com.deehem.browser.core.BlobBridge { *; }
-keep class com.deehem.browser.core.ContextMenuBridge { *; }

# WebView engine classes and callbacks
-keep class com.deehem.browser.core.** { *; }
-keep class android.webkit.** { *; }
-dontwarn android.webkit.**

# Room
-keep class androidx.room.** { *; }
-keep @androidx.room.Entity class * { *; }
-dontwarn androidx.room.paging.**

# Compose / Kotlin metadata used by Compose runtime
-keep class androidx.compose.runtime.** { *; }
-dontwarn androidx.compose.**

# Keep model classes used by org.json reflection-free serialisation only
-keepclassmembers class com.deehem.browser.model.** { *; }

# zxing
-dontwarn com.google.zxing.**
