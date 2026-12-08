package com.pakstudio.app

import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.ByteArrayOutputStream
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import java.util.zip.InflaterInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

private val DecoderRed = Color(0xFFFF2448)
private val DecoderMuted = Color(0xFF9A9AA7)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DecoderScreen() {
    val context = androidx.compose.ui.platform.LocalContext.current
    var inputName by remember { mutableStateOf("Файл не выбран") }
    var inputBytes by remember { mutableStateOf<ByteArray?>(null) }
    var outputBytes by remember { mutableStateOf<ByteArray?>(null) }
    var operation by remember { mutableStateOf("Авто / текст") }
    var aesMode by remember { mutableStateOf("AES-256-ECB") }
    var keyHex by remember { mutableStateOf("") }
    var ivHex by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Открой файл и выбери способ обработки") }
    var resultName by remember { mutableStateOf("decoded.bin") }
    var menuOpen by remember { mutableStateOf(false) }
    var aesMenuOpen by remember { mutableStateOf(false) }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) { }
            try {
                val name = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "input.bin"
                val data = context.contentResolver.openInputStream(uri)?.use { it.readNBytes(32 * 1024 * 1024) }
                    ?: error("Не удалось прочитать файл")
                inputName = name
                inputBytes = data
                outputBytes = null
                resultName = name.substringBeforeLast('.', name) + "_decoded.bin"
                status = if (data.size >= 32 * 1024 * 1024) "Загружены первые 32 МБ" else "Загружено: ${data.size} байт"
                operation = if (name.endsWith(".ini", true) || name.endsWith(".cfg", true) || name.endsWith(".txt", true)) "Авто / текст" else operation
            } catch (e: Exception) {
                status = "Ошибка чтения: ${e.message ?: "неизвестная ошибка"}"
            }
        }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) {
            try {
                val bytes = outputBytes ?: error("Нет результата")
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Не удалось открыть файл для записи")
                status = "Результат сохранён (${bytes.size} байт)"
            } catch (e: Exception) {
                status = "Ошибка сохранения: ${e.message}"
            }
        }
    }

    val source = inputBytes
    val result = outputBytes
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("ДЕКОДЕР И ДЕШИФРАТОР", color = DecoderRed, fontSize = 12.sp)
        Text("Обработка выполняется локально на устройстве. Исходный файл не изменяется.", color = DecoderMuted, fontSize = 12.sp)
        Button(
            onClick = { openLauncher.launch(arrayOf("*/*")) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = DecoderRed)
        ) { Text("ВЫБРАТЬ ФАЙЛ") }
        Text(inputName, color = Color.White, fontSize = 13.sp)
        Text("ОПЕРАЦИЯ", color = DecoderRed, fontSize = 11.sp)
        Box {
            OutlinedButton(onClick = { menuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                Text(operation, modifier = Modifier.weight(1f))
                Text("⌄")
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                listOf("Авто / текст", "Base64 → байты", "HEX → байты", "GZIP распаковка", "ZLIB распаковка", "AES расшифровка").forEach { item ->
                    DropdownMenuItem(text = { Text(item) }, onClick = { operation = item; menuOpen = false })
                }
            }
        }
        if (operation == "AES расшифровка") {
            Box {
                OutlinedButton(onClick = { aesMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(aesMode, modifier = Modifier.weight(1f))
                    Text("⌄")
                }
                DropdownMenu(expanded = aesMenuOpen, onDismissRequest = { aesMenuOpen = false }) {
                    listOf("AES-256-ECB", "AES-256-CBC").forEach { item ->
                        DropdownMenuItem(text = { Text(item) }, onClick = { aesMode = item; aesMenuOpen = false })
                    }
                }
            }
            OutlinedTextField(
                value = keyHex, onValueChange = { keyHex = it },
                modifier = Modifier.fillMaxWidth(), label = { Text("AES-256 ключ (64 hex-символа)") },
                singleLine = true
            )
            if (aesMode.endsWith("CBC")) {
                OutlinedTextField(
                    value = ivHex, onValueChange = { ivHex = it },
                    modifier = Modifier.fillMaxWidth(), label = { Text("IV (32 hex-символа)") },
                    singleLine = true
                )
            }
            Text("Нужен правильный ключ от владельца файла. Подбор ключей не выполняется.", color = DecoderMuted, fontSize = 11.sp)
        }
        Button(
            onClick = {
                try {
                    val src = source ?: error("Сначала выбери файл")
                    val decoded = when (operation) {
                        "Base64 → байты" -> {
                            val encoded = src.toString(Charsets.UTF_8).filterNot { it.isWhitespace() }
                            Base64.decode(encoded, Base64.DEFAULT)
                        }
                        "HEX → байты" -> {
                            val hex = src.toString(Charsets.UTF_8).filterNot { it.isWhitespace() || it == ':' || it == '-' }
                            require(hex.length % 2 == 0) { "HEX должен содержать чётное число символов" }
                            ByteArray(hex.length / 2) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
                        }
                        "GZIP распаковка" -> decompress(src, true)
                        "ZLIB распаковка" -> decompress(src, false)
                        "AES расшифровка" -> {
                            val key = decodeHex(keyHex)
                            require(key.size == 32) { "Ключ AES-256 должен быть ровно 32 байта (64 hex-символа)" }
                            val cipher = if (aesMode.endsWith("CBC")) Cipher.getInstance("AES/CBC/PKCS5Padding") else Cipher.getInstance("AES/ECB/NoPadding")
                            if (aesMode.endsWith("CBC")) {
                                val iv = decodeHex(ivHex)
                                require(iv.size == 16) { "IV должен быть ровно 16 байт (32 hex-символа)" }
                                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
                            } else {
                                require(src.size % 16 == 0) { "Для AES-ECB без padding размер входа должен быть кратен 16 байтам" }
                                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"))
                            }
                            cipher.doFinal(src)
                        }
                        else -> {
                            val text = decodeText(src)
                            require(text != null) { "Не удалось распознать текст. Выбери Base64, HEX или распаковку." }
                            text.toByteArray(Charsets.UTF_8)
                        }
                    }
                    require(decoded.size <= 64 * 1024 * 1024) { "Результат больше лимита 64 МБ" }
                    outputBytes = decoded
                    resultName = inputName.substringBeforeLast('.', inputName) + "_decoded.bin"
                    status = "Готово: ${decoded.size} байт. Можно сохранить результат."
                } catch (e: Exception) {
                    outputBytes = null
                    status = "Ошибка обработки: ${e.message ?: e.javaClass.simpleName}"
                }
            },
            enabled = source != null,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = DecoderRed)
        ) { Text("ВЫПОЛНИТЬ") }

        Text("СТАТУС", color = DecoderRed, fontSize = 11.sp)
        Text(status, color = DecoderMuted, fontSize = 12.sp)
        if (result != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { saveLauncher.launch(resultName) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = DecoderRed)) {
                    Text("СОХРАНИТЬ ФАЙЛ")
                }
                OutlinedButton(onClick = { resultName = inputName.substringBeforeLast('.', inputName) + "_decoded.txt" }) {
                    Text("TXT")
                }
            }
            Text("ПРЕДПРОСМОТР РЕЗУЛЬТАТА", color = DecoderRed, fontSize = 11.sp)
            val preview = remember(result) { decodeText(result) ?: result.take(256).joinToString(" ") { "%02X".format(it) } }
            Text(
                preview.take(5000),
                color = Color(0xFFE8E8ED),
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                modifier = Modifier.fillMaxWidth().background(Color(0xFF0D0D12), RoundedCornerShape(10.dp)).padding(10.dp)
            )
        }
        if (source != null && inputName.endsWith(".pak", true)) {
            Text(
                "PAK обнаружен. Эта вкладка умеет декодировать отдельные данные при наличии ключа, но пока не разбирает структуру Unreal PAK и зашифрованный индекс целиком. Для него нужен совместимый PAK-парсер и правильный AES-ключ.",
                color = DecoderMuted, fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}

private fun decodeHex(value: String): ByteArray {
    val clean = value.trim().replace(" ", "").replace(":", "").replace("-", "")
    require(clean.length % 2 == 0 && clean.isNotEmpty()) { "Некорректная HEX-строка" }
    return ByteArray(clean.length / 2) { i -> clean.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
}

private fun decompress(input: ByteArray, gzip: Boolean): ByteArray {
    val stream = if (gzip) GZIPInputStream(ByteArrayInputStream(input)) else InflaterInputStream(ByteArrayInputStream(input))
    return stream.use { source ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val count = source.read(buffer)
            if (count < 0) break
            total += count
            require(total <= 64 * 1024 * 1024) { "Распакованный результат превысил 64 МБ" }
            out.write(buffer, 0, count)
        }
        out.toByteArray()
    }
}

private fun decodeText(data: ByteArray): String? {
    if (data.isEmpty()) return ""
    val candidates = listOf(Charsets.UTF_8, Charsets.UTF_16LE, Charsets.UTF_16BE, charset("windows-1251"))
    for (charset in candidates) {
        try {
            val text = charset.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(data)).toString()
            val printable = text.count { it == '\n' || it == '\r' || it == '\t' || !it.isISOControl() }
            if (printable.toDouble() / text.length.coerceAtLeast(1) > 0.92) return text
        } catch (_: Exception) { }
    }
    return null
}
