package com.example.receipttax.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.receipttax.OcrNotice
import com.example.receipttax.ReceiptViewModel
import com.example.receipttax.data.Category
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

@Composable
fun CameraScreen(vm: ReceiptViewModel, onBack: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) launcher.launch(Manifest.permission.CAMERA) }

    if (!granted) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("レシートの撮影にはカメラの許可が必要です。", fontSize = 16.sp)
            Spacer(Modifier.height(24.dp))
            Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) { Text("カメラを許可する") }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onBack) { Text("ホームへ戻る") }
        }
        return
    }

    val settings = vm.settings.data
    val categories = Category.entries
    var categoryIndex by rememberSaveable {
        mutableIntStateOf(
            if (settings.startCategory == "LAST") categories.indexOf(Category.fromName(settings.lastCategory))
            else categories.indexOf(Category.fromName(settings.startCategory)),
        )
    }
    val category = categories[categoryIndex]
    LaunchedEffect(category) { vm.settings.update { it.copy(lastCategory = category.name) } }
    var shots by rememberSaveable { mutableIntStateOf(0) }

    val frameColor by animateColorAsState(settings.colorOf(category), tween(250), label = "frame")

    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val flash = remember { Animatable(0f) }
    val shutterScale = remember { Animatable(1f) }
    var badgeVisible by remember { mutableStateOf(false) }
    LaunchedEffect(shots) {
        if (shots > 0) {
            badgeVisible = true
            delay(900)
            badgeVisible = false
        }
    }

    // 読み取りが終わった順に、金額をポップアップで見せる（連続撮影中でも確認できる）
    val notices = remember { mutableStateListOf<OcrNotice>() }
    LaunchedEffect(Unit) {
        vm.notices.collect { n ->
            notices.add(n)
            if (notices.size > 3) notices.removeAt(0)
            launch {
                delay(4000)
                notices.remove(n)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val imageCapture = remember {
        ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY).build()
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    LaunchedEffect(lifecycleOwner) {
        val provider = awaitCameraProvider(context)
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        provider.unbindAll()
        camera = provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, imageCapture)
    }

    fun shoot() {
        val file = vm.newImageFile()
        val shotCategory = category // 撮影した瞬間の分類を記録する
        // 押した瞬間に演出（フラッシュ・ボタンの弾み・振動）
        scope.launch {
            shutterScale.animateTo(0.86f, tween(70))
            shutterScale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
        if (settings.flashEffect) {
            scope.launch {
                flash.snapTo(0.8f)
                flash.animateTo(0f, tween(320))
            }
        }
        if (settings.haptic) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        imageCapture.takePicture(
            ImageCapture.OutputFileOptions.Builder(file).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    shots++
                    vm.onCaptured(file, shotCategory)
                }

                override fun onError(exception: ImageCaptureException) {
                    Toast.makeText(context, "撮影に失敗しました", Toast.LENGTH_SHORT).show()
                }
            },
        )
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("‹ ホーム", fontSize = 15.sp) }
            Spacer(Modifier.weight(1f))
        }

        // 分類（タップでも切り替えられる）
        Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        ) {
            categories.forEachIndexed { i, c ->
                ModePill(
                    label = settings.labelOf(c),
                    color = settings.colorOf(c),
                    selected = i == categoryIndex,
                    onClick = { categoryIndex = i },
                )
            }
        }

        // 分類ごとに色が変わる枠。左右スワイプでも切り替えられる
        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
                .border(BorderStroke(8.dp, frameColor), RoundedCornerShape(32.dp))
                .padding(8.dp)
                .clip(RoundedCornerShape(24.dp)),
        ) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

            Box(
                Modifier.fillMaxSize().pointerInput(camera) {
                    // タップした場所にピントを合わせる（小さい文字を読み取りやすくする）
                    detectTapGestures { offset ->
                        camera?.let { cam ->
                            val point = previewView.meteringPointFactory.createPoint(offset.x, offset.y)
                            cam.cameraControl.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                        }
                    }
                }.pointerInput(Unit) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            if (abs(total) > 100f) categoryIndex = (categoryIndex + 1) % categories.size
                        },
                        onDragCancel = { total = 0f },
                        onHorizontalDrag = { _, delta -> total += delta },
                    )
                },
            )

            Text(
                "◀ スワイプで分類切替 ・ タップでピント合わせ ▶",
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
                    .background(Color(0x66000000), RoundedCornerShape(50))
                    .padding(horizontal = 14.dp, vertical = 6.dp),
            )

            // 撮影した瞬間の白い閃光
            Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value)))

            // 「撮影しました」の表示
            Column(
                Modifier.align(Alignment.TopCenter).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                notices.forEach { n -> NoticeCard(n, settings.colorOf(n.category)) }
            }

            ShotBadge(visible = badgeVisible, count = shots, color = frameColor, modifier = Modifier.align(Alignment.Center))
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                Text(
                    "今回 ${shots} 枚",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                Modifier
                    .size(84.dp)
                    .scale(shutterScale.value)
                    .border(4.dp, frameColor, CircleShape)
                    .padding(8.dp)
                    .clip(CircleShape)
                    .background(frameColor)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { shoot() },
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                OutlinedButton(onClick = onFinish, shape = RoundedCornerShape(50)) { Text("終了", fontSize = 15.sp) }
            }
        }
    }
}

/** 読み取り結果（店名と金額）の小さなポップアップ。金額に自信がないときは赤で知らせる。 */
@Composable
private fun NoticeCard(n: OcrNotice, color: Color) {
    val red = Color(0xFFD32F2F)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.95f),
        shadowElevation = 4.dp,
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(10.dp).background(color, CircleShape))
            Text(
                n.store.ifBlank { "店名なし" },
                color = Color(0xFF1B2433),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = 10.dp),
            )
            Text(
                n.amount?.let { String.format(java.util.Locale.JAPAN, "¥%,d", it) } ?: "金額を確認",
                color = if (n.amountLow) red else Color(0xFF1B2433),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            if (n.amountLow && n.amount != null) {
                Text("要確認", color = red, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** 撮影したときに一瞬だけ出る「✓ N 枚目」の表示。 */
@Composable
private fun ShotBadge(visible: Boolean, count: Int, color: Color, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.6f, animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy)),
        exit = fadeOut(tween(300)),
    ) {
        Text(
            "✓  $count 枚目",
            color = Color.White,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .background(color.copy(alpha = 0.92f), RoundedCornerShape(50))
                .padding(horizontal = 24.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun ModePill(label: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        fontSize = 15.sp,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        color = if (selected) Color(0xFF1B2433) else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) color else MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    )
}

private suspend fun awaitCameraProvider(context: Context): ProcessCameraProvider =
    suspendCancellableCoroutine { cont ->
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ cont.resume(future.get()) }, ContextCompat.getMainExecutor(context))
    }
