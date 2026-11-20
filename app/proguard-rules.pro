# ProGuard rules for SynapseMusic

# Media3 ExoPlayer
-keep class androidx.media3.** { *; }

# Ktor Netty embedded server
-dontwarn io.netty.**
-dontwarn io.ktor.**
-keep class io.netty.** { *; }
-keep class io.ktor.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
