# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.migrainetracker.**$$serializer { *; }
-keepclassmembers class com.migrainetracker.** { *** Companion; }
-keepclasseswithmembers class com.migrainetracker.** { kotlinx.serialization.KSerializer serializer(...); }
