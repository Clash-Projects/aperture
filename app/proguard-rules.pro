# R8 Optimization & Keep Rules
# Keep kotlinx.serialization models and generated serializers intact under R8 full mode
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.SerializationKt

-keep @kotlinx.serialization.Serializable class com.aperture.app.data.remote.model.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.remote.model.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.remote.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.remote.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep @kotlinx.serialization.Serializable class com.aperture.app.data.provider.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.provider.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.provider.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.provider.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep class com.aperture.app.data.addon.** { *; }
-keep @kotlinx.serialization.Serializable class com.aperture.app.data.addon.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.addon.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.addon.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.addon.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.aperture.app.domain.model.StreamSource { *; }
-keep class com.aperture.app.domain.model.StreamDrmConfig { *; }
-keep class com.aperture.app.ui.screens.player.ClearKeyDrmHelper { *; }

-keep @kotlinx.serialization.Serializable class com.aperture.app.data.repository.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.repository.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.repository.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.repository.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep @kotlinx.serialization.Serializable class com.aperture.app.data.tracker.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.tracker.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.tracker.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.tracker.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep @kotlinx.serialization.Serializable class com.aperture.app.data.debrid.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.debrid.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.debrid.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.debrid.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep @kotlinx.serialization.Serializable class com.aperture.app.data.preferences.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.preferences.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.preferences.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.preferences.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep @kotlinx.serialization.Serializable class com.aperture.app.data.update.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.update.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.update.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep @kotlinx.serialization.Serializable class com.aperture.app.domain.model.** { *; }
-keep,includedescriptorclasses class com.aperture.app.domain.model.**$$serializer { *; }
-keepclassmembers class com.aperture.app.domain.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.domain.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp / Conscrypt optional warnings
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Firebase Firestore cloud models & Credential Manager under R8 full mode
-keep class com.aperture.app.data.cloud.** { *; }
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @com.google.firebase.firestore.DocumentId <fields>;
    @com.google.firebase.firestore.ServerTimestamp <fields>;
}
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**

# Keep WebView @JavascriptInterface bridges intact under R8 full mode (critical for on-device JS addons)
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.aperture.app.data.addon.NuvioJsRunner$JsSandboxBridge { *; }
-keep class com.aperture.app.data.addon.NuvioJsRunner$FetchBuffer { *; }

# Keep CloudStream native extension compatibility layer, runtime & standard libraries
# un-obfuscated under R8 full mode so dynamically loaded .cs3 DEX bytecode can resolve them.
-keep class com.lagradost.** { *; }
-keep class com.google.gson.** { *; }
-dontwarn com.google.gson.**
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-keep class kotlin.** { *; }
-keep class kotlin.reflect.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class kotlinx.serialization.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }
-keep class org.jsoup.** { *; }
-dontwarn com.google.re2j.**
-keep class com.fleeksoft.ksoup.** { *; }
-dontwarn com.fleeksoft.ksoup.**
-keep class org.mozilla.javascript.** { *; }
-dontwarn org.mozilla.**
-dontwarn javax.script.**
-dontwarn java.beans.**
-keep class me.xdrop.fuzzywuzzy.** { *; }
-dontwarn me.xdrop.fuzzywuzzy.**
-keep class kotlinx.datetime.** { *; }
-dontwarn kotlinx.datetime.**
-keep class kotlinx.io.** { *; }
-dontwarn kotlinx.io.**
-keep class kotlinx.atomicfu.** { *; }
-dontwarn kotlinx.atomicfu.**
-keep class kotlinx.collections.immutable.** { *; }
-dontwarn kotlinx.collections.immutable.**
-keep class dev.whyoleg.cryptography.** { *; }
-dontwarn dev.whyoleg.cryptography.**
-keep class com.aperture.app.data.extension.** { *; }
-keep @kotlinx.serialization.Serializable class com.aperture.app.data.extension.** { *; }
-keep,includedescriptorclasses class com.aperture.app.data.extension.**$$serializer { *; }
-keepclassmembers class com.aperture.app.data.extension.** {
    *** Companion;
}
-keepclasseswithmembers class com.aperture.app.data.extension.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep common AndroidX classes referenced by dynamically loaded native extensions
# un-stripped under R8 full mode (the host UI uses Compose ComponentActivity).
-keep class androidx.appcompat.app.AppCompatActivity { *; }
-keep class androidx.appcompat.app.AlertDialog { *; }
-keep class androidx.appcompat.app.AlertDialog$Builder { *; }
-keep class androidx.fragment.app.FragmentActivity { *; }
-keep class androidx.fragment.app.Fragment { *; }

# Keep Media3 FFmpeg audio decoder extension & JNI bindings intact under R8 full mode
-keep class androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer { *; }
-keep class androidx.media3.decoder.ffmpeg.FfmpegLibrary { *; }
-keep class androidx.media3.decoder.ffmpeg.FfmpegDecoder { *; }
-keepclasseswithmembernames class androidx.media3.decoder.ffmpeg.FfmpegLibrary {
    native <methods>;
}
-keep class androidx.media3.decoder.** { *; }

# Strip verbose and debug android.util.Log calls in R8 release builds
# (Does not affect Aperture's local AppLogger diagnostics file.)
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}

