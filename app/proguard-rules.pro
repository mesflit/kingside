-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.mesflit.kingside.** {
    *** Companion;
}
-keepclasseswithmembers class com.mesflit.kingside.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.mesflit.kingside.** { *; }
