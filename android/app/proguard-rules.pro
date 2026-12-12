# Правила R8 приложения. Пока пусто: библиотеки приносят свои правила сами.

# libwebrtc (видеозвонки, блок G): сборка webrtc-sdk не приносит своих правил, а нативная библиотека находит классы
# и методы Java по именам (JNI) — без этого R8 вырезает PeerConnectionFactory.Builder и падает в релизе.
-keep class org.webrtc.** { *; }
# ERR-0046: JNI_OnLoad libwebrtc M120+ ищет классы org.jni_zero (GEN_JNI, JniInit) — без них релиз падает на первом звонке.
-keep class org.jni_zero.** { *; }
-dontwarn org.jni_zero.**
-dontwarn org.webrtc.**

# libsignal (C-0049): JNI вызывает классы и хранилища по именам — не переименовывать и не вырезать.
-keep class org.signal.libsignal.** { *; }
-keep class * implements org.signal.libsignal.protocol.state.IdentityKeyStore { *; }
-keep class * implements org.signal.libsignal.protocol.state.SessionStore { *; }
-keep class * implements org.signal.libsignal.protocol.state.PreKeyStore { *; }
-keep class * implements org.signal.libsignal.protocol.state.SignedPreKeyStore { *; }
-keep class * implements org.signal.libsignal.protocol.state.KyberPreKeyStore { *; }
-dontwarn org.signal.libsignal.**

# LiveKit (C-0071): смена индекса ключа кадров у идущих дорожек — через поле frameCryptors (GroupCallManager.switchIndex).
-keepclassmembers class io.livekit.android.e2ee.E2EEManager { java.util.Map frameCryptors; }
