# JNI and dynamically-loaded ML runtimes are entry points that R8 cannot infer.

# ONNX Runtime Java classes are accessed directly from native JNI.
-keep class ai.onnxruntime.** { *; }

# ML Kit's bundled OCR pipeline uses reflection, Dynamite loading, and native JNI.
# Keep the public API plus the bundled internal implementation packages together;
# keeping only native method names is not sufficient for the bundled recognizer.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_common.** { *; }
-keep class com.google.android.gms.internal.mlkit_vision_text_bundled_common.** { *; }
-keep class com.google.android.libraries.vision.** { *; }
