# Regras de ProGuard / R8 do SIGAA de Bolso (Android)
# Serão expandidas antes do primeiro release minificado (Marco 6).

# Google Tink + kotlinx.serialization
-keepclassmembers class * extends com.google.crypto.tink.shaded.protobuf.GeneratedMessageLite { *; }
-keepattributes *Annotation*, InnerClasses
