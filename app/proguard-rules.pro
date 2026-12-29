# Meloberry Android R8 / ProGuard rules
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod

# kotlinx.serialization (Navigation destinations, .mbypkg models, LAN sync DTOs, Telemetry reports)
-keepattributes RuntimeVisibleAnnotations, AnnotationDefault
-dontwarn kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.meloberry.android.data.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.meloberry.android.data.source.remote.**$$serializer { *; }
-keep,includedescriptorclasses class com.meloberry.android.domain.model.**$$serializer { *; }
-keep,includedescriptorclasses class com.meloberry.android.ui.navigation.**$$serializer { *; }
-keepclassmembers class com.meloberry.android.data.model.** {
    *** Companion;
}
-keepclassmembers class com.meloberry.android.data.source.remote.** {
    *** Companion;
}
-keepclassmembers class com.meloberry.android.domain.model.** {
    *** Companion;
}
-keepclassmembers class com.meloberry.android.ui.navigation.** {
    *** Companion;
}
-keepclasseswithmembers class com.meloberry.android.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Database & DAOs
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# OkHttp / Okio / Conscrypt optional platform bindings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coil 3 SVG & CameraX / ZXing
-keep class coil3.svg.** { *; }
-dontwarn com.google.zxing.**
