# Kotlin serialization
-keep class kotlinx.serialization.** { *; }
-keep @kotlinx.serialization.Serializable class * {
    <fields>;
}

# DataStore
-keep class androidx.datastore.** { *; }

# Accessibility Service
-keep class com.gradual.app.service.TranslationOverlayService { *; }
-keep class com.gradual.app.model.** { *; }

# TextToSpeech
-keep class android.speech.tts.TextToSpeech { *; }

# Coroutines
-keep class kotlinx.coroutines.** { *; }

# RxJava
-keep class io.reactivex.rxjava3.** { *; }