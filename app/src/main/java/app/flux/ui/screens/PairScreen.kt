package app.flux.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.flux.AppContainer
import app.flux.sync.PairCode
import app.flux.sync.PairResult
import app.flux.ui.components.FluxCard
import app.flux.ui.components.PrimaryButton
import app.flux.ui.components.SecondaryButton
import app.flux.ui.components.SheetPage
import app.flux.ui.theme.Flux
import app.flux.ui.theme.FluxType
import app.flux.util.rememberHaptics
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.launch

/**
 * Pair with NetPeek: scan the QR code inside Flux (never with the camera app, so the
 * one-time secret doesn't reach another app), then connect directly or via the mailbox.
 */
@Composable
fun PairScreen(container: AppContainer, onDone: () -> Unit, onBack: () -> Unit) {
    val c = Flux.colors
    val context = LocalContext.current
    val haptics = rememberHaptics()
    val scope = rememberCoroutineScope()
    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf<PairResult?>(null) }
    var badCode by remember { mutableStateOf(false) }
    var scanning by remember { mutableStateOf(true) }

    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCamera = granted
        asked = true
    }
    LaunchedEffect(Unit) {
        if (!hasCamera) permission.launch(Manifest.permission.CAMERA)
    }

    fun onCode(text: String) {
        val code: PairCode? = container.sync.parseCode(text)
        if (code == null) {
            badCode = true
            return
        }
        scanning = false
        haptics.confirm()
        scope.launch {
            val r = container.sync.pair(code) { progress = it }
            progress = null
            result = r
            if (r is PairResult.Paired) haptics.confirm() else haptics.reject()
        }
    }

    SheetPage(title = "Pair with your Mac", subtitle = "NetPeek → Settings → Phone → Pair", onBack = onBack) {
        item(key = "steps") {
            Text(
                "Open NetPeek on your Mac, go to Settings → Phone → Pair, and point your phone at the code. " +
                    "You only need to do this once.",
                style = FluxType.body, color = c.textSecondary, modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
        item(key = "camera") {
            val r = result
            when {
                r is PairResult.Paired -> FluxCard(Modifier.fillMaxWidth(), padding = 22.dp) {
                    Text("Paired with ${r.macName}", style = FluxType.title, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Flux will now show your Mac's usage, and NetPeek will show your phone's. On the same Wi-Fi they talk directly; " +
                            "elsewhere they use an encrypted mailbox if \"Sync when away from home\" is on.",
                        style = FluxType.caption, color = c.textSecondary,
                    )
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Done", onClick = onDone)
                }
                r is PairResult.Failed -> FluxCard(Modifier.fillMaxWidth(), padding = 22.dp) {
                    Text("Couldn't pair", style = FluxType.title, color = c.textPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(r.message, style = FluxType.caption, color = c.textSecondary)
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Scan again") { result = null; scanning = true; badCode = false }
                }
                progress != null -> FluxCard(Modifier.fillMaxWidth(), padding = 22.dp) {
                    Text(progress ?: "", style = FluxType.bodyStrong, color = c.textPrimary)
                    Text("Keep the code open on your Mac.", style = FluxType.caption, color = c.textSecondary)
                }
                !hasCamera -> FluxCard(Modifier.fillMaxWidth(), padding = 22.dp) {
                    Text("Camera needed to scan", style = FluxType.bodyStrong, color = c.textPrimary)
                    Text("Flux uses the camera only on this screen, to read the pairing code.", style = FluxType.caption, color = c.textSecondary)
                    Spacer(Modifier.height(14.dp))
                    if (asked) SecondaryButton("Allow camera") { permission.launch(Manifest.permission.CAMERA) }
                }
                scanning -> Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(28.dp))
                        .background(c.card),
                ) {
                    QrScanner(onCode = ::onCode, modifier = Modifier.fillMaxSize())
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .fillMaxWidth(0.62f)
                            .aspectRatio(1f)
                            .border(3.dp, c.accent, RoundedCornerShape(24.dp)),
                    )
                }
            }
        }
        if (badCode && scanning) {
            item(key = "bad") {
                Text(
                    "That isn't a NetPeek pairing code. Use the code from NetPeek → Settings → Phone → Pair.",
                    style = FluxType.caption, color = c.warning, textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** CameraX preview + ZXing QR reader. Calls [onCode] once per distinct text. */
@Composable
private fun QrScanner(onCode: (String) -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val lastText = remember { AtomicReference<String?>(null) }

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        val busy = AtomicBoolean(false)
        val reader = QRCodeReader()
        val hints = mapOf(
            DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE),
            DecodeHintType.TRY_HARDER to true,
        )
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor) { image ->
                if (busy.getAndSet(true)) { image.close(); return@setAnalyzer }
                val text = runCatching { decode(image, reader, hints) }.getOrNull()
                image.close()
                busy.set(false)
                if (text != null && lastText.getAndSet(text) != text) {
                    ContextCompat.getMainExecutor(context).execute { onCode(text) }
                }
            }
            runCatching {
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { providerFuture.get().unbindAll() }
            executor.shutdown()
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}

private fun decode(image: ImageProxy, reader: QRCodeReader, hints: Map<DecodeHintType, Any>): String? {
    val plane = image.planes[0]
    val width = image.width
    val height = image.height
    val buffer = plane.buffer
    val rowStride = plane.rowStride
    val data = ByteArray(width * height)
    for (row in 0 until height) {
        buffer.position(row * rowStride)
        buffer.get(data, row * width, width)
    }
    val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
    return try {
        reader.decode(BinaryBitmap(HybridBinarizer(source)), hints).text
    } catch (e: Exception) {
        null
    } finally {
        reader.reset()
    }
}
