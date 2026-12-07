# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.mctech.screentime.**$$serializer { *; }
-keepclassmembers class com.mctech.screentime.** { *** Companion; }
-keepclasseswithmembers class com.mctech.screentime.** { kotlinx.serialization.KSerializer serializer(...); }
