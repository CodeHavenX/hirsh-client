# Release builds of the desktop app are shrunk with ProGuard. These classes are only looked up by
# name, through META-INF/services, so ProGuard sees no use of them and would remove them.
-keep class * implements io.ktor.serialization.kotlinx.KotlinxSerializationExtensionProvider { *; }
-keep class * implements io.ktor.client.HttpClientEngineContainer { *; }
