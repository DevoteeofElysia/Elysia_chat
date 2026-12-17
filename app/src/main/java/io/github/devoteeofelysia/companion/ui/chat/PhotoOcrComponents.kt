package io.github.devoteeofelysia.companion.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import io.github.devoteeofelysia.companion.campus.OcrPhotoResult
import io.github.devoteeofelysia.companion.campus.ParsedOcrMessage
import io.github.devoteeofelysia.companion.campus.PhotoOcrHelper
import io.github.devoteeofelysia.companion.ui.theme.ElysiaGradientPillButton
import io.github.devoteeofelysia.companion.ui.theme.LocalElysiaPalette
import kotlinx.coroutines.launch

/**
 * 拍题 / 拍板书离线 OCR 弹层：支持现场拍照或从相册选图，自动识别文字后可核对微调再发给爱莉讲解。
 */
@Composable
fun PhotoOcrDialog(
    onSend: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val palette = LocalElysiaPalette.current
    val scope = rememberCoroutineScope()

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var recognizing by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<OcrPhotoResult?>(null) }
    var editedText by remember { mutableStateOf("") }
    var instruction by remember { mutableStateOf("爱莉，帮我一步步讲透这道题，并总结核心公式和易错点♪") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun processImage(uri: Uri) {
        recognizing = true
        errorMsg = null
        scope.launch {
            runCatching { PhotoOcrHelper.saveAndRecognize(context, uri) }
                .onSuccess { res ->
                    ocrResult = res
                    editedText = res.recognizedText.ifBlank { "（未自动识别到清晰文字，可以在这里手动补充题干哦♪）" }
                    recognizing = false
                }
                .onFailure { err ->
                    errorMsg = "识图失败：${err.message ?: "请换一张清晰点的照片"}"
                    recognizing = false
                }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        val uri = pendingCameraUri
        if (ok && uri != null) {
            processImage(uri)
        }
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (_, uri) = PhotoOcrHelper.createCameraOutputUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            errorMsg = "未授予相机权限，你也可以直接从相册选图哦♪"
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            processImage(uri)
        }
    }

    fun launchCamera() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (_, uri) = PhotoOcrHelper.createCameraOutputUri(context)
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        } else {
            cameraPermLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, palette.cardBorder),
            shadowElevation = 12.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "📷 拍题 / 拍板书识图问爱莉 ♪",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "内置离线中文 OCR，拍完直接提取题干发给爱莉讲解，回答可一键收进复习卡。",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.subtitleColor,
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !recognizing) { launchCamera() },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.pillPinkBg,
                        border = BorderStroke(1.dp, Color(0x44EB72A8)),
                    ) {
                        Text(
                            text = "📷 现场拍照",
                            modifier = Modifier.padding(vertical = 11.dp).fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.pillPinkFg,
                        )
                    }
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(enabled = !recognizing) { galleryLauncher.launch("image/*") },
                        shape = RoundedCornerShape(14.dp),
                        color = palette.pillPurpleBg,
                        border = BorderStroke(1.dp, Color(0x44A578E6)),
                    ) {
                        Text(
                            text = "🖼 从相册选图",
                            modifier = Modifier.padding(vertical = 11.dp).fillMaxWidth(),
                            textAlign = TextAlign.Center,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.pillPurpleFg,
                        )
                    }
                }

                if (recognizing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(
                        text = "正在离线提取图片里的文字与公式…♪",
                        fontSize = 12.sp,
                        color = palette.subtitleColor,
                    )
                }

                errorMsg?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }

                val res = ocrResult
                if (res != null) {
                    val bmp = remember(res.absolutePath) {
                        runCatching { BitmapFactory.decodeFile(res.absolutePath) }.getOrNull()
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "已选题目图片",
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 170.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop,
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        QuickAskPill("讲透这道题") {
                            instruction = "爱莉，帮我一步步讲透这道题，并总结核心公式和易错点♪"
                        }
                        QuickAskPill("整理板书笔记") {
                            instruction = "爱莉，帮我把这段板书整理成重点笔记和考前复习提纲♪"
                        }
                    }

                    OutlinedTextField(
                        value = editedText,
                        onValueChange = { editedText = it },
                        label = { Text("离线 OCR 识别文字（可直接微调）") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    ElysiaGradientPillButton(
                        text = "发给爱莉讲解 ♪",
                        enabled = editedText.isNotBlank() && !recognizing,
                        onClick = {
                            val msg = PhotoOcrHelper.buildUserMessage(
                                fileName = res.fileName,
                                ocrText = editedText,
                                instruction = instruction,
                            )
                            onSend(msg)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("取消") }
                }
            }
        }
    }
}

@Composable
private fun QuickAskPill(label: String, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable(onClick = onClick),
        shape = RoundedCornerShape(999.dp),
        color = Color(0x20EB76AA),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFA2346C),
        )
    }
}

/**
 * 用户拍题照片气泡（复刻 07 v2 设计：实拍照片卡片 + 离线 OCR 标签 + 可折叠核对条）。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun UserOcrPhotoBubble(
    parsed: ParsedOcrMessage,
    onLongClick: () -> Unit,
) {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    val photoFile = remember(parsed.fileName) { PhotoOcrHelper.resolvePhotoFile(context, parsed.fileName) }
    val bmp = remember(photoFile.absolutePath) {
        if (photoFile.exists()) runCatching { BitmapFactory.decodeFile(photoFile.absolutePath) }.getOrNull() else null
    }

    Surface(
        modifier = Modifier
            .widthIn(max = 276.dp)
            .clip(RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp))
            .combinedClickable(onClick = { expanded = !expanded }, onLongClick = onLongClick),
        shape = RoundedCornerShape(18.dp, 18.dp, 6.dp, 18.dp),
        color = Color(0xFF281B33),
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.88f)),
        shadowElevation = 6.dp,
    ) {
        Column {
            Box(modifier = Modifier.fillMaxWidth()) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "拍题照片",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(142.dp),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.linearGradient(listOf(Color(0xFF253835), Color(0xFF1C2C2A))))
                            .padding(14.dp),
                    ) {
                        Text(
                            text = parsed.ocrText.take(110),
                            fontSize = 12.5.sp,
                            color = Color(0xFFF3F8F2),
                            lineHeight = 18.sp,
                        )
                    }
                }
                Surface(
                    modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xCC2D1C3A),
                ) {
                    Text(
                        text = "📷 拍题识图 · 离线 OCR",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFFC6E1),
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2F1E3B))
                    .padding(horizontal = 11.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = if (expanded) "收起 OCR 识别原文" else "已提取文字 · 点此展开核对",
                    fontSize = 11.sp,
                    color = Color(0xFFF2E4F7),
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (expanded) "⌃" else "⌄",
                    fontSize = 13.sp,
                    color = Color(0xFFF6A5CD),
                    fontWeight = FontWeight.Bold,
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF3A2548))
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (parsed.instruction.isNotBlank()) {
                        Text(
                            text = parsed.instruction,
                            fontSize = 11.sp,
                            color = Color(0xFFFFC1DF),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Text(
                        text = parsed.ocrText,
                        fontSize = 11.5.sp,
                        color = Color(0xFFF7EFFA),
                        lineHeight = 17.sp,
                    )
                }
            }
        }
    }
}

/**
 * 爱莉解题手账附加卡（紧贴拍题回复下方，支持一键收进复习闪卡与换种解法追问）。
 */
@Composable
fun ElysiaStudyNoteFooter(
    saved: Boolean,
    onSaveFlashcard: () -> Unit,
    onAskAnotherWay: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .padding(start = 42.dp, top = 6.dp)
            .widthIn(max = 290.dp),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFFFFFAFDFD),
        border = BorderStroke(1.2.dp, Color(0x5CE676A8)),
        shadowElevation = 4.dp,
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.horizontalGradient(listOf(Color(0x66F7C4DE), Color(0x55DAC4F8))))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "✿ 爱莉的解题手账",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFF7B2A63),
                )
                Text(
                    text = if (saved) "已收进复习卡 ✓" else "可收入抽背闪卡",
                    fontSize = 10.sp,
                    color = Color(0xFF8C497B),
                )
            }
            HorizontalDivider(color = Color(0x28E0729E))
            Row(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .background(
                            if (saved) Color(0x1626B385)
                            else Color(0x22EB76AA)
                        )
                        .clickable(enabled = !saved, onClick = onSaveFlashcard)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (saved) "✓ 已收进复习卡" else "★ 一键收进复习卡",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (saved) Color(0xFF1D7A5B) else Color(0xFFA63670),
                    )
                }
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(34.dp)
                        .background(Color(0x28E0729E))
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onAskAnotherWay)
                        .padding(vertical = 9.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "↻ 换种解法讲一遍",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF7F3D8A),
                    )
                }
            }
        }
    }
}
