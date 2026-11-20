# ProGuard rules for SynapseMusic

# Media3 ExoPlayer
-keep class androidx.media3.** { *; }

# Ktor Netty embedded server & SLF4J
-dontwarn io.netty.**
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-keep class io.netty.** { *; }
-keep class io.ktor.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
