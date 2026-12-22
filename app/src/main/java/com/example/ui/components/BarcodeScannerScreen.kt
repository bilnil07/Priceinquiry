package com.example.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.mlkit.vision.MlKitAnalyzer
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.model.ProductItem
import com.example.data.model.StaffRole
import com.example.data.model.WorkspaceSettings
import com.example.ui.screens.formatCurrency
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalTierColors
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import java.util.concurrent.Executors

/**
 * Full-screen CameraX + ML Kit Barcode/QR Scanner overlay.
 *
 * Supports two modes:
 * 1. Price Inquiry Lookup mode (`captureOnly == false`): displays live multi-tier pricing
 *    (Price 1 / Price 2 / Price 3) for matched products, Search, and Create.
 * 2. Capture-only mode (`captureOnly == true`): returns the first scanned barcode via
 *    `onBarcodeCaptured` and closes (used by the Product Editor barcode field).
 */
@Composable
fun BarcodeScannerDialog(
    products: List<ProductItem>,
    role: StaffRole,
    settings: WorkspaceSettings,
    showAdminUnitCost: Boolean = false,
    captureOnly: Boolean = false,
    onBarcodeScanned: (code: String, matchedProduct: ProductItem?) -> Unit = { _, _ -> },
    onApplyToSearch: (String) -> Unit = {},
    onCreateProductWithBarcode: ((String) -> Unit)? = null,
    onOpenUnfoundLogDetails: ((String) -> Unit)? = null,
    onBarcodeCaptured: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
    }

    // Re-check permission if the user returns from system settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Prompt automatically on first open if not granted yet
    LaunchedEffect(Unit) {
        if (!hasCameraPermission && !permissionRequested) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var lockedCode by remember { mutableStateOf<String?>(null) }
    var manualInput by remember { mutableStateOf("") }
    var torchEnabled by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val matchedProduct = remember(lockedCode, products) {
        lockedCode?.let { findProductByScannedCode(products, it) }
    }

    LaunchedEffect(lockedCode) {
        val code = lockedCode
        if (!captureOnly && !code.isNullOrBlank()) {
            onBarcodeScanned(code, findProductByScannedCode(products, code))
        }
    }

    val allowedLevels = remember(role, settings.cashierAllowedLevels) {
        listOf(1, 2, 3).filter { settings.isLevelAllowedForRole(it, role) }.ifEmpty { listOf(1) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            securePolicy = if (role.blockScreenshots) SecureFlagPolicy.SecureOn else SecureFlagPolicy.Inherit,
        ),
    ) {
        BackHandler { onDismiss() }

        Surface(
            color = Color(0xFF060A12),
            modifier = Modifier
                .fillMaxSize()
                .testTag("barcode_scanner_dialog"),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (hasCameraPermission && cameraError == null) {
                    CameraBarcodePreview(
                        isScanningActive = lockedCode == null,
                        torchEnabled = torchEnabled,
                        onBarcodeDetected = { raw ->
                            val clean = raw.trim()
                            if (clean.isNotEmpty()) {
                                if (captureOnly) {
                                    onBarcodeCaptured(clean)
                                    onDismiss()
                                } else if (lockedCode == null) {
                                    lockedCode = clean
                                    manualInput = clean
                                }
                            }
                        },
                        onCameraError = { err -> cameraError = err },
                    )
                    ScannerReticleOverlay(isLocked = lockedCode != null)
                } else {
                    CameraPermissionOrErrorView(
                        hasPermission = hasCameraPermission,
                        permissionRequested = permissionRequested,
                        cameraError = cameraError,
                        onRequestPermission = {
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        onOpenSettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            )
                            context.startActivity(intent)
                        },
                    )
                }

                // Top control bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color(0x99060A12))
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCodeScanner,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.scanner_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = stringResource(R.string.scanner_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (hasCameraPermission && cameraError == null) {
                            IconButton(
                                onClick = { torchEnabled = !torchEnabled },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("scanner_torch_button"),
                            ) {
                                Surface(
                                    color = if (torchEnabled) MaterialTheme.colorScheme.primary else Color(0x66000000),
                                    shape = CircleShape,
                                ) {
                                    Icon(
                                        imageVector = if (torchEnabled) Icons.Filled.FlashlightOff else Icons.Filled.FlashlightOn,
                                        contentDescription = stringResource(
                                            if (torchEnabled) R.string.scanner_torch_off else R.string.scanner_torch_on
                                        ),
                                        tint = Color.White,
                                        modifier = Modifier.padding(8.dp),
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("scanner_close_button"),
                        ) {
                            Surface(
                                color = Color(0x66000000),
                                shape = CircleShape,
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.scanner_close),
                                    tint = Color.White,
                                    modifier = Modifier.padding(8.dp),
                                )
                            }
                        }
                    }
                }

                // Bottom panel: matched product pricing, not-found prompt, or manual lookup
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(16.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(modifier = Modifier.widthIn(max = 560.dp)) {
                        val activeCode = lockedCode
                        if (!captureOnly && activeCode != null) {
                            if (matchedProduct != null) {
                                ScannedProductPriceCard(
                                    product = matchedProduct,
                                    scannedCode = activeCode,
                                    role = role,
                                    settings = settings,
                                    allowedLevels = allowedLevels,
                                    showAdminUnitCost = showAdminUnitCost,
                                    onViewInInquiry = {
                                        onApplyToSearch(matchedProduct.barcode.ifBlank { matchedProduct.sku })
                                        onDismiss()
                                    },
                                    onScanAgain = {
                                        lockedCode = null
                                        manualInput = ""
                                    },
                                )
                            } else {
                                ScannedNotFoundCard(
                                    scannedCode = activeCode,
                                    canCreateProduct = role.canManageCatalog && onCreateProductWithBarcode != null,
                                    onInputUnfoundDetails = onOpenUnfoundLogDetails?.let { handler ->
                                        {
                                            handler(activeCode)
                                            onDismiss()
                                        }
                                    },
                                    onSearchCatalog = {
                                        onApplyToSearch(activeCode)
                                        onDismiss()
                                    },
                                    onCreateProduct = {
                                        onCreateProductWithBarcode?.invoke(activeCode)
                                        onDismiss()
                                    },
                                    onScanAgain = {
                                        lockedCode = null
                                        manualInput = ""
                                    },
                                )
                            }
                        } else {
                            ManualBarcodeBar(
                                value = manualInput,
                                onValueChange = { manualInput = it },
                                captureOnly = captureOnly,
                                onSubmit = {
                                    val trimmed = manualInput.trim()
                                    if (trimmed.isNotEmpty()) {
                                        if (captureOnly) {
                                            onBarcodeCaptured(trimmed)
                                            onDismiss()
                                        } else {
                                            lockedCode = trimmed
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CameraBarcodePreview(
    isScanningActive: Boolean,
    torchEnabled: Boolean,
    onBarcodeDetected: (String) -> Unit,
    onCameraError: (String) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val cameraController = remember(context) {
        LifecycleCameraController(context).apply {
            setEnabledUseCases(CameraController.IMAGE_ANALYSIS)
            cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
        }
    }

    val barcodeScanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }

    LaunchedEffect(torchEnabled) {
        try {
            cameraController.enableTorch(torchEnabled)
        } catch (_: Throwable) {
            // Ignore if device has no flash unit
        }
    }

    DisposableEffect(cameraController, barcodeScanner, isScanningActive) {
        if (isScanningActive) {
            val analyzer = MlKitAnalyzer(
                listOf(barcodeScanner),
                ImageAnalysis.COORDINATE_SYSTEM_ORIGINAL,
                mainExecutor,
            ) { result ->
                val barcodes = result.getValue(barcodeScanner)
                val firstCode = barcodes
                    ?.firstOrNull { !it.rawValue.isNullOrBlank() }
                    ?.rawValue
                if (!firstCode.isNullOrBlank()) {
                    onBarcodeDetected(firstCode)
                }
            }
            cameraController.setImageAnalysisAnalyzer(analyzerExecutor, analyzer)
        } else {
            cameraController.clearImageAnalysisAnalyzer()
        }

        onDispose {
            cameraController.clearImageAnalysisAnalyzer()
        }
    }

    DisposableEffect(cameraController, lifecycleOwner) {
        try {
            cameraController.bindToLifecycle(lifecycleOwner)
        } catch (t: Throwable) {
            onCameraError(t.localizedMessage ?: "Camera unavailable on this device.")
        }
        onDispose {
            cameraController.unbind()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            barcodeScanner.close()
            analyzerExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                controller = cameraController
            }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun ScannerReticleOverlay(isLocked: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "scanner_line")
    val lineProgress by infiniteTransition.animateFloat(
        initialValue = 0.08f,
        targetValue = 0.92f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "scan_line_y",
    )

    val frameColor = if (isLocked) Color(0xFF10B981) else Color(0xFF34D399)

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
    ) {
        val boxWidth = (size.width * 0.78f).coerceAtMost(360.dp.toPx())
        val boxHeight = (boxWidth * 0.62f).coerceAtMost(size.height * 0.36f)
        val left = (size.width - boxWidth) / 2f
        val top = (size.height - boxHeight) * 0.42f
        val cornerRadius = 20.dp.toPx()

        // Dimmed outer scrim
        drawRect(color = Color(0x8804070D))

        // Clear viewfinder cutout
        drawRoundRect(
            color = Color.Transparent,
            topLeft = Offset(left, top),
            size = Size(boxWidth, boxHeight),
            cornerRadius = CornerRadius(cornerRadius, cornerRadius),
            blendMode = BlendMode.Clear,
        )

        // Corner brackets
        val bracketLen = 28.dp.toPx()
        val strokeW = 4.dp.toPx()

        // Top-left
        drawLine(frameColor, Offset(left, top + bracketLen), Offset(left, top + 6.dp.toPx()), strokeW, StrokeCap.Round)
        drawLine(frameColor, Offset(left + 6.dp.toPx(), top), Offset(left + bracketLen, top), strokeW, StrokeCap.Round)
        // Top-right
        drawLine(frameColor, Offset(left + boxWidth - bracketLen, top), Offset(left + boxWidth - 6.dp.toPx(), top), strokeW, StrokeCap.Round)
        drawLine(frameColor, Offset(left + boxWidth, top + 6.dp.toPx()), Offset(left + boxWidth, top + bracketLen), strokeW, StrokeCap.Round)
        // Bottom-left
        drawLine(frameColor, Offset(left, top + boxHeight - bracketLen), Offset(left, top + boxHeight - 6.dp.toPx()), strokeW, StrokeCap.Round)
        drawLine(frameColor, Offset(left + 6.dp.toPx(), top + boxHeight), Offset(left + bracketLen, top + boxHeight), strokeW, StrokeCap.Round)
        // Bottom-right
        drawLine(frameColor, Offset(left + boxWidth - bracketLen, top + boxHeight), Offset(left + boxWidth - 6.dp.toPx(), top + boxHeight), strokeW, StrokeCap.Round)
        drawLine(frameColor, Offset(left + boxWidth, top + boxHeight - bracketLen), Offset(left + boxWidth, top + boxHeight - 6.dp.toPx()), strokeW, StrokeCap.Round)

        if (!isLocked) {
            val scanY = top + (boxHeight * lineProgress)
            drawLine(
                color = frameColor.copy(alpha = 0.85f),
                start = Offset(left + 16.dp.toPx(), scanY),
                end = Offset(left + boxWidth - 16.dp.toPx(), scanY),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun CameraPermissionOrErrorView(
    hasPermission: Boolean,
    permissionRequested: Boolean,
    cameraError: String?,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            modifier = Modifier.widthIn(max = 420.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(60.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.CameraAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }

                Text(
                    text = if (cameraError != null) {
                        "Camera Preview Unavailable"
                    } else {
                        stringResource(R.string.camera_permission_title)
                    },
                    style = MaterialTheme.typography.titleLarge,
                )

                Text(
                    text = when {
                        cameraError != null -> "$cameraError You can still enter a barcode or SKU manually below."
                        !hasPermission && permissionRequested -> stringResource(R.string.camera_permission_denied_note)
                        else -> stringResource(R.string.camera_permission_rationale)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (!hasPermission) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onRequestPermission,
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .testTag("scanner_grant_permission_button"),
                        ) {
                            Text(stringResource(R.string.camera_permission_grant))
                        }
                        if (permissionRequested) {
                            OutlinedButton(
                                onClick = onOpenSettings,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize(),
                            ) {
                                Text(stringResource(R.string.camera_open_settings))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManualBarcodeBar(
    value: String,
    onValueChange: (String) -> Unit,
    captureOnly: Boolean,
    onSubmit: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
        border = BorderStroke(1.dp, LocalTierColors.current.cardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                placeholder = { Text(stringResource(R.string.scanner_manual_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                colors = OutlinedTextFieldDefaults.colors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("scanner_manual_input"),
            )
            Button(
                onClick = onSubmit,
                enabled = value.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("scanner_manual_lookup_button"),
            ) {
                Text(if (captureOnly) "Use" else stringResource(R.string.scanner_manual_lookup))
            }
        }
    }
}

@Composable
private fun ScannedProductPriceCard(
    product: ProductItem,
    scannedCode: String,
    role: StaffRole,
    settings: WorkspaceSettings,
    allowedLevels: List<Int>,
    showAdminUnitCost: Boolean,
    onViewInInquiry: () -> Unit,
    onScanAgain: () -> Unit,
) {
    val tierColors = LocalTierColors.current
    val displayBarcode = product.barcode.ifBlank { scannedCode }
    val displayCategory = product.category.ifBlank { "General" }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tierColors.price1Accent.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanner_result_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.QrCode2,
                                contentDescription = "Barcode",
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = displayBarcode,
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp),
                    ) {
                        Text(
                            text = displayCategory,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            // Tier price breakdown (Price 1 / Price 2 / Price 3)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                allowedLevels.forEach { level ->
                    val (bg, fg) = when (level) {
                        1 -> tierColors.price1Container to tierColors.onPrice1Container
                        2 -> tierColors.price2Container to tierColors.onPrice2Container
                        else -> tierColors.price3Container to tierColors.onPrice3Container
                    }
                    Surface(
                        color = bg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = settings.labelForLevel(level),
                                style = MaterialTheme.typography.bodySmall,
                                color = fg.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = formatCurrency(product.priceForLevel(level), settings.currencySymbol),
                                fontFamily = JetBrainsMono,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium,
                                color = fg,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            if (role.canViewUnitCost && showAdminUnitCost) {
                val formattedCost = product.netCost?.let {
                    formatCurrency(it, settings.currencySymbol)
                } ?: stringResource(R.string.unit_cost_not_set)
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scanner_result_unit_cost"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.unit_cost_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = formattedCost,
                            fontFamily = JetBrainsMono,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onViewInInquiry,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("scanner_view_item_button"),
                ) {
                    Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("View Item")
                }
                OutlinedButton(
                    onClick = onScanAgain,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("scanner_scan_again_button"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.scanner_scan_again))
                }
            }
        }
    }
}

@Composable
private fun ScannedNotFoundCard(
    scannedCode: String,
    canCreateProduct: Boolean,
    onInputUnfoundDetails: (() -> Unit)?,
    onSearchCatalog: () -> Unit,
    onCreateProduct: () -> Unit,
    onScanAgain: () -> Unit,
) {
    val tierColors = LocalTierColors.current
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, tierColors.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("scanner_not_found_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.scanner_not_found_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    color = tierColors.price3Container,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Text(
                        text = "Logged",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = tierColors.onPrice3Container,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(8.dp),
            ) {
                Text(
                    text = scannedCode,
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Text(
                text = "${stringResource(R.string.scanner_not_found_desc)} ${stringResource(R.string.scanner_logged_unfound)}.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (onInputUnfoundDetails != null) {
                Button(
                    onClick = onInputUnfoundDetails,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("scanner_input_details_button"),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.scanner_input_details))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (canCreateProduct) {
                    OutlinedButton(
                        onClick = onCreateProduct,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .testTag("scanner_create_product_button"),
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.scanner_create_product))
                    }
                } else {
                    OutlinedButton(
                        onClick = onSearchCatalog,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize(),
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.scanner_apply_search))
                    }
                }

                OutlinedButton(
                    onClick = onScanAgain,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("scanner_scan_again_button"),
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.scanner_scan_again))
                }
            }

            if (canCreateProduct) {
                TextButton(
                    onClick = onSearchCatalog,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.scanner_apply_search))
                }
            }
        }
    }
}

internal fun findProductByScannedCode(
    products: List<ProductItem>,
    rawCode: String,
): ProductItem? {
    val clean = rawCode.trim()
    if (clean.isEmpty()) return null

    // 1. Exact barcode match (case-insensitive)
    products.firstOrNull { it.barcode.trim().equals(clean, ignoreCase = true) }?.let { return it }

    // 2. Exact SKU match (case-insensitive)
    products.firstOrNull { it.sku.trim().equals(clean, ignoreCase = true) }?.let { return it }

    // 3. Exact Mother Code match (case-insensitive)
    products.firstOrNull { item ->
        item.motherCodes.any { it.trim().equals(clean, ignoreCase = true) }
    }?.let { return it }

    // 4. UPC-A / EAN-13 leading-zero tolerance for numeric barcodes & mother codes
    if (clean.all { it.isDigit() }) {
        val stripped = clean.trimStart('0')
        if (stripped.isNotEmpty()) {
            products.firstOrNull { item ->
                val b = item.barcode.trim()
                val barcodeMatch = b.isNotEmpty() && b.all { it.isDigit() } && b.trimStart('0') == stripped
                val motherMatch = item.motherCodes.any { mc ->
                    val m = mc.trim()
                    m.isNotEmpty() && m.all { it.isDigit() } && m.trimStart('0') == stripped
                }
                barcodeMatch || motherMatch
            }?.let { return it }
        }
    }
    return null
}
