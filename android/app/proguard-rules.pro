# Regras de ProGuard / R8 do SIGAA de Bolso (Android)
# Preparadas para ativar `isMinifyEnabled = true` após validação em dispositivo real.

-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod
-keepattributes SourceFile, LineNumberTable

# Google Tink (Android Keystore + Protobuf shaded)
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite { *; }
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# kotlinx.serialization
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.facilita.sigaadebolso.domain.model.**$$serializer { *; }
-keepclassmembers class dev.facilita.sigaadebolso.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class dev.facilita.sigaadebolso.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.facilita.sigaadebolso.domain.calendar.**$$serializer { *; }
-keepclassmembers class dev.facilita.sigaadebolso.domain.calendar.** {
    *** Companion;
}
-keepclasseswithmembers class dev.facilita.sigaadebolso.domain.calendar.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Room (entidades e implementações geradas pelo KSP)
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# OkHttp / Okio / Jsoup
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**
-dontwarn org.jsoup.**

# Jetpack Glance AppWidget receivers
-keep class * extends androidx.glance.appwidget.GlanceAppWidgetReceiver
-keep class dev.facilita.sigaadebolso.widget.CourseWidgetConfigActivity
