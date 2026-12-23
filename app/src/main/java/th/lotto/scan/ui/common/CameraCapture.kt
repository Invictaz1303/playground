package th.lotto.scan.ui.common

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import th.lotto.scan.R
import th.lotto.scan.ocr.BitmapLoader

/**
 * SHARED CONTRACT - signature is final.
 *
 * Camera viewfinder (CameraX preview in a PreviewView via AndroidView, driven by a LifecycleCameraController)
 * with a shutter button, a torch toggle and, when [showGalleryButton] is true, a gallery button
 * (ActivityResultContracts.PickVisualMedia, images only).
 *
 *  - Requests the CAMERA permission itself the first time it is shown. When denied it shows a Thai rationale
 *    with buttons to ask again / open the app settings; the gallery button keeps working without the permission.
 *  - [onImageCaptured] is called on the main thread with an UPRIGHT bitmap (sensor / EXIF rotation already
 *    applied, cropped to what the viewfinder showed), ARGB_8888, longest side at most
 *    [BitmapLoader.DEFAULT_MAX_DIMENSION] px, for both the camera and the gallery path. The caller owns the bitmap.
 *  - [onError] receives camera-binding, capture or decoding failures; the composable stays usable and also
 *    shows a short Thai message itself.
 *  - [hint] is an optional short Thai instruction drawn over the preview.
 *  - Shows the privacy note R.string.privacy_photo. Photos stay in memory on the device; nothing is uploaded
 *    or written to storage.
 *  - Unbinds the camera when it leaves composition.
 *
 * The composable fills the size given by [modifier].
 */
@Composable
fun CameraCapture(
    onImageCaptured: (Bitmap) -> Unit,
    modifier: Modifier = Modifier,
    onError: (Throwable) -> Unit = {},
    showGalleryButton: Boolean = true,
    hint: String? = null,
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    @Suppress("DEPRECATION")
    val lifecycleOwner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val currentOnImageCaptured by rememberUpdatedState(onImageCaptured)
    val currentOnError by rememberUpdatedState(onError)

    val hasCamera = remember {
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)
    }
    val hasFlash = remember {
        appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH)
    }

    var hasPermission by remember { mutableStateOf(isCameraGranted(appContext)) }
    var permissionDenied by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var decoding by remember { mutableStateOf(false) }
    var torchOn by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    val disposed = remember { AtomicBoolean(false) }
    val mainHandler = remember { Handler(Looper.getMainLooper()) }
    val captureExecutor: ExecutorService = remember { Executors.newSingleThreadExecutor() }

    val controller = remember {
        LifecycleCameraController(appContext).apply {
            setEnabledUseCases(CameraController.IMAGE_CAPTURE)
            imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        permissionDenied = !granted
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri != null) {
            decoding = true
            problem = null
            scope.launch {
                val bitmap = withContext(Dispatchers.IO) { BitmapLoader.fromUri(appContext, uri) }
                decoding = false
                if (bitmap != null) {
                    currentOnImageCaptured(bitmap)
                } else {
                    problem = CameraStrings.ERROR_GALLERY
                    currentOnError(IOException("Cannot decode the picked image"))
                }
            }
        }
    }

    // Ask once when the viewfinder is first shown.
    LaunchedEffect(Unit) {
        if (hasCamera && !hasPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Pick up a permission granted in the system settings, and forget the torch when the camera is released.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    val granted = isCameraGranted(appContext)
                    if (granted) permissionDenied = false
                    hasPermission = granted
                }
                Lifecycle.Event.ON_STOP -> {
                    torchOn = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val showPreview = hasCamera && hasPermission

    // Bind while visible and permitted; always unbind when leaving composition.
    DisposableEffect(showPreview, lifecycleOwner) {
        if (showPreview) {
            try {
                controller.bindToLifecycle(lifecycleOwner)
            } catch (e: Exception) {
                problem = CameraStrings.ERROR_CAMERA
                currentOnError(e)
            }
        }
        onDispose {
            try {
                controller.unbind()
            } catch (e: Exception) {
                // Already released.
            }
            torchOn = false
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            disposed.set(true)
            captureExecutor.shutdown()
        }
    }

    fun takePicture() {
        if (capturing || !showPreview) return
        capturing = true
        problem = null
        val callback = object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                // Runs on captureExecutor: decode off the main thread.
                val bitmap: Bitmap? = try {
                    imageProxyToUprightBitmap(image)
                } catch (e: Throwable) {
                    null
                } finally {
                    image.close()
                }
                mainHandler.post {
                    capturing = false
                    if (disposed.get()) {
                        bitmap?.recycle()
                    } else if (bitmap != null) {
                        currentOnImageCaptured(bitmap)
                    } else {
                        problem = CameraStrings.ERROR_CAPTURE
                        currentOnError(IOException("Cannot decode the captured image"))
                    }
                }
            }

            override fun onError(exception: ImageCaptureException) {
                mainHandler.post {
                    capturing = false
                    if (!disposed.get()) {
                        problem = CameraStrings.ERROR_CAPTURE
                        currentOnError(exception)
                    }
                }
            }
        }
        try {
            controller.takePicture(captureExecutor, callback)
        } catch (e: Exception) {
            capturing = false
            problem = CameraStrings.ERROR_CAPTURE
            currentOnError(e)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black),
    ) {
        if (showPreview) {
            AndroidView(
                factory = { viewContext ->
                    PreviewView(viewContext).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                },
                modifier = Modifier.fillMaxSize(),
                update = { view ->
                    if (view.controller !== controller) view.controller = controller
                },
            )
        } else {
            PermissionPanel(
                hasCamera = hasCamera,
                denied = permissionDenied,
                showGalleryHint = showGalleryButton,
                onRequest = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = { openAppSettings(context) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = 150.dp),
            )
        }

        if (hint != null && showPreview) {
            Text(
                text = hint,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Color.Black.copy(alpha = 0.55f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val message = problem
            if (message != null) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = WarningYellow,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(6.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Left slot: gallery
                Box(modifier = Modifier.width(SIDE_SLOT_WIDTH), contentAlignment = Alignment.Center) {
                    if (showGalleryButton) {
                        PillButton(
                            label = CameraStrings.GALLERY,
                            enabled = !decoding && !capturing,
                            highlighted = false,
                            onClick = {
                                try {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest.Builder()
                                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            .build(),
                                    )
                                } catch (e: Exception) {
                                    problem = CameraStrings.ERROR_GALLERY
                                    currentOnError(e)
                                }
                            },
                        ) {
                            if (decoding) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.ic_gallery),
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                }

                // Centre: shutter
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(if (showPreview) Color.White else Color.White.copy(alpha = 0.3f))
                        .clickable(
                            enabled = showPreview && !capturing && !decoding,
                            onClickLabel = CameraStrings.SHUTTER,
                            role = Role.Button,
                            onClick = { takePicture() },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (capturing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = Color.Black,
                            strokeWidth = 3.dp,
                        )
                    } else {
                        Icon(
                            painter = painterResource(R.drawable.ic_camera),
                            contentDescription = CameraStrings.SHUTTER,
                            tint = Color.Black,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                // Right slot: torch
                Box(modifier = Modifier.width(SIDE_SLOT_WIDTH), contentAlignment = Alignment.Center) {
                    if (hasFlash && showPreview) {
                        PillButton(
                            label = if (torchOn) CameraStrings.TORCH_ON else CameraStrings.TORCH_OFF,
                            enabled = true,
                            highlighted = torchOn,
                            onClick = {
                                val next = !torchOn
                                try {
                                    controller.enableTorch(next)
                                    torchOn = next
                                } catch (e: Exception) {
                                    currentOnError(e)
                                }
                            },
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.privacy_photo),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val SIDE_SLOT_WIDTH = 112.dp
private val WarningYellow = Color(0xFFFFE082)
private val TorchGold = Color(0xFFF2B705)

@Composable
private fun PillButton(
    label: String,
    enabled: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    val contentColor = if (highlighted) Color.Black else Color.White
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (highlighted) TorchGold else Color.White.copy(alpha = 0.22f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (leading != null) {
            leading()
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor,
            maxLines = 1,
        )
    }
}

@Composable
private fun PermissionPanel(
    hasCamera: Boolean,
    denied: Boolean,
    showGalleryHint: Boolean,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_camera),
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = when {
                !hasCamera -> CameraStrings.NO_CAMERA
                denied -> CameraStrings.PERMISSION_DENIED
                else -> CameraStrings.PERMISSION_RATIONALE
            },
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        if (showGalleryHint) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = CameraStrings.GALLERY_ALTERNATIVE,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
        }
        if (hasCamera) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onRequest) {
                Text(text = CameraStrings.PERMISSION_GRANT)
            }
            if (denied) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(onClick = onOpenSettings) {
                    Text(text = CameraStrings.OPEN_SETTINGS, color = Color.White)
                }
            }
        }
    }
}

private fun isCameraGranted(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

private fun openAppSettings(context: Context) {
    try {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    } catch (e: Exception) {
        // No settings activity on this device: the "ask again" button remains.
    }
}

/**
 * Turns a captured frame into an upright bitmap limited to [BitmapLoader.DEFAULT_MAX_DIMENSION].
 * JPEG frames are decoded subsampled (low memory) and cropped to the viewfinder's crop rect;
 * other formats go through ImageProxy.toBitmap(). Does not close [image].
 */
private fun imageProxyToUprightBitmap(image: ImageProxy): Bitmap? {
    val rotation = image.imageInfo.rotationDegrees
    if (image.format == ImageFormat.JPEG && image.planes.isNotEmpty()) {
        val buffer = image.planes[0].buffer
        buffer.rewind()
        val bytes = ByteArray(buffer.remaining())
        buffer.get(bytes)
        return BitmapLoader.fromJpegBytes(
            bytes = bytes,
            rotationDegrees = rotation,
            crop = image.cropRect,
        )
    }
    return BitmapLoader.normalize(image.toBitmap(), rotation)
}
