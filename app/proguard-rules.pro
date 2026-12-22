# 掌物 release 混淆/压缩规则（R8）

# 保留行号信息，便于线上崩溃堆栈定位（不暴露源码文件名）
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# ---------- Gson 反射序列化 ----------
# 备份 JSON 用到的数据模型：字段名参与 JSON 读写，必须保留字段名与无参构造
-keep class com.example.zhangwu.BackupData { *; }
-keep class com.example.zhangwu.model.** { *; }
-keep class com.example.zhangwu.database.** { *; }
-keep class com.example.zhangwu.webdav.WebDavConfig { *; }
# 泛型 TypeToken 子类的泛型签名别被裁掉
-keep class * extends com.google.gson.reflect.TypeToken
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer
# Gson 内部用到反射/注解
-dontwarn sun.misc.**
-keep class sun.misc.** { *; }
# 保留带 @SerializedName 注解的字段（混淆后仍能按注解名读写 JSON）
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# ---------- Room 生成的实现类 ----------
-keep class * extends androidx.room.RoomDatabase
-keep class * extends androidx.room.RoomOpenHelper
-keep class androidx.room.RoomDatabase { *; }
-dontwarn androidx.room.paging.**

# ---------- ML Kit 中文 OCR ----------
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_chinese.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# ---------- OkHttp / Okio ----------
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# ---------- Kotlin 协程 ----------
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# ---------- Compose / 可拖拽列表 ----------
-keep class sh.calvin.reorderable.** { *; }
-dontwarn sh.calvin.reorderable.**

# ---------- 保留应用入口与 ViewModel 的无参构造 ----------
-keep class com.example.zhangwu.MainActivity { *; }
-keepclassmembers class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
