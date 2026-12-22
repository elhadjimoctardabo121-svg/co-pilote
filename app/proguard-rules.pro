# Règles R8 propres au projet (Room et Hilt fournissent les leurs).

# Pont JNI vers llama.cpp : les méthodes natives sont retrouvées par leur nom.
-keep class app.brasdroit.langage.PontLlama { *; }

# Vosk charge sa bibliothèque native via JNA (réflexion).
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**

# Widget (Glance) : il se dessine par WorkManager, qui crée ses « InputMerger » et ses « Worker » par réflexion.
# Sans ces règles, R8 retire leurs constructeurs et le widget reste bloqué sur « chargement » (constaté sur le
# TECNO : InstantiationException sur androidx.work.OverwritingInputMerger).
-keep class * extends androidx.work.InputMerger { public <init>(); }
-keep class * extends androidx.work.ListenableWorker { public <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class androidx.work.impl.** { *; }
-keep class androidx.glance.session.** { *; }
