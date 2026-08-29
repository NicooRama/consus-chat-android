# Rules for everything :shared drags in. They travel with the module, so :app and
# :wear inherit them without duplicating anything.

# ---- kotlinx.serialization -------------------------------------------------
# The compiler plugin generates a $serializer for every @Serializable class and
# reaches it reflectively through the Companion. R8 cannot see those links.
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault

-if @kotlinx.serialization.Serializable class **
-keepclassmembers class <1> {
    static <1>$Companion Companion;
}

-if @kotlinx.serialization.Serializable class ** {
    static **$* *;
}
-keepclassmembers class <2>$<3> {
    kotlinx.serialization.KSerializer serializer(...);
}

-if @kotlinx.serialization.Serializable class ** {
    public static ** INSTANCE;
}
-keepclassmembers class <1> {
    public static <1> INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}

# ---- OkHttp ----------------------------------------------------------------
# Optional TLS providers that are absent at runtime; R8 only needs to stop warning.
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**
