# Keep Kotlinx Serialization & Ktor models intact
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.display.signage.**$$serializer { *; }
-keepclassmembers class com.display.signage.** {
    *** Companion;
}
-keepclasseswithmembers class com.display.signage.** {
    kotlinx.serialization.KSerializer serializer(...);
}
