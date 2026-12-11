# kotlinx.serialization (backup files)
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.hisab.app.**$$serializer { *; }
-keepclassmembers class com.hisab.app.** { *** Companion; }
-keepclasseswithmembers class com.hisab.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
