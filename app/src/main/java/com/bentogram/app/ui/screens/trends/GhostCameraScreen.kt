package com.bentogram.app.ui.screens.trends

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.bentogram.app.data.local.room.ProgressPhotoEntity
import com.bentogram.app.domain.audio.BentoSound
import com.bentogram.app.ui.MainViewModel
import com.bentogram.app.ui.theme.LocalBentoColors
import java.io.File
import java.time.LocalDate

/**
 * PIN-Locked Ghost Camera Progress Vault:
 * - Private physique photo log stored strictly inside app-private filesDir/ghost_vault/
 * - 30% opacity ghost overlay of previous check-in photo on CameraX preview
 * - Side-by-side Before/After comparison slider
 */
@Composable
fun GhostCameraScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val bento = LocalBentoColors.current
    val profile by viewModel.profileFlow.collectAsState()
    val photos by viewModel.progressPhotosFlow.collectAsState()

    var unlocked by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var compareSplit by remember { mutableStateOf(0.5f) }
    var showGhostOverlay by remember { mutableStateOf(true) }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPerm = it
    }

    val imageCapture = remember { ImageCapture.Builder().build() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Text("Ghost Camera Progress Vault", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        if (!unlocked) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = bento.cardBg)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = bento.taro, modifier = Modifier.size(42.dp))
                    Text("Private Vault Locked", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Default PIN: ${profile.ghostPin}", style = MaterialTheme.typography.labelSmall, color = bento.mutedText)
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { pinInput = it.take(6); pinError = false },
                        label = { Text("Enter Vault PIN") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        isError = pinError,
                        singleLine = true
                    )
                    Button(onClick = {
                        if (pinInput == profile.ghostPin) {
                            unlocked = true
                            viewModel.soundEngine.play(BentoSound.UNLOCK_SPARKLE)
                        } else {
                            pinError = true
                            viewModel.soundEngine.play(BentoSound.LOCKED_CLUNK)
                        }
                    }) { Text("Unlock Vault") }
                }
            }
        } else {
            // Live CameraX Preview with 30% Opacity Ghost Overlay of Previous Photo
            val latestPhotoFile = photos.firstOrNull()?.let { File(it.filePath) }?.takeIf { it.exists() }
            val latestBitmap = remember(latestPhotoFile) {
                latestPhotoFile?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(270.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF1A1816)),
                contentAlignment = Alignment.Center
            ) {
                if (!hasCameraPerm) {
                    Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) {
                        Text("Grant Camera for Ghost Vault")
                    }
                } else {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val future = ProcessCameraProvider.getInstance(ctx)
                            future.addListener({
                                val provider = future.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                runCatching {
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageCapture
                                    )
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        }
                    )

                    // 30% Opacity Ghost Overlay!
                    if (showGhostOverlay && latestBitmap != null) {
                        Image(
                            bitmap = latestBitmap.asImageBitmap(),
                            contentDescription = "30% Ghost Overlay",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(0.30f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = showGhostOverlay,
                    onClick = { showGhostOverlay = !showGhostOverlay },
                    label = { Text("30% Ghost Overlay") }
                )
                Button(
                    enabled = hasCameraPerm,
                    onClick = {
                        val vaultDir = File(context.filesDir, "ghost_vault").apply { mkdirs() }
                        val outFile = File(vaultDir, "checkin_${System.currentTimeMillis()}.jpg")
                        val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                        imageCapture.takePicture(
                            opts,
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                    viewModel.soundEngine.play(BentoSound.SCANNER_LOCK)
                                    viewModel.saveProgressPhoto(
                                        ProgressPhotoEntity(
                                            dateEpochDay = LocalDate.now().toEpochDay(),
                                            filePath = outFile.absolutePath,
                                            weightKg = profile.currentWeightKg
                                        )
                                    )
                                }
                                override fun onError(exception: ImageCaptureException) {
                                    viewModel.showBanner("Capture failed: ${exception.message}")
                                }
                            }
                        )
                    }
                ) {
                    Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Snap Check-In")
                }
            }

            // Side-by-Side Comparison Slider when 2+ check-ins exist
            if (photos.size >= 2) {
                val oldest = remember(photos.last().filePath) {
                    runCatching { BitmapFactory.decodeFile(photos.last().filePath) }.getOrNull()
                }
                val newest = latestBitmap
                if (oldest != null && newest != null) {
                    Text("Before vs. Latest Comparison", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(16.dp))
                    ) {
                        Image(
                            bitmap = oldest.asImageBitmap(),
                            contentDescription = "Before",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(compareSplit.coerceIn(0.15f, 0.85f))
                                .fillMaxHeight()
                        )
                        Image(
                            bitmap = newest.asImageBitmap(),
                            contentDescription = "After",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight((1f - compareSplit).coerceIn(0.15f, 0.85f))
                                .fillMaxHeight()
                        )
                    }
                    Slider(value = compareSplit, onValueChange = { compareSplit = it }, valueRange = 0.2f..0.8f)
                }
            } else {
                Text(
                    "Stored privately in app vault (${photos.size} photos). Snap 2+ check-ins to compare side-by-side.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = bento.mutedText
                )
            }
        }
    }
}
