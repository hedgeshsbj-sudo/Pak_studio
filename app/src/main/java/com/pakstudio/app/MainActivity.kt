package com.pakstudio.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val Bg = Color(0xFF09090D)
private val Panel = Color(0xFF17171F)
private val Red = Color(0xFFFF2448)
private val Muted = Color(0xFF9A9AA7)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PakStudioApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PakStudioApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var fileName by remember { mutableStateOf("Файл не выбран") }
    var fileSize by remember { mutableStateOf(0L) }
    var bytes by remember { mutableStateOf<ByteArray?>(null) }
    var textContent by remember { mutableStateOf("") }
    var isText by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Откройте PAK, CFG, INI, JSON, LUA или TXT") }
    var tab by remember { mutableStateOf("Обзор") }

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            try {
                val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "unknown"
                val data = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(8 * 1024 * 1024) }
                    ?: error("Не удалось прочитать файл")
                selectedUri = uri
                fileName = name
                fileSize = data.size.toLong()
                bytes = data
                isText = name.substringAfterLast('.', "").lowercase(Locale.ROOT) in listOf("cfg", "ini", "json", "lua", "txt", "xml")
                textContent = if (isText) data.toString(Charsets.UTF_8) else ""
                status = if (data.size >= 8 * 1024 * 1024) "Показаны первые 8 МБ файла" else "Файл загружен"
                tab = "Обзор"
            } catch (e: Exception) {
                status = "Ошибка чтения: ${e.message ?: "неизвестная ошибка"}"
            }
        }
    }

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(textContent.toByteArray(Charsets.UTF_8)) }
                status = "Текстовый файл сохранён"
            } catch (e: Exception) { status = "Ошибка сохранения: ${e.message}" }
        }
    }

    val data = bytes
    val pakOffsets = remember(data) { data?.let { findPakMagic(it) } ?: emptyList() }
    val hexPreview = remember(data) { data?.let { toHex(it, 256) } ?: "—" }

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Bg, surface = Panel, primary = Red,
            onBackground = Color.White, onSurface = Color.White
        )
    ) {
        Scaffold(containerColor = Bg) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding)
                    .background(Brush.verticalGradient(listOf(Color(0xFF26000A), Color(0xFF101016), Bg)))
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PAK STUDIO", fontSize = 25.sp, fontWeight = FontWeight.Black, color = Color.White)
                        Text("ANDROID ARCHIVE WORKSPACE", fontSize = 10.sp, color = Red, letterSpacing = 2.sp)
                    }
                    Surface(color = Red.copy(alpha = .15f), shape = RoundedCornerShape(50)) {
                        Text("v1.0.0", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = Red, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { openFile.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Red),
                    shape = RoundedCornerShape(15.dp)
                ) {
                    Icon(Icons.Default.FolderOpen, null)
                    Spacer(Modifier.width(9.dp))
                    Text("ОТКРЫТЬ ФАЙЛ", fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Обзор", "HEX", "Редактор", "Декодер").forEach { item ->
                        val active = tab == item
                        Surface(
                            color = if (active) Red else Panel,
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier.weight(1f).clickable { tab = item }
                        ) {
                            Text(item, Modifier.padding(vertical = 11.dp), color = Color.White, fontWeight = FontWeight.SemiBold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Card(
                    colors = CardDefaults.cardColors(containerColor = Panel.copy(alpha = .96f)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    Column(Modifier.fillMaxSize().padding(16.dp)) {
                        when (tab) {
                            "Обзор" -> {
                                Text("ИНФОРМАЦИЯ О ФАЙЛЕ", color = Red, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                                Spacer(Modifier.height(12.dp))
                                Text(fileName, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(if (data == null) "Ожидание файла" else "Размер прочитанного: ${formatSize(fileSize)}", color = Muted, fontSize = 12.sp)
                                Spacer(Modifier.height(18.dp))
                                InfoLine("Тип", if (data == null) "—" else fileName.substringAfterLast('.', "без расширения").uppercase())
                                InfoLine("Формат Unreal PAK", when { data == null -> "—"; pakOffsets.isNotEmpty() -> "Обнаружена сигнатура"; else -> "Сигнатура не найдена в прочитанной области" })
                                InfoLine("Смещение сигнатуры", pakOffsets.firstOrNull()?.let { "0x${it.toString(16).uppercase()}" } ?: "—")
                                InfoLine("Объём анализа", data?.let { formatSize(it.size.toLong()) } ?: "—")
                                Spacer(Modifier.height(16.dp))
                                Text("СТАТУС", color = Red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text(status, color = Muted, fontSize = 13.sp)
                                Spacer(Modifier.height(16.dp))
                                Text("Поддержка: просмотр структуры и HEX, текстовые CFG/INI/JSON/LUA/TXT. Распознавание сигнатуры — предварительная проверка, не полная распаковка.", color = Muted, fontSize = 12.sp)
                            }
                            "HEX" -> {
                                Text("HEX VIEWER · ПЕРВЫЕ 256 БАЙТ", color = Red, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(12.dp))
                                Text(hexPreview, color = Color(0xFFE7E7EC), fontFamily = FontFamily.Monospace, fontSize = 11.sp,
                                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
                            }
                            "Декодер" -> DecoderScreen()
                            else -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("ТЕКСТОВЫЙ РЕДАКТОР", color = Red, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                    IconButton(onClick = { if (isText) saveFile.launch(fileName) else status = "Сначала откройте текстовый файл" }) {
                                        Icon(Icons.Default.Save, "Сохранить", tint = Red)
                                    }
                                }
                                if (isText) {
                                    BasicTextField(
                                        value = textContent,
                                        onValueChange = { textContent = it },
                                        modifier = Modifier.fillMaxSize().background(Color(0xFF0D0D12), RoundedCornerShape(10.dp)).padding(12.dp)
                                            .verticalScroll(rememberScrollState()),
                                        textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFFEAEAF0), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                                    )
                                } else {
                                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                        Text("Откройте CFG / INI / JSON / LUA / TXT", color = Muted)
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(9.dp))
                Text("Локальная обработка • без загрузки файлов на сервер", color = Muted, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(value, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
    HorizontalDivider(color = Color.White.copy(alpha = .06f))
}

private fun findPakMagic(data: ByteArray): List<Int> {
    val magic = byteArrayOf(0xE1.toByte(), 0x12, 0x6F, 0x5A)
    if (data.size < magic.size) return emptyList()
    val found = mutableListOf<Int>()
    for (i in 0..(data.size - magic.size)) {
        if (magic.indices.all { data[i + it] == magic[it] }) found += i
    }
    return found
}

private fun toHex(data: ByteArray, limit: Int): String {
    if (data.isEmpty()) return "Файл не загружен"
    return data.take(limit).toList().chunked(16).mapIndexed { row, chunk ->
        val offset = (row * 16).toString(16).uppercase().padStart(8, '0')
        val hex = chunk.joinToString(" ") { "%02X".format(it) }.padEnd(47, ' ')
        val ascii = chunk.joinToString("") { b -> if (b.toInt() in 32..126) b.toInt().toChar().toString() else "." }
        "$offset  $hex  $ascii"
    }.joinToString("\n")
}

private fun formatSize(size: Long): String = when {
    size >= 1024L * 1024 -> String.format(Locale.US, "%.2f MB", size / (1024.0 * 1024.0))
    size >= 1024 -> String.format(Locale.US, "%.1f KB", size / 1024.0)
    else -> "$size B"
}

// Build pipeline fix: Android SDK package setup is handled by GitHub Actions.
