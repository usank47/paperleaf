# Paperleaf R8 / ProGuard Configuration

# Keep Paperleaf Application and Activity entry points
-keep class com.example.paperleaf.PaperleafApplication { *; }
-keep class com.example.MainActivity { *; }

# Keep AndroidX PDF fragments instantiated via reflection by FragmentManager
-keep class * extends androidx.fragment.app.Fragment {
    public <init>();
}
-keep class androidx.pdf.** { *; }

# Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.example.paperleaf.data.**$$serializer { *; }
-keepclassmembers class com.example.paperleaf.data.** {
    *** Companion;
}
-keepclasseswithmembers class com.example.paperleaf.data.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Preserve clean stack traces for non-sensitive diagnostics in release
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
