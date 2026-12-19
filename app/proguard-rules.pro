-dontobfuscate

-keep class rikka.shizuku.** { *; }

# BouncyCastle registers JCA algorithms via reflection inside BouncyCastleProvider.
-keep class org.bouncycastle.jce.provider.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.rsa.** { *; }
-keep class org.bouncycastle.jcajce.provider.asymmetric.x509.** { *; }
-keep class org.bouncycastle.jcajce.provider.digest.** { *; }
-dontwarn org.bouncycastle.**
