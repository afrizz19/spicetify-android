# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class io.github.afrizz19.spicetify.** {
    *** Companion;
}
-keepclasseswithmembers class io.github.afrizz19.spicetify.** {
    kotlinx.serialization.KSerializer serializer(...);
}
