package com.gostupid.launcher.together

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gostupid.launcher.Mono
import com.gostupid.launcher.camera.Photos
import com.gostupid.launcher.camera.zoomLabel
import com.gostupid.launcher.ui.Notice
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The camera as it sits inside its word: a rounded black-and-white viewfinder, zoom stops and a
 * shutter. Photos save to the same roll as the full camera; [onFull] opens that for the roll and
 * the extra controls.
 */
@Composable
fun ColumnScope.CardCamera(onFull: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val preview = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            setRenderEffect(RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })))
        }
    }
    val capture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build())
            .build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var zoomMin by remember { mutableFloatStateOf(1f) }
    var zoomMax by remember { mutableFloatStateOf(1f) }
    var thumb by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    val flash = remember { Animatable(0f) }

    suspend fun loadThumb() {
        thumb = withContext(Dispatchers.IO) { Photos.list(context).firstOrNull()?.let { Photos.thumbnail(context, it) } }
    }
    LaunchedEffect(Unit) { loadThumb() }

    DisposableEffect(lifecycleOwner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            val provider = future.get()
            val p = Preview.Builder()
                .setResolutionSelector(ResolutionSelector.Builder().setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY).build())
                .build().also { it.surfaceProvider = preview.surfaceProvider }
            runCatching {
                provider.unbindAll()
                camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, p, capture).also {
                    it.cameraInfo.zoomState.value?.let { z -> zoomMin = z.minZoomRatio; zoomMax = z.maxZoomRatio }
                }
            }.onFailure { Notice.show("Couldn't open the camera") }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { future.get().unbindAll() } }
    }
    LaunchedEffect(camera, zoom) { camera?.cameraControl?.setZoomRatio(zoom.coerceIn(zoomMin, zoomMax)) }
    val stops = buildList {
        if (zoomMin < 0.95f) add(zoomMin)
        add(1f)
        if (zoomMax >= 2f) add(2f)
        if (zoomMax >= 5f) add(5f)
    }

    fun shoot() {
        if (busy) return
        busy = true
        Halo.emit(HaloEvent.Shutter)
        scope.launch { flash.snapTo(.9f); flash.animateTo(0f, tween(220)) }
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val rotation = image.imageInfo.rotationDegrees
                val raw = image.toBitmap()
                image.close()
                scope.launch {
                    withContext(Dispatchers.Default) { Photos.save(context, Photos.mono(Photos.rotate(raw, rotation))) }
                        ?: Notice.show("Couldn't save the photo")
                    loadThumb()
                    busy = false
                }
            }
            override fun onError(exception: ImageCaptureException) { Notice.show("Capture failed"); busy = false }
        })
    }

    // Viewfinder
    Box(
        Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color(0xFF111111))
            .pointerInput(Unit) {
                detectTapGestures { o ->
                    val point = preview.meteringPointFactory.createPoint(o.x, o.y)
                    camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                }
            },
    ) {
        AndroidView(factory = { preview }, modifier = Modifier.fillMaxSize())
        if (flash.value > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))
    }

    // Zoom stops
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally)) {
        stops.forEach { z ->
            val on = kotlin.math.abs(zoom - z) < 0.05f
            Text(zoomLabel(z) + "x", style = TextStyle(fontFamily = Mono, fontSize = 13.sp, color = if (on) Color.White else Color(0xFF8C8C8C)),
                modifier = Modifier.clickable { zoom = z; Halo.emit(HaloEvent.Tick) }.padding(6.dp))
        }
    }

    // Last photo · shutter · full camera
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF141414)).clickable(onClick = onFull)) {
                thumb?.let { Image(it.asImageBitmap(), contentDescription = "Last photo", contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            }
        }
        Box(
            Modifier.size(64.dp).border(2.dp, Color.White, CircleShape).padding(6.dp).clip(CircleShape)
                .background(if (busy) Color(0xFF8C8C8C) else Color.White).clickable { shoot() },
        )
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            Text("FULL →", style = TextStyle(fontFamily = Mono, fontSize = 13.sp, letterSpacing = 1.3.sp, color = Color(0xFF8C8C8C)),
                modifier = Modifier.clickable(onClick = onFull).padding(vertical = 10.dp))
        }
    }
    Spacer(Modifier.width(0.dp))
}
