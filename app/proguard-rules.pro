# kotlinx.serialization — keep generated serializers and Companion factories.
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Our @Serializable models live in core.
-keep,includedescriptorclasses class com.mohitkyadav.whyberlin.core.**$$serializer { *; }
-keepclassmembers class com.mohitkyadav.whyberlin.core.** {
    *** Companion;
}
-keepclasseswithmembers class com.mohitkyadav.whyberlin.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Glance widget receiver + config activity are referenced from the manifest;
# keep their entry points (the manifest keeps them, this is belt-and-braces).
-keep class com.mohitkyadav.whyberlin.widget.** { *; }
