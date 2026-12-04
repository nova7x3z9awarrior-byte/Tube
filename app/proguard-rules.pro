## NewPipeExtractor / Rhino JS
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-dontwarn org.mozilla.javascript.tools.**
-dontwarn org.jsoup.**

## Kotlinx Serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.SerializationKt
-keep,includedescriptorclasses class com.aistudio.newtube.**$$serializer { *; }
-keepclassmembers class com.aistudio.newtube.** {
    *** Companion;
}

## Media3
-dontwarn androidx.media3.**

# Rhino's optional JSR-223 / JavaBeans integration targets a full JDK.
# Android does not provide these APIs; the extractor uses Rhino's Android-compatible core.
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
