# Die Raumansicht ruft diese Methoden aus JavaScript auf.
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
# Beide Bibliotheken rufen ihre Java-Klassen aus nativem Code auf.
-keep class org.opencv.** { *; }
-keep class ai.onnxruntime.** { *; }
-dontwarn org.opencv.**
