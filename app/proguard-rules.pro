-keep class com.k2fsa.sherpa.onnx.** { *; }
-keep class com.zephyrus.controller.nativecore.** { *; }
-keep class com.zephyrus.controller.deck.DeckManager$RawCard { *; }
-keep class com.zephyrus.controller.deck.DeckManager$CardInfo { *; }
-keepclassmembers class com.zephyrus.controller.detection.** { *; }

# Preserve generic type signatures for Gson TypeToken deserialization
-keepattributes Signature,InnerClasses,EnclosingMethod
-keep class com.google.gson.reflect.TypeToken { *; }
-keep class * extends com.google.gson.reflect.TypeToken
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Named private hooks exercised by the same-artifact release lifecycle regressions.
# Keep only these members, rather than disabling optimization for whole controllers.
-keepclassmembers class com.zephyrus.controller.accessibility.ZephyrusAccessibilityService {
    private android.os.Handler handler;
}
-keepclassmembers class com.zephyrus.controller.lifecycle.SentinelController {
    private static *** screenReceiver;
}
-keepclassmembers class com.zephyrus.controller.command.CommandRouter {
    private static android.os.Handler handler;
    private void executeLiveAccessibilityPlan(long, com.google.gson.JsonObject);
}

# Retained for same-artifact instrumentation tests against the R8-minified release APK
# Compose tests call these APIs from a separate test APK, outside R8's app graph.
-keep interface androidx.compose.ui.node.RootForTest { *; }
-keep class androidx.activity.compose.ComponentActivityKt { *; }
-keep class androidx.tracing.Trace { *; }
-keep class androidx.concurrent.futures.** { *; }
-keep class androidx.core.os.ConfigurationCompat { *; }
-keep class androidx.core.os.LocaleListCompat { *; }
-keep class androidx.core.view.ViewConfigurationCompat { *; }
-keep class androidx.lifecycle.ViewTreeLifecycleOwner { *; }
-keep class androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.platform.** { *; }
-keep class androidx.compose.ui.semantics.** { *; }
-keep class androidx.compose.ui.layout.AlignmentLine { *; }
-keep class androidx.compose.ui.layout.LayoutCoordinatesKt { *; }
-keep class androidx.compose.ui.layout.LayoutInfo { *; }
-keep class androidx.compose.ui.layout.LayoutModifierKt { *; }
-keep class androidx.compose.ui.geometry.** { *; }
-keep class androidx.compose.ui.graphics.ImageBitmap { *; }
-keep class androidx.compose.ui.graphics.AndroidImageBitmap_androidKt { *; }
-keep class androidx.compose.ui.input.key.Key* { *; }
-keep class androidx.compose.ui.input.pointer.util.VelocityTrackerKt { *; }
-keep class androidx.compose.ui.text.font.FontFamilyResolver_androidKt { *; }
-keep class androidx.compose.ui.text.input.ImeAction** { *; }
-keep class androidx.compose.ui.unit.** { *; }
-keep class androidx.compose.ui.util.** { *; }
-keep class androidx.compose.ui.window.DialogWindowProvider { *; }
-keep class androidx.compose.ui.ComposedModifierKt { *; }
-keep class com.google.gson.JsonParser { *; }
-keep class kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep class com.zephyrus.controller.** { *; }
