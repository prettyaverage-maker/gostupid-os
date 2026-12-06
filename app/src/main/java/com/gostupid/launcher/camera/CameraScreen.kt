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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.Brush
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gostupid.launcher.Chip
import com.gostupid.launcher.Toggle
import com.gostupid.launcher.ToggleStyle
import com.gostupid.launcher.MobileBlankShell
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
    val battery: String = "",
    val zoom: Float = 1f,
    /** Zoom presets the phone can do, e.g. 0.6 (ultra-wide), 1, 2, 5. */
    val zoomStops: List<Float> = listOf(1f, 2f),
)

/**
 * The camera. As a [card] it sits inside its tool: a rounded viewfinder with the controls as words
 * under it, and the roll opening in the same place. Full-screen it is the lock screen's camera, where
 * in [secure] mode the roll stays hidden.
 */
@Composable
fun CameraScreen(secure: Boolean, onExit: () -> Unit, card: Boolean = false) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val lens = Lens.Wide
    var zoom by remember { mutableStateOf(1f) }
    var zoomMin by remember { mutableStateOf(1f) }
    var zoomMax by remember { mutableStateOf(1f) }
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
    var front by remember { mutableStateOf(false) }
    val battery = com.gostupid.launcher.rememberStatus().battery

    suspend fun reloadRoll() {
        if (secure) return
        roll = withContext(Dispatchers.IO) { Photos.list(context) }
        thumb = roll.firstOrNull()?.let { withContext(Dispatchers.IO) { Photos.thumbnail(context, it) } }
    }

    LaunchedEffect(Unit) { reloadRoll() }
    DisposableEffect(lifecycleOwner, front) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val preview = Preview.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build())
                .build().also { it.surfaceProvider = previewView.surfaceProvider }
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(lifecycleOwner, if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA, preview, capture).also {
                    range = it.cameraInfo.exposureState.exposureCompensationRange.let { r -> r.lower..r.upper }
                    it.cameraInfo.zoomState.value?.let { z -> zoomMin = z.minZoomRatio; zoomMax = z.maxZoomRatio }
                }
            }.onFailure { Notice.show("Couldn't open the camera") }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { future.get().unbindAll() } }
    }
    LaunchedEffect(mono) {
        previewView.setRenderEffect(if (mono) RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })) else null)
    }
    LaunchedEffect(camera, zoom) { camera?.cameraControl?.setZoomRatio(zoom.coerceIn(zoomMin, zoomMax)) }
    // Presets like a modern phone: ultra-wide (when the phone exposes it), 1x, 2x, 5x.
    val zoomStops = buildList {
        if (zoomMin < 0.95f) add(zoomMin)
        add(1f)
        if (zoomMax >= 2f) add(2f)
        if (zoomMax >= 5f) add(5f)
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
        com.gostupid.launcher.together.Halo.emit(com.gostupid.launcher.together.HaloEvent.Shutter)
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

    val ui = CameraUi(lens, flash, mode, mono, exposure, range, roll.size, thumb, busy, countdown, secure, battery, zoom, zoomStops)
    val focusAt = { x: Float, y: Float ->
        val point = previewView.meteringPointFactory.createPoint(x, y)
        camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
        Unit
    }
    val delete = { uri: Uri ->
        Photos.delete(context, uri)
        scope.launch { reloadRoll(); if (roll.isEmpty()) viewingRoll = false }
        Unit
    }

    if (card) {
        // In the tool: back steps out of the roll; leaving the tool itself is the home gesture.
        com.gostupid.launcher.ui.InnerBack(viewingRoll) { viewingRoll = false }
        LaunchedEffect(Unit) { previewView.scaleType = PreviewView.ScaleType.FILL_CENTER }
        com.gostupid.launcher.together.Flow(viewingRoll, forward = viewingRoll, modifier = Modifier.fillMaxSize()) { rolling ->
            if (rolling) CardRoll(roll, onDelete = delete, onClose = { viewingRoll = false })
            else CameraCard(
                ui = ui,
                shutterFlash = shutterFlash.value,
                viewfinder = { AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize()) },
                onFocus = focusAt,
                onFlash = { flash = FlashMode.entries[(flash.ordinal + 1) % FlashMode.entries.size] },
                onMono = { mono = !mono },
                onShutter = ::onShutter,
                onRoll = { if (roll.isNotEmpty()) viewingRoll = true },
                onFlip = { front = !front; zoom = 1f },
                onZoom = { zoom = it.coerceIn(zoomMin, zoomMax) },
                onPinch = { scale -> zoom = (zoom * scale).coerceIn(zoomMin, zoomMax) },
            )
        }
        return
    }

    BackHandler { if (viewingRoll) viewingRoll = false else onExit() }

    if (viewingRoll && !secure) {
        PhotoRoll(roll, onDelete = delete, onClose = { viewingRoll = false })
        return
    }

    MobileBlankShell(
        immersive = true,
        content = {
            CameraChrome(
                ui = ui,
                shutterFlash = shutterFlash.value,
                viewfinder = {
                    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
                },
                onFocus = focusAt,
                onFlash = { flash = FlashMode.entries[(flash.ordinal + 1) % FlashMode.entries.size] },
                onMono = { mono = !mono },
                onShutter = ::onShutter,
                onRoll = { if (!secure && roll.isNotEmpty()) viewingRoll = true },
                onExit = onExit,
                onFlip = { front = !front; zoom = 1f },
                onZoom = { zoom = it.coerceIn(zoomMin, zoomMax) },
                onPinch = { scale -> zoom = (zoom * scale).coerceIn(zoomMin, zoomMax) },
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
    onFlash: () -> Unit,
    onMono: () -> Unit,
    onShutter: () -> Unit,
    onRoll: () -> Unit,
    onExit: () -> Unit,
    onFlip: () -> Unit = {},
    onZoom: (Float) -> Unit = {},
    onPinch: (Float) -> Unit = {},
) {
    val white = Color.White
    val glass = Color.Black.copy(alpha = 0.4f)
    val hairline = Color.White.copy(alpha = 0.12f)

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // Edge-to-edge viewfinder, tap to focus
        viewfinder()
        FocusTapLayer(onFocus, onPinch)

        // Framing corners and a faint focus ring
        Canvas(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, top = 112.dp, bottom = 168.dp)) {
            val len = 16.dp.toPx()
            val w = 2.dp.toPx()
            val c = white.copy(alpha = 0.4f)
            listOf(Offset(0f, 0f) to Offset(1f, 1f), Offset(size.width, 0f) to Offset(-1f, 1f),
                Offset(0f, size.height) to Offset(1f, -1f), Offset(size.width, size.height) to Offset(-1f, -1f)).forEach { (o, d) ->
                drawLine(c, o, o + Offset(len * d.x, 0f), w)
                drawLine(c, o, o + Offset(0f, len * d.y), w)
            }
            val center = Offset(size.width / 2, size.height / 2)
            drawCircle(white.copy(alpha = 0.3f), 16.dp.toPx(), center, style = Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f, 6f))))
            drawCircle(white.copy(alpha = 0.6f), 2.dp.toPx(), center)
        }

        Box(Modifier.fillMaxSize().alpha(shutterFlash).background(white))
        ui.countdown?.let {
            Text("$it", style = mono(96.sp, white, FontWeight.Bold), modifier = Modifier.align(Alignment.Center))
        }

        Column(Modifier.fillMaxSize()) {
            // Top: flash and mode in the middle, battery on the right. Swipe from the edge to leave.
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.8f), Color.Black.copy(alpha = 0.4f), Color.Transparent)))
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Spacer(Modifier.width(48.dp))

                Row(
                    Modifier.clip(CircleShape).background(glass).border(1.dp, hairline, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        when (ui.flash) { FlashMode.Off -> Icons.Filled.FlashOff; FlashMode.Auto -> Icons.Filled.FlashAuto; FlashMode.On -> Icons.Filled.FlashOn },
                        "Flash ${ui.flash.label}", tint = if (ui.flash == FlashMode.Off) white.copy(alpha = 0.7f) else white,
                        modifier = Modifier.size(18.dp).clickable(onClick = onFlash),
                    )
                    Box(Modifier.padding(horizontal = 12.dp).width(1.dp).height(12.dp).background(white.copy(alpha = 0.2f)))
                    Row(Modifier.clickable(onClick = onMono), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(if (ui.busy) white.copy(alpha = 0.4f) else white))
                        Spacer(Modifier.width(6.dp))
                        Text(if (ui.mono) "MONO" else "COLOR", style = mono(11.sp, white.copy(alpha = 0.9f)))
                    }
                }

                Box(Modifier.width(48.dp), contentAlignment = Alignment.CenterEnd) {
                    if (ui.battery.isNotEmpty()) Text(
                        ui.battery,
                        style = mono(10.sp, white),
                        modifier = Modifier.clip(CircleShape).background(glass).border(1.dp, hairline, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // Zoom presets, like a modern phone: 0.5x (ultra-wide), 1x, 2x, 5x. Pinch for anything between.
            ZoomStops(ui.zoom, ui.zoomStops, onZoom, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 12.dp))

            // Bottom: roll, shutter, flip
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.5f), Color.Black.copy(alpha = 0.9f))))
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(start = 32.dp, end = 32.dp, top = 24.dp, bottom = 28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF1C1C1C)).border(1.dp, white.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .clickable(onClick = onRoll),
                    contentAlignment = Alignment.Center,
                ) {
                    if (!ui.secure) ui.rollThumb?.let {
                        Image(it.asImageBitmap(), "Last photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    if (ui.secure) Icon(Icons.Filled.Lock, "Locked", tint = white.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
                }

                Box(Modifier.size(80.dp).clip(CircleShape).border(2.dp, white.copy(alpha = 0.5f), CircleShape).padding(7.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.fillMaxSize().clip(CircleShape).background(if (ui.busy) white.copy(alpha = 0.5f) else white).clickable(onClick = onShutter),
                    )
                }

                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(glass).border(1.dp, white.copy(alpha = 0.2f), CircleShape).clickable(onClick = onFlip),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Filled.Sync, "Flip camera", tint = white.copy(alpha = 0.9f), modifier = Modifier.size(22.dp)) }
            }
        }
    }
}

/**
 * The camera inside its tool: a rounded viewfinder, then two rows of controls. FLASH and MONO flank
 * the zoom stops; the last photo and FLIP flank the shutter. Tap the picture to focus, pinch to zoom.
 */
@Composable
fun CameraCard(
    ui: CameraUi,
    shutterFlash: Float,
    viewfinder: @Composable () -> Unit,
    onFocus: (Float, Float) -> Unit,
    onFlash: () -> Unit,
    onMono: () -> Unit,
    onShutter: () -> Unit,
    onRoll: () -> Unit,
    onFlip: () -> Unit = {},
    onZoom: (Float) -> Unit = {},
    onPinch: (Float) -> Unit = {},
) {
    val ink = com.gostupid.launcher.together.Look.Ink
    val muted = com.gostupid.launcher.together.Look.Muted
    val word = com.gostupid.launcher.together.Look.Action
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 6.dp)) {
        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF0C0C0C))) {
            viewfinder()
            FocusTapLayer(onFocus, onPinch)
            Box(Modifier.fillMaxSize().alpha(shutterFlash).background(Color.White))
        }

        // Flash · zoom stops · mono
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                Text("FLASH ${ui.flash.label}", style = word.copy(fontSize = 11.sp, color = if (ui.flash == FlashMode.Off) muted else ink),
                    modifier = Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onFlash).padding(vertical = 10.dp).testTag("flash"))
            }
            val current = ui.zoomStops.minByOrNull { kotlin.math.abs(it - ui.zoom) } ?: 1f
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ui.zoomStops.forEach { stop ->
                    val on = stop == current
                    Text((if (on) zoomLabel(ui.zoom) else zoomLabel(stop)) + "x",
                        style = androidx.compose.ui.text.TextStyle(fontFamily = com.gostupid.launcher.Mono, fontSize = 13.sp, color = if (on) ink else muted),
                        modifier = Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {
                            onZoom(stop); com.gostupid.launcher.together.Halo.emit(com.gostupid.launcher.together.HaloEvent.Tick)
                        }.padding(horizontal = 6.dp, vertical = 10.dp))
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text(if (ui.mono) "MONO" else "COLOUR", style = word.copy(fontSize = 11.sp, color = if (ui.mono) ink else muted),
                    modifier = Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onMono).padding(vertical = 10.dp).testTag("mono"))
            }
        }

        // Last photo · shutter · flip
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                Box(Modifier.size(44.dp).clip(RoundedCornerShape(11.dp)).background(Color(0xFF141414)).clickable(onClick = onRoll).testTag("last-photo")) {
                    ui.rollThumb?.let { Image(it.asImageBitmap(), "Last photo", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                }
            }
            Box(
                Modifier.size(66.dp).border(2.dp, ink, CircleShape).padding(6.dp).clip(CircleShape)
                    .background(if (ui.busy) muted else ink).clickable(onClick = onShutter).testTag("shutter"),
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                Text("FLIP", style = word.copy(color = muted),
                    modifier = Modifier.clickable(interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null, onClick = onFlip).padding(vertical = 12.dp).testTag("flip"))
            }
        }
    }
}

/** Your photos, in the same card the viewfinder was in. Swipe across them; back returns to the camera. */
@Composable
fun CardRoll(photos: List<Uri>, onDelete: (Uri) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState { photos.size }
    var confirm by remember { mutableStateOf(false) }
    val look = com.gostupid.launcher.together.Look
    LaunchedEffect(pager.currentPage) { confirm = false }
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, bottom = 6.dp)) {
        HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF0C0C0C)), pageSpacing = 12.dp) { page ->
            var bitmap by remember(page) { mutableStateOf<Bitmap?>(null) }
            LaunchedEffect(photos.getOrNull(page)) { bitmap = photos.getOrNull(page)?.let { withContext(Dispatchers.IO) { Photos.load(context, it) } } }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                bitmap?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            com.gostupid.launcher.together.WordAction("‹ CAMERA", onClick = onClose)
            Spacer(Modifier.weight(1f))
            Text("${(pager.currentPage + 1).coerceAtMost(photos.size)} OF ${photos.size}", style = look.Meta)
            Spacer(Modifier.weight(1f))
            com.gostupid.launcher.together.WordAction(if (confirm) "SURE?" else "DELETE", color = if (confirm) look.Alert else look.Muted) {
                if (confirm) { photos.getOrNull(pager.currentPage)?.let(onDelete); confirm = false } else confirm = true
            }
        }
    }
}

@Composable
private fun FocusTapLayer(onFocus: (Float, Float) -> Unit, onPinch: (Float) -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures { onFocus(it.x, it.y) } }
            .pointerInput(Unit) { detectTransformGestures { _, _, zoom, _ -> if (zoom != 1f) onPinch(zoom) } }
    )
}

/** The zoom pill: the current preset is a white circle showing e.g. "1×"; tap another to jump to it. */
@Composable
private fun ZoomStops(zoom: Float, stops: List<Float>, onZoom: (Float) -> Unit, modifier: Modifier = Modifier) {
    if (stops.size < 2) return
    val white = Color.White
    // The preset you're on, or nearest to while pinching.
    val current = stops.minByOrNull { kotlin.math.abs(it - zoom) } ?: 1f
    Row(
        modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .border(1.dp, white.copy(alpha = 0.12f), CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        stops.forEach { stop ->
            val on = stop == current
            Box(
                Modifier
                    .size(if (on) 40.dp else 34.dp)
                    .clip(CircleShape)
                    .background(if (on) white else Color.Transparent)
                    .clickable { onZoom(stop) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (on) zoomLabel(zoom) + "×" else zoomLabel(stop),
                    style = mono(if (on) 11.sp else 10.sp, if (on) Color.Black else white.copy(alpha = 0.85f), FontWeight.SemiBold),
                    maxLines = 1,
                )
            }
        }
    }
}

/** 0.6, 1, 1.4, 2, 5 — one decimal only when it isn't a whole number. */
internal fun zoomLabel(z: Float): String {
    val r = kotlin.math.round(z * 10f) / 10f
    return if (r % 1f == 0f) r.toInt().toString() else "%.1f".format(r)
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