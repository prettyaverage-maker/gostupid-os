package com.gostupid.launcher.camera

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gostupid.launcher.LightOSComponents.Chip
import com.gostupid.launcher.LightOSComponents.Toggle
import com.gostupid.launcher.LightOSComponents.ToggleStyle
import com.gostupid.launcher.ScreenShells.MobileBlankShell
import com.gostupid.launcher.ui.Notice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Lens(val label: String, val zoom: Float) { Wide("24MM", 1f), Normal("50MM", 50f / 24f), Tele("85MM", 85f / 24f) }
enum class FlashMode(val label: String, val capture: Int) { Off("OFF", ImageCapture.FLASH_MODE_OFF), Auto("AUTO", ImageCapture.FLASH_MODE_AUTO), On("ON", ImageCapture.FLASH_MODE_ON) }
enum class ShotMode { Still, Burst, Timer }

data class CameraUi(
    val lens: Lens,
    val flash: FlashMode,
    val mode: ShotMode,
    val mono: Boolean,
    val exposure: Int,
    val exposureRange: IntRange,
    val rollCount: Int,
    val rollThumb: Bitmap?,
    val busy: Boolean,
    val countdown: Int?,
    val secure: Boolean,
)

/** Full-screen camera. In [secure] mode (opened from the lock screen) the roll stays hidden. */
@Composable
fun CameraScreen(secure: Boolean, onExit: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var lens by remember { mutableStateOf(Lens.Wide) }
    var flash by remember { mutableStateOf(FlashMode.Off) }
    var mode by remember { mutableStateOf(ShotMode.Still) }
    var mono by remember { mutableStateOf(true) }
    var exposure by remember { mutableIntStateOf(0) }
    var range by remember { mutableStateOf(0..0) }
    var roll by remember { mutableStateOf(emptyList<Uri>()) }
    var thumb by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf<Int?>(null) }
    var viewingRoll by remember { mutableStateOf(false) }
    val shutterFlash = remember { Animatable(0f) }

    val previewView = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build())
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }

    suspend fun reloadRoll() {
        if (secure) return
        roll = withContext(Dispatchers.IO) { Photos.list(context) }
        thumb = roll.firstOrNull()?.let { withContext(Dispatchers.IO) { Photos.thumbnail(context, it) } }
    }

    LaunchedEffect(Unit) { reloadRoll() }
    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build())
                .build().also { it.surfaceProvider = previewView.surfaceProvider }
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture).also {
                    range = it.cameraInfo.exposureState.exposureCompensationRange.let { r -> r.lower..r.upper }
                }
            }.onFailure { Notice.show("Couldn't open the camera") }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { future.get().unbindAll() } }
    }
    LaunchedEffect(mono) {
        previewView.setRenderEffect(if (mono) RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })) else null)
    }
    LaunchedEffect(camera, lens) {
        camera?.let { c ->
            val max = c.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
            c.cameraControl.setZoomRatio(lens.zoom.coerceAtMost(max))
        }
    }
    LaunchedEffect(camera, exposure) { camera?.cameraControl?.setExposureCompensationIndex(exposure) }
    LaunchedEffect(flash) { capture.flashMode = flash.capture }

    fun shoot(onDone: () -> Unit = {}) {
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val rotation = image.imageInfo.rotationDegrees
                val raw = image.toBitmap()
                image.close()
                scope.launch {
                    withContext(Dispatchers.Default) {
                        val upright = Photos.rotate(raw, rotation)
                        Photos.save(context, if (mono) Photos.mono(upright) else upright)
                    } ?: Notice.show("Couldn't save the photo")
                    reloadRoll()
                    onDone()
                }
            }
            override fun onError(exception: ImageCaptureException) {
                Notice.show("Capture failed")
                onDone()
            }
        })
        scope.launch { shutterFlash.snapTo(0.9f); shutterFlash.animateTo(0f, tween(220)) }
    }

    fun onShutter() {
        if (busy) return
        busy = true
        scope.launch {
            when (mode) {
                ShotMode.Still -> shoot { busy = false }
                ShotMode.Burst -> {
                    repeat(5) { i -> shoot { if (i == 4) busy = false }; delay(350) }
                }
                ShotMode.Timer -> {
                    for (s in 3 downTo 1) { countdown = s; delay(1_000) }
                    countdown = null
                    shoot { busy = false }
                }
            }
        }
    }

    BackHandler { if (viewingRoll) viewingRoll = false else onExit() }

    if (viewingRoll && !secure) {
        PhotoRoll(roll, onDelete = { uri ->
            Photos.delete(context, uri)
            scope.launch { reloadRoll(); if (roll.isEmpty()) viewingRoll = false }
        }, onClose = { viewingRoll = false })
        return
    }

    MobileBlankShell(
        immersive = true,
        content = {
            CameraChrome(
                ui = CameraUi(lens, flash, mode, mono, exposure, range, roll.size, thumb, busy, countdown, secure),
                shutterFlash = shutterFlash.value,
                viewfinder = {
                    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                },
                onFocus = { x, y ->
                    val point = previewView.meteringPointFactory.createPoint(x, y)
                    camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                },
                onLens = { lens = it },
                onFlash = { flash = FlashMode.entries[(flash.ordinal + 1) % FlashMode.entries.size] },
                onMode = { mode = it },
                onMono = { mono = !mono },
                onExposure = { exposure = it.coerceIn(range) },
                onShutter = ::onShutter,
                onRoll = { if (!secure && roll.isNotEmpty()) viewingRoll = true },
                onExit = onExit,
            )
        },
    )
}

@Composable
fun CameraChrome(
    ui: CameraUi,
    shutterFlash: Float,
    viewfinder: @Composable () -> Unit,
    onFocus: (Float, Float) -> Unit,
    onLens: (Lens) -> Unit,
    onFlash: () -> Unit,
    onMode: (ShotMode) -> Unit,
    onMono: () -> Unit,
    onExposure: (Int) -> Unit,
    onShutter: () -> Unit,
    onRoll: () -> Unit,
    onExit: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val lowest = Color(0xFF0D0E0F)
    val low = Color(0xFF1B1C1C)
    val high = Color(0xFF292A2A)
    val bright = Color(0xFF383939)
    val tertiary = Color(0xFFC8C6C5)
    val tertiaryDim = Color(0xFF929090)

    Column(Modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
        // Telemetry strip
        Row(Modifier.fillMaxWidth().background(lowest).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("←", style = mono(14.sp, colors.onSurface), modifier = Modifier.clickable(onClick = onExit).padding(end = 10.dp))
            Box(Modifier.size(6.dp).clip(CircleShape).background(if (ui.busy) colors.onSurface else bright))
            Spacer(Modifier.width(8.dp))
            Text(if (ui.busy) "[CAM] BUSY" else "[CAM] RDY", style = mono(9.sp, tertiary))
            Text("  |  ", style = mono(9.sp, tertiaryDim))
            Text("EXP ${"%+.1f".format(ui.exposure / 2f)}EV", style = mono(9.sp, colors.onSurface, FontWeight.SemiBold))
            Spacer(Modifier.weight(1f))
            Text("4:3", style = mono(9.sp, tertiary))
            Spacer(Modifier.width(8.dp))
            Row(Modifier.clip(RoundedCornerShape(3.dp)).background(high).clickable(onClick = onFlash).padding(horizontal = 6.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(when (ui.flash) { FlashMode.Off -> Icons.Filled.FlashOff; FlashMode.Auto -> Icons.Filled.FlashAuto; FlashMode.On -> Icons.Filled.FlashOn },
                    "Flash", tint = tertiary, modifier = Modifier.size(12.dp))
                Spacer(Modifier.width(3.dp))
                Text(ui.flash.label, style = mono(9.sp, tertiary))
            }
        }

        // Viewfinder
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 5f).background(lowest)) {
            viewfinder()
            FocusTapLayer(onFocus)
            Reticle(ui)
            ExposureLadder(ui.exposure, ui.exposureRange, onExposure, Modifier.align(Alignment.CenterEnd).padding(end = 10.dp))
            Box(Modifier.fillMaxSize().alpha(shutterFlash).background(colors.onSurface))
            ui.countdown?.let {
                Text("$it", style = mono(96.sp, colors.onSurface, FontWeight.Bold), modifier = Modifier.align(Alignment.Center))
            }
        }

        // Focal length detents
        Box(Modifier.fillMaxWidth().background(low).padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
            Row(Modifier.clip(RoundedCornerShape(50)).background(lowest).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Lens.entries.forEach { l ->
                    val on = l == ui.lens
                    Chip(
                        label = l.label,
                        selected = on,
                        onClick = { onLens(l) },
                    )
                }
            }
        }

        // Cockpit: roll, shutter, modes
        Row(Modifier.fillMaxWidth().weight(1f).background(low).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(80.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(high).clickable(onClick = onRoll), contentAlignment = Alignment.BottomEnd) {
                    if (!ui.secure) ui.rollThumb?.let {
                        Image(it.asImageBitmap(), "Last photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    if (!ui.secure && ui.rollCount > 0) {
                        Text("${ui.rollCount}", style = mono(8.sp, colors.onSurface), modifier = Modifier.padding(2.dp).clip(RoundedCornerShape(3.dp))
                            .background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 3.dp))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(if (ui.secure) "LOCKED" else "ROLL", style = mono(9.sp, tertiary))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(92.dp).clip(CircleShape).background(lowest).padding(6.dp)) {
                    Box(Modifier.fillMaxSize().clip(CircleShape).background(bright).padding(4.dp)) {
                        Box(Modifier.fillMaxSize().clip(CircleShape).background(high).padding(6.dp)) {
                            Box(Modifier.fillMaxSize().clip(CircleShape).background(if (ui.busy) tertiary else colors.onSurface).clickable(onClick = onShutter),
                                contentAlignment = Alignment.Center) {
                                Box(Modifier.size(24.dp).clip(CircleShape).border(1.dp, Color.Black.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFF121414)))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(if (ui.busy) "REC • ${if (ui.mono) "MONO" else "COLOR"}" else "PRESS • CAPTURE", style = mono(9.sp, tertiary))
            }
            Column(Modifier.width(80.dp), horizontalAlignment = Alignment.End) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(lowest).padding(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ShotMode.entries.forEach { m ->
                        val on = m == ui.mode
                        Chip(
                            label = m.name.uppercase(),
                            selected = on,
                            onClick = { onMode(m) },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("MODE", style = mono(9.sp, tertiary), modifier = Modifier.padding(end = 4.dp))
            }
        }

        // Footer
        Row(Modifier.fillMaxWidth().background(lowest).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("AF-CONTINUOUS", style = mono(9.sp, tertiary))
            Spacer(Modifier.weight(1f))
            Toggle(
                checked = !ui.mono,
                onCheckedChange = { onMono() },
                style = ToggleStyle.Switch,
                label = if (ui.mono) "MONO" else "COLOR",
            )
        }
    }
}

@Composable
private fun FocusTapLayer(onFocus: (Float, Float) -> Unit) {
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onFocus(it.x, it.y) } })
}

@Composable
private fun Reticle(ui: CameraUi) {
    Canvas(Modifier.fillMaxSize().padding(16.dp)) {
        val len = 18.dp.toPx()
        val w = 1.5.dp.toPx()
        val c = Color(0xFFC8C6C5).copy(alpha = 0.8f)
        listOf(Offset(0f, 0f) to Offset(1f, 1f), Offset(size.width, 0f) to Offset(-1f, 1f),
            Offset(0f, size.height) to Offset(1f, -1f), Offset(size.width, size.height) to Offset(-1f, -1f)).forEach { (o, d) ->
            drawLine(c, o, o + Offset(len * d.x, 0f), w)
            drawLine(c, o, o + Offset(0f, len * d.y), w)
        }
        val center = Offset(size.width / 2, size.height / 2)
        drawCircle(Color(0xFFC8C6C5).copy(alpha = 0.35f), 52.dp.toPx(), center, style = Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f, 12f))))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(38.dp).rotate(45f).border(1.dp, Color(0xFFC8C6C5)), contentAlignment = Alignment.Center) {
            Box(Modifier.size(6.dp).background(MaterialTheme.colorScheme.onSurface))
        }
        Text(
            "[ + ] ${ui.lens.label} · ${"%.1f".format(ui.lens.zoom)}×",
            style = mono(9.sp, MaterialTheme.colorScheme.onSurface),
            modifier = Modifier.padding(top = 120.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF0D0E0F).copy(alpha = 0.8f)).padding(horizontal = 8.dp, vertical = 2.dp),
        )
        Text(if (ui.mono) "MONO D-96" else "COLOR", style = mono(9.sp, Color(0xFFC8C6C5).copy(alpha = 0.7f)),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp))
        Text("GOSTUPID // OPTIC.ENGINE", style = mono(8.sp, Color(0xFF929090).copy(alpha = 0.6f)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp))
    }
}

@Composable
private fun ExposureLadder(value: Int, range: IntRange, onChange: (Int) -> Unit, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(4.dp)).background(Color(0xFF0D0E0F).copy(alpha = 0.7f)).padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(2, 1, 0, -1, -2).forEach { ev ->
            val index = ev * 2
            val on = value == index
            Text(if (ev > 0) "+$ev" else "$ev", style = mono(if (on) 10.sp else 8.sp, if (on) MaterialTheme.colorScheme.onSurface else Color(0xFFC8C6C5), if (on) FontWeight.Bold else FontWeight.Normal),
                modifier = Modifier.clickable(enabled = index in range || range == 0..0) { onChange(index) }.padding(horizontal = 4.dp, vertical = 2.dp))
        }
    }
}

@Composable
fun PhotoRoll(photos: List<Uri>, onDelete: (Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState { photos.size }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("←", style = mono(16.sp, MaterialTheme.colorScheme.onSurface), modifier = Modifier.clickable(onClick = onClose).padding(end = 16.dp))
            Text("ROLL · ${pager.currentPage + 1}/${photos.size}", style = mono(10.sp, Color(0xFFC8C6C5)), modifier = Modifier.weight(1f))
            Text(if (confirm) "TAP AGAIN TO DELETE" else "DELETE", style = mono(10.sp, MaterialTheme.colorScheme.onSurface),
                modifier = Modifier.clickable {
                    if (confirm) { photos.getOrNull(pager.currentPage)?.let(onDelete); confirm = false } else confirm = true
                }.padding(8.dp))
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            var bitmap by remember(page) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(photos[page]) { bitmap = withContext(Dispatchers.IO) { Photos.load(context, photos[page]) } }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
        }
    }
}

private fun mono(size: androidx.compose.ui.unit.TextUnit, color: Color, weight: FontWeight = FontWeight.Medium) =
    androidx.compose.ui.text.TextStyle(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = size, color = color, fontWeight = weight, letterSpacing = androidx.compose.ui.unit.TextUnit(0.08f, androidx.compose.ui.unit.TextUnitType.Em))