# ProGuard rules for Selmeci Nóták
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class hu.selmec.notak.data.**$$serializer { *; }
-keep class hu.selmec.notak.data.** { *; }
-keepclassmembers class hu.selmec.notak.data.** {
    *** Companion;
}
-keepclasseswithmembers class hu.selmec.notak.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}
