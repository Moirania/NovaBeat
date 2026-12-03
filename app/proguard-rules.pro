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


# ---- NeriPlayer 完整 YouTube Music 链路（NewPipeExtractor / Rhino JS 引擎）----
# Android 运行时不存在 java.beans.*，Rhino 的 JavaToJSONConverters 只是可选反射路径。
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn org.mozilla.javascript.**
# NewPipeExtractor 的服务列表与本地化在运行时按名称装配，保留类名与枚举。
-keep class org.schabi.newpipe.extractor.** { *; }
-keep class org.mozilla.javascript.** { *; }
# NeriPlayer 的 kotlinx.serialization 缓存模型：保留 @Serializable 类与序列化器。
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class moe.ouom.neriplayer.platform.youtube.api.bootstrap.** {
    kotlinx.serialization.KSerializer serializer(...);
}
