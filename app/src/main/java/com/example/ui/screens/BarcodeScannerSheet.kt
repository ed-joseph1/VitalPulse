package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.MealType
import com.example.model.NutritionLookupResult
import com.example.viewmodel.BarcodeLookupState
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BarcodeScannerSheet(
  lookupState: BarcodeLookupState,
  onCodeDetected: (rawValue: String, isQrCode: Boolean) -> Unit,
  onResetLookup: () -> Unit,
  onLogProduct: (NutritionLookupResult, MealType) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

  var hasCameraPermission by remember {
    mutableStateOf(
      ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
    )
  }
  var torchEnabled by remember { mutableStateOf(false) }
  var manualCode by remember { mutableStateOf("") }

  val permissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission(),
    onResult = { granted -> hasCameraPermission = granted },
  )

  ModalBottomSheet(
    onDismissRequest = {
      onResetLookup()
      onDismiss()
    },
    sheetState = sheetState,
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text("Scan Food QR / Barcode", style = MaterialTheme.typography.headlineSmall)
          Text(
            text = "Pull sugars, fats, sodium, fiber & full nutrition facts",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (hasCameraPermission && lookupState is BarcodeLookupState.Idle) {
          IconButton(
            onClick = { torchEnabled = !torchEnabled },
            modifier = Modifier.testTag("scanner_torch_toggle"),
          ) {
            Icon(
              imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
              contentDescription = if (torchEnabled) "Turn off flashlight" else "Turn on flashlight",
              tint = if (torchEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      when (lookupState) {
        is BarcodeLookupState.Idle -> {
          if (hasCameraPermission) {
            CameraBarcodePreview(
              torchEnabled = torchEnabled,
              onCodeDetected = onCodeDetected,
              modifier = Modifier
                .fillMaxWidth()
                .height(270.dp)
                .clip(RoundedCornerShape(20.dp)),
            )
          } else {
            Surface(
              color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
              shape = RoundedCornerShape(20.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.CameraAlt,
                  contentDescription = "Camera permission required",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(40.dp),
                )
                Text("Allow camera to scan food labels", style = MaterialTheme.typography.titleMedium)
                Text(
                  text = "Point at any UPC barcode or QR code on packaged food and drinks to automatically load nutrition details.",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                  onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                  modifier = Modifier.testTag("grant_camera_permission_button"),
                ) {
                  Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Enable Camera Scanner")
                }
              }
            }
          }
        }

        is BarcodeLookupState.Loading -> {
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              CircularProgressIndicator()
              Text("Looking up nutrition facts…", style = MaterialTheme.typography.titleMedium)
              Text(
                text = lookupState.rawCode.take(80),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }

        is BarcodeLookupState.Success -> {
          NutritionFactsPreviewCard(
            item = lookupState.result,
            initialMealType = MealType.SNACK,
            logButtonLabel = "Log to Food Journal",
            onLog = { scaled, mealType ->
              onLogProduct(scaled, mealType)
              onResetLookup()
              onDismiss()
            },
          )
          OutlinedButton(
            onClick = onResetLookup,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("scan_another_button"),
          ) {
            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Scan Another Item")
          }
        }

        is BarcodeLookupState.Error -> {
          Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "Could not load nutrition facts",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              Text(
                text = lookupState.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
              FilledTonalButton(onClick = onResetLookup) {
                Text("Try Scanning Again")
              }
            }
          }
        }
      }

      // Manual barcode / QR text lookup fallback
      Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.padding(14.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = "Or type a barcode / product QR text",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = manualCode,
              onValueChange = { manualCode = it },
              placeholder = { Text("e.g., 0049000050103") },
              singleLine = true,
              modifier = Modifier
                .weight(1f)
                .testTag("manual_barcode_input"),
            )
            FilledTonalButton(
              onClick = {
                val trimmed = manualCode.trim()
                if (trimmed.isNotEmpty()) {
                  val isQr = !trimmed.replace(Regex("[\\s-]"), "").matches(Regex("^\\d{8,14}$"))
                  onCodeDetected(trimmed, isQr)
                }
              },
              enabled = manualCode.isNotBlank() && lookupState !is BarcodeLookupState.Loading,
              modifier = Modifier
                .height(48.dp)
                .testTag("manual_barcode_lookup_button"),
            ) {
              Icon(Icons.Rounded.Search, contentDescription = "Lookup barcode")
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun CameraBarcodePreview(
  torchEnabled: Boolean,
  onCodeDetected: (rawValue: String, isQrCode: Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val detectedOnce = remember { AtomicBoolean(false) }
  var boundCamera by remember { mutableStateOf<Camera?>(null) }

  val scanner = remember {
    val options = BarcodeScannerOptions.Builder()
      .setBarcodeFormats(
        Barcode.FORMAT_QR_CODE,
        Barcode.FORMAT_EAN_13,
        Barcode.FORMAT_EAN_8,
        Barcode.FORMAT_UPC_A,
        Barcode.FORMAT_UPC_E,
        Barcode.FORMAT_CODE_128,
        Barcode.FORMAT_CODE_39,
        Barcode.FORMAT_DATA_MATRIX,
      )
      .build()
    BarcodeScanning.getClient(options)
  }

  val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

  LaunchedEffect(boundCamera, torchEnabled) {
    boundCamera?.cameraControl?.enableTorch(torchEnabled)
  }

  DisposableEffect(Unit) {
    onDispose {
      runCatching { scanner.close() }
      analysisExecutor.shutdown()
    }
  }

  Box(modifier = modifier.background(Color.Black)) {
    AndroidView(
      factory = { ctx ->
        val previewView = PreviewView(ctx).apply {
          implementationMode = PreviewView.ImplementationMode.COMPATIBLE
          scaleType = PreviewView.ScaleType.FILL_CENTER
        }
        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
        cameraProviderFuture.addListener(
          {
            runCatching {
              val cameraProvider = cameraProviderFuture.get()
              val preview = Preview.Builder().build().also {
                it.surfaceProvider = previewView.surfaceProvider
              }
              val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

              analysis.setAnalyzer(analysisExecutor) { imageProxy ->
                val mediaImage = imageProxy.image
                if (mediaImage != null && !detectedOnce.get()) {
                  val input = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                  scanner.process(input)
                    .addOnSuccessListener { barcodes ->
                      val match = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                      if (match != null && detectedOnce.compareAndSet(false, true)) {
                        val value = match.rawValue.orEmpty()
                        val isQr = match.format == Barcode.FORMAT_QR_CODE
                        onCodeDetected(value, isQr)
                      }
                    }
                    .addOnFailureListener { err ->
                      Log.w("BarcodeScanner", "ML Kit frame scan failed", err)
                    }
                    .addOnCompleteListener {
                      imageProxy.close()
                    }
                } else {
                  imageProxy.close()
                }
              }

              cameraProvider.unbindAll()
              boundCamera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                CameraSelector.DEFAULT_BACK_CAMERA,
                preview,
                analysis,
              )
            }.onFailure { err ->
              Log.e("BarcodeScanner", "Unable to start CameraX preview", err)
            }
          },
          ContextCompat.getMainExecutor(ctx),
        )
        previewView
      },
      modifier = Modifier.fillMaxSize(),
    )

    // Clean targeting reticle
    Box(
      modifier = Modifier
        .align(Alignment.Center)
        .size(width = 230.dp, height = 140.dp)
        .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(16.dp)),
    )
    Surface(
      color = Color.Black.copy(alpha = 0.58f),
      shape = RoundedCornerShape(12.dp),
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .padding(bottom = 12.dp),
    ) {
      Text(
        text = "Align barcode or QR code inside frame",
        color = Color.White,
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      )
    }
  }
}
