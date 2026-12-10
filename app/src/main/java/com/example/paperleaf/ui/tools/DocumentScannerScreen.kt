package com.example.paperleaf.ui.tools

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.paperleaf.pdf.DocumentScanProcessor
import com.example.paperleaf.pdf.PerspectiveQuad
import com.example.paperleaf.pdf.ScanFilterMode
import com.example.paperleaf.viewmodel.ToolsOperationState
import com.example.ui.theme.BentoIndigo
import com.example.ui.theme.bentoCardColor
import java.io.File
import kotlin.math.hypot

/**
 * 100% offline CameraX Document Scanner with interactive 4-corner perspective crop adjustment,
 * Enhanced/B&W document filtering, multi-page capture tray, and direct PDF creation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScannerScreen(
    toolsState: ToolsOperationState,
    onBack: () -> Unit,
    onSaveScannedPages: (List<Bitmap>) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    var pendingCapture by remember { mutableStateOf<Bitmap?>(null) }
    var activeQuad by remember { mutableStateOf(PerspectiveQuad()) }
    var selectedFilter by remember { mutableStateOf(ScanFilterMode.ENHANCED) }
    var captureError by remember { mutableStateOf<String?>(null) }
    val scannedPages = remember { mutableStateListOf<Bitmap>() }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    DisposableEffect(Unit) {
        onDispose {
            pendingCapture?.recycle()
            scannedPages.forEach { if (!it.isRecycled) it.recycle() }
            scannedPages.clear()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface
                ),
                title = {
                    Column {
                        Text("Document Scanner", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${scannedPages.size} page(s) ready • 100% offline",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("scanner_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Navigate back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (toolsState.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = toolsState.busyLabel,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }

            val draftBitmap = pendingCapture
            if (draftBitmap != null) {
                // Perspective Crop & Filter review stage
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black)
                        .padding(12.dp)
                ) {
                    PerspectiveCropOverlay(
                        bitmap = draftBitmap,
                        quad = activeQuad,
                        onQuadChange = { activeQuad = it },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Surface(
                    color = bentoCardColor(),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Drag corners to align document edges", style = MaterialTheme.typography.labelMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ScanFilterMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = selectedFilter == mode,
                                    onClick = { selectedFilter = mode },
                                    label = { Text(mode.label) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = {
                                    draftBitmap.recycle()
                                    pendingCapture = null
                                },
                                modifier = Modifier.weight(1f)
                            ) { Text("Retake") }
                            Button(
                                onClick = {
                                    val warped = DocumentScanProcessor.warpAndFilter(
                                        source = draftBitmap,
                                        quad = activeQuad,
                                        filterMode = selectedFilter
                                    )
                                    scannedPages.add(warped)
                                    draftBitmap.recycle()
                                    pendingCapture = null
                                    activeQuad = PerspectiveQuad()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scanner_confirm_crop_button")
                            ) { Text("Keep Page") }
                        }
                    }
                }
            } else if (!hasCameraPermission) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "Camera permission is required to scan paper documents offline.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("scanner_grant_camera_button")
                    ) {
                        Text("Grant Camera Permission")
                    }
                }
            } else {
                // Live CameraX preview
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black)
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                                providerFuture.addListener({
                                    val provider = runCatching { providerFuture.get() }.getOrNull() ?: return@addListener
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(surfaceProvider)
                                    }
                                    runCatching {
                                        provider.unbindAll()
                                        provider.bindToLifecycle(
                                            lifecycleOwner,
                                            CameraSelector.DEFAULT_BACK_CAMERA,
                                            preview,
                                            imageCapture
                                        )
                                    }.onFailure { err ->
                                        captureError = err.message ?: "Camera unavailable"
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("scanner_camera_preview")
                    )

                    captureError?.let { err ->
                        Text(
                            text = err,
                            color = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .background(Color.Black.copy(alpha = 0.7f))
                                .padding(8.dp)
                        )
                    }
                }

                Surface(
                    color = bentoCardColor(),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val tempOut = File(context.cacheDir, "scan_${System.currentTimeMillis()}.jpg")
                                val opts = ImageCapture.OutputFileOptions.Builder(tempOut).build()
                                imageCapture.takePicture(
                                    opts,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            val decoded = BitmapFactory.decodeFile(tempOut.absolutePath)
                                            tempOut.delete()
                                            if (decoded != null) {
                                                pendingCapture = decoded
                                                activeQuad = PerspectiveQuad()
                                                captureError = null
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            tempOut.delete()
                                            captureError = exception.message ?: "Capture failed"
                                        }
                                    }
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("scanner_capture_button")
                        ) {
                            Text("Capture Page")
                        }

                        Button(
                            enabled = scannedPages.isNotEmpty() && !toolsState.isBusy,
                            onClick = { onSaveScannedPages(scannedPages.toList()) },
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("scanner_save_pdf_button")
                        ) {
                            Text("Save PDF (${scannedPages.size})")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PerspectiveCropOverlay(
    bitmap: Bitmap,
    quad: PerspectiveQuad,
    onQuadChange: (PerspectiveQuad) -> Unit,
    modifier: Modifier = Modifier
) {
    var activeCorner by remember { mutableStateOf(-1) }
    val cropAccent = BentoIndigo

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "Captured page preview",
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(quad) {
                    detectDragGestures(
                        onDragStart = { start ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val pts = listOf(
                                Offset(quad.tlX * w, quad.tlY * h),
                                Offset(quad.trX * w, quad.trY * h),
                                Offset(quad.brX * w, quad.brY * h),
                                Offset(quad.blX * w, quad.blY * h)
                            )
                            activeCorner = pts.indices.minByOrNull { idx ->
                                hypot((pts[idx].x - start.x).toDouble(), (pts[idx].y - start.y).toDouble())
                            } ?: -1
                        },
                        onDragEnd = { activeCorner = -1 },
                        onDragCancel = { activeCorner = -1 },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val dx = dragAmount.x / w
                            val dy = dragAmount.y / h
                            val updated = when (activeCorner) {
                                0 -> quad.copy(
                                    tlX = (quad.tlX + dx).coerceIn(0.01f, 0.90f),
                                    tlY = (quad.tlY + dy).coerceIn(0.01f, 0.90f)
                                )
                                1 -> quad.copy(
                                    trX = (quad.trX + dx).coerceIn(0.10f, 0.99f),
                                    trY = (quad.trY + dy).coerceIn(0.01f, 0.90f)
                                )
                                2 -> quad.copy(
                                    brX = (quad.brX + dx).coerceIn(0.10f, 0.99f),
                                    brY = (quad.brY + dy).coerceIn(0.10f, 0.99f)
                                )
                                3 -> quad.copy(
                                    blX = (quad.blX + dx).coerceIn(0.01f, 0.90f),
                                    blY = (quad.blY + dy).coerceIn(0.10f, 0.99f)
                                )
                                else -> quad
                            }
                            onQuadChange(updated)
                        }
                    )
                }
        ) {
            val tl = Offset(quad.tlX * size.width, quad.tlY * size.height)
            val tr = Offset(quad.trX * size.width, quad.trY * size.height)
            val br = Offset(quad.brX * size.width, quad.brY * size.height)
            val bl = Offset(quad.blX * size.width, quad.blY * size.height)

            val path = Path().apply {
                moveTo(tl.x, tl.y)
                lineTo(tr.x, tr.y)
                lineTo(br.x, br.y)
                lineTo(bl.x, bl.y)
                close()
            }
            // High-contrast double stroke (white halo + Bento Indigo) visible on both white paper & dark backgrounds
            drawPath(path = path, color = Color.White, style = Stroke(width = 9f))
            drawPath(path = path, color = cropAccent, style = Stroke(width = 5f))
            listOf(tl, tr, br, bl).forEach { pt ->
                drawCircle(color = Color.White, radius = 22f, center = pt)
                drawCircle(color = cropAccent, radius = 14f, center = pt)
            }
        }
    }
}
