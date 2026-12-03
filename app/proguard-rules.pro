# 27.3.0 起 release 启用 R8。以下为反射/序列化边界，不能裁。
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class com.novabeat.music.core.model.** { *; }
-keep class com.novabeat.music.data.local.** { *; }
-keep class com.novabeat.music.data.settings.** { *; }
-keep class com.novabeat.music.service.** { *; }
-keep class com.novabeat.music.MainActivity { *; }
-keep class com.novabeat.music.NovaBeatApplication { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keepclassmembers class * { @com.google.gson.annotations.SerializedName <fields>; }
-keep class com.google.gson.** { *; }
# Compose / Room / Media3 / Coil 的 consumer rules 由各自 AAR 提供。
-dontwarn kotlinx.coroutines.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn org.xmlpull.**
-dontwarn java.lang.invoke.**

# LX 音源脚本：WebView 的 @JavascriptInterface 方法名不能被混淆；Gson 反射的模型要保留。
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.novabeat.music.data.remote.LxScriptSource { *; }
