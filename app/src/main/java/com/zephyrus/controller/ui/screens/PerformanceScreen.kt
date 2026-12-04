package com.zephyrus.controller.ui.screens

import android.app.ActivityManager
import android.content.Context
import android.os.Debug
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.google.gson.JsonParser
import com.zephyrus.controller.nativecore.ZephyrusNative
import com.zephyrus.controller.ui.components.MetricRow
import com.zephyrus.controller.ui.components.ZephyrusPanel
import com.zephyrus.controller.ui.components.ZephyrusSectionHeading
import com.zephyrus.controller.ui.theme.ZephyrusColors
import com.zephyrus.controller.ui.theme.ZephyrusSpacing
import com.zephyrus.controller.ui.theme.ZephyrusTypography
import kotlinx.coroutines.delay
import java.io.File

/** Live footprint, PSS RAM, speech-to-action, and Rust NLU percentile telemetry screen. */
@Composable
fun PerformanceScreen() {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var healthJson by remember { mutableStateOf(ZephyrusNative.getHealthJson()) }

    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                healthJson = ZephyrusNative.getHealthJson()
                delay(1000)
            }
        }
    }

    val apkMb = remember {
        runCatching {
            val path = context.packageManager.getApplicationInfo(context.packageName, 0).sourceDir
            File(path).length() / (1024.0 * 1024.0)
        }.getOrDefault(0.0)
    }

    val extractedModelMb = remember {
        runCatching {
            context.filesDir.walkTopDown()
                .filter { it.isFile && (it.name.endsWith(".onnx") || it.name.endsWith(".txt")) }
                .sumOf { it.length() } / (1024.0 * 1024.0)
        }.getOrDefault(0.0)
    }

    val memInfo = remember(healthJson) {
        val mi = Debug.MemoryInfo()
        Debug.getMemoryInfo(mi)
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val sysMi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(sysMi)
        Pair(mi.totalPss / 1024.0, sysMi.availMem / (1024.0 * 1024.0))
    }

    val obj = remember(healthJson) { runCatching { JsonParser.parseString(healthJson).asJsonObject }.getOrNull() }
    val tel = obj?.getAsJsonObject("telemetry")
    val actionSum = tel?.getAsJsonObject("speech_to_action")
    val verifySum = tel?.getAsJsonObject("speech_to_verified")
    val intentSum = tel?.getAsJsonObject("intent_parse_us")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(ZephyrusSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(ZephyrusSpacing.md)
    ) {
        Text(
            text = "Performance & Telemetry",
            style = ZephyrusTypography.Headline,
            color = ZephyrusColors.TextPrimary,
            modifier = Modifier.semantics { heading() }
        )

        ZephyrusPanel {
            ZephyrusSectionHeading("Footprint & Memory (Live)")
            Spacer(modifier = Modifier.height(6.dp))
            MetricRow("Installed APK Size", if (apkMb > 0) "${"%.2f".format(apkMb)} MiB" else "Unavailable")
            MetricRow("Extracted Model Files", if (extractedModelMb > 0) "${"%.2f".format(extractedModelMb)} MiB" else "Not extracted yet")
            MetricRow("Process PSS Memory", "${"%.1f".format(memInfo.first)} MiB")
            MetricRow("System Available RAM", "${"%.0f".format(memInfo.second)} MiB")
            MetricRow("Rust Core Version", obj?.get("core_version")?.asString ?: "-")
            MetricRow("Knowledge DB Cards", "${obj?.get("knowledge_cards")?.asInt ?: 0}")
        }

        ZephyrusPanel {
            ZephyrusSectionHeading("Speech Endpoint to Action")
            Text(
                "Estimated from VAD sample timing; includes queued waits. Typed commands produce no speech samples.",
                style = ZephyrusTypography.Caption,
                color = ZephyrusColors.TextSecondary
            )
            val n = actionSum?.get("sample_count")?.asInt ?: 0
            MetricRow("Samples", "$n")
            MetricRow(
                "Median / P95 / Max",
                if (n > 0) "${actionSum?.get("median_ms")?.asLong} / ${actionSum?.get("p95_ms")?.asLong} / ${actionSum?.get("max_ms")?.asLong} ms"
                else "No samples recorded"
            )
        }

        ZephyrusPanel {
            ZephyrusSectionHeading("Speech-End to Verified Result")
            val n = verifySum?.get("sample_count")?.asInt ?: 0
            MetricRow("Samples", "$n")
            MetricRow(
                "Median / P95 / Max",
                if (n > 0) "${verifySum?.get("median_ms")?.asLong} / ${verifySum?.get("p95_ms")?.asLong} / ${verifySum?.get("max_ms")?.asLong} ms"
                else "No samples recorded"
            )
        }

        ZephyrusPanel {
            ZephyrusSectionHeading("Rust Intent Parser Latency")
            val n = intentSum?.get("sample_count")?.asInt ?: 0
            MetricRow("Samples", "$n")
            MetricRow(
                "Median / P95 / Max",
                if (n > 0) "${intentSum?.get("median_ms")?.asLong} / ${intentSum?.get("p95_ms")?.asLong} / ${intentSum?.get("max_ms")?.asLong} us"
                else "No samples recorded"
            )
        }
    }
}
