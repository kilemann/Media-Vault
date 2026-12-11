# Ingen refleksjon i appen; standardregler fra biblioteker holder.
-dontwarn org.slf4j.**
# commons-compress har valgfrie avhengigheter vi ikke bruker
-dontwarn org.brotli.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.objectweb.asm.**
-dontwarn org.osgi.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**

# smbj (nettverksmapper): bruker hendelsesbuss (mbassador) med annoteringer og valgfri Kerberos
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keep class com.hierynomus.** { *; }
-keep class net.engio.mbassy.** { *; }
-keepclassmembers class * { @net.engio.mbassy.listener.Handler *; }
-dontwarn javax.el.**
-dontwarn org.ietf.jgss.**
-dontwarn javax.security.auth.kerberos.**
-dontwarn com.sun.security.**
