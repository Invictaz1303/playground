# R8 is currently disabled for release (see app/build.gradle.kts). These rules are in place
# for when it is enabled.

# kotlinx.serialization: keep generated serializers of @Serializable classes (core models).
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class th.lotto.core.** {
    *** Companion;
}
-keepclasseswithmembers class th.lotto.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class th.lotto.core.**$$serializer { *; }

# ML Kit and CameraX ship their own consumer rules.
