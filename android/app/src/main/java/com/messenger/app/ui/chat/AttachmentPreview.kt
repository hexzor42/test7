package com.messenger.app.ui.chat

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage

data class PendingAttachment(val uri: Uri, val displayName: String, val mime: String, val size: Long?)

@Composable
fun AttachmentPreviewSheet(
    attachments: List<PendingAttachment>,
    caption: String,
    onCaptionChange: (String)->Unit,
    withoutCompression: Boolean,
    onWithoutCompressionChange: (Boolean)->Unit,
    onRemove: (Int)->Unit,
    onSend: ()->Unit,
    onDismiss: ()->Unit,
    isUploading: Boolean,
    progress: Int
) {
    Surface(shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Отправка ${attachments.size} ${if (attachments.size==1) "файла" else "файлов"}", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, null) }
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(attachments) { idx, att ->
                    Box(Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE7D6C3))) {
                        if (att.mime.startsWith("image")) {
                            AsyncImage(model = att.uri, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else if (att.mime.startsWith("video")) {
                            Box(Modifier.fillMaxSize().background(Color(0xFF2D2934)), contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.PlayArrow, null, tint = Color.White, modifier = Modifier.size(32.dp))
                            }
                            Text(att.displayName.take(12), fontSize = 9.sp, color = Color.White, modifier = Modifier.align(Alignment.BottomCenter).background(Color.Black.copy(0.5f)).padding(2.dp))
                        } else {
                            Box(Modifier.fillMaxSize().background(Color(0xFFF0EEF2)), contentAlignment = Alignment.Center) {
                                Text("📄", fontSize = 24.sp)
                            }
                        }
                        IconButton(onClick = { onRemove(idx) }, modifier = Modifier.align(Alignment.TopEnd).size(24.dp)) {
                            Surface(shape = RoundedCornerShape(12.dp), color = Color.Black.copy(0.6f)) {
                                Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.size(14.dp).padding(2.dp))
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            attachments.forEachIndexed { idx, a ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("${idx+1}. ${a.displayName}", fontSize = 11.sp, color = Color(0xFF7561A8), modifier = Modifier.weight(1f))
                    if (a.size != null) Text("${(a.size/1024)} КБ", fontSize = 10.sp, color = Color(0xFF9B96A0))
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(value = caption, onValueChange = onCaptionChange, placeholder = { Text("Подпись...") }, modifier = Modifier.fillMaxWidth(), maxLines = 3)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = withoutCompression, onCheckedChange = onWithoutCompressionChange)
                Text("Без сжатия (оригинал, сохранить метаданные)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (withoutCompression) Text("⚠️ Оригинал сохраняет GPS и метаданные", fontSize = 11.sp, color = Color(0xFFB06000))
            if (isUploading) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(progress = { progress/100f }, modifier = Modifier.fillMaxWidth())
                Text("Загрузка $progress%", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top=4.dp))
            }
            Spacer(Modifier.height(12.dp))
            Button(onClick = onSend, modifier = Modifier.fillMaxWidth(), enabled = !isUploading) {
                Text(if (attachments.size>1) "Отправить альбом (${attachments.size})" else "Отправить")
            }
            Spacer(Modifier.height(8.dp))
            Text("Фото до 10 шт. за раз, каждый до 100 МБ. Документы — отдельными карточками.", fontSize = 11.sp, color = Color(0xFF9B96A0))
        }
    }
}
