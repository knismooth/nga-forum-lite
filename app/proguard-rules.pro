# NGA Forum Lite ProGuard rules

# ---- kotlinx.serialization（R8 混淆下序列化运行期必需）----
# 序列化注解与内部类保留
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

# core 序列化库的 serializer 查找
-keepclassmembers class kotlinx.serialization.json.** {
 *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# 本工程所有 @Serializable 类（DTO/请求模型）
-keep,includedescriptorclasses class com.nga.forumlite.**$$serializer { *; }
-keepclassmembers class com.nga.forumlite.** {
 *** Companion;
}
-keepclasseswithmembers class com.nga.forumlite.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# ---- 网络层（协议结构反射/标签）----
-keep class com.nga.forumlite.core.network.** { *; }

# ---- Hilt 生成的注入组件（Hilt 自带 consumer rules，此处兜底）----
-keep class dagger.hilt.** { *; }

# ---- 调试信息保留（崩溃日志可读）----
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
