# Règles R8 propres au projet (Room et Hilt fournissent les leurs).

# Pont JNI vers llama.cpp : les méthodes natives sont retrouvées par leur nom.
-keep class app.brasdroit.langage.PontLlama { *; }

# Vosk charge sa bibliothèque native via JNA (réflexion).
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**
