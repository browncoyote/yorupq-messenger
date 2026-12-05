-keep class org.bouncycastle.** { *; }
-dontwarn org.bouncycastle.**
-keepattributes *Annotation*, Signature
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
