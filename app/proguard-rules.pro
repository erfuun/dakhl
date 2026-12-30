# Keep Kotlinx Serialization generated serializers & DTOs
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.hesab.app.**$$serializer { *; }
-keepclassmembers class com.hesab.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.hesab.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Navigation 3 route keys
-keep class com.hesab.app.HomeRoute { *; }
-keep class com.hesab.app.CategoriesRoute { *; }
-keep class com.hesab.app.AnalyticsRoute { *; }

# native/tinyasr_jni.c looks these up by name
-keep class com.hesab.app.stt.SpeechLibrary { *; }
