# Router Control ProGuard / R8 Rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# Kotlinx Serialization
-keepattributes RuntimeVisibleAnnotations
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.routercontrol.app.**$$serializer { *; }
-keepclassmembers class com.routercontrol.app.** {
    *** Companion;
}
-keepclasseswithmembers class com.routercontrol.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room Entities
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
