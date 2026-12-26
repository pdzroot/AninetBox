# Retrofit, OkHttp, Room, Media3 and kotlinx.serialization ship their own consumer rules.
-keepattributes *Annotation*, InnerClasses, Signature
-keep class com.aninetbox.android.core.api.** { *; }
-keep class com.aninetbox.android.data.download.** { *; }
