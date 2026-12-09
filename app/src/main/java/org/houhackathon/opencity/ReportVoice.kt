/* SPDX-FileCopyrightText: 2026 HouHackathon-CHP
 * SPDX-License-Identifier: Apache-2.0 */
package org.houhackathon.opencity

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.FutureTask

private const val SAMPLE_RATE = 16000
private const val MAX_BYTES = SAMPLE_RATE * 2 * 30

internal fun pcmWave(pcm: ByteArray): ByteArray = ByteBuffer.allocate(44 + pcm.size)
    .order(ByteOrder.LITTLE_ENDIAN)
    .put("RIFF".toByteArray()).putInt(36 + pcm.size).put("WAVEfmt ".toByteArray())
    .putInt(16).putShort(1).putShort(1).putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2)
    .putShort(2).putShort(16).put("data".toByteArray()).putInt(pcm.size).put(pcm).array()

internal class ReportVoiceRecorder private constructor(private val input: AudioRecord, bufferSize: Int) {
    @Volatile private var stopping = false
    private val recording = FutureTask {
        try {
            val pcm = ByteArrayOutputStream()
            val buffer = ByteArray(bufferSize)
            while (!stopping && pcm.size() < MAX_BYTES) {
                val count = input.read(buffer, 0, minOf(buffer.size, MAX_BYTES - pcm.size()))
                if (count < 0 && stopping) break
                check(count >= 0) { "Không đọc được dữ liệu micro." }
                pcm.write(buffer, 0, count)
            }
            val audio = pcm.toByteArray()
            if (audio.isEmpty()) audio else pcmWave(audio)
        } finally {
            synchronized(input) {
                stopping = true
                runCatching { input.stop() }
                input.release()
            }
        }
    }

    fun stop() = synchronized(input) {
        if (!stopping) {
            stopping = true
            runCatching { input.stop() }
        }
    }

    fun finish(): ByteArray {
        stop()
        return recording.get()
    }

    companion object {
        @SuppressLint("MissingPermission")
        fun start(): ReportVoiceRecorder {
            val channel = AudioFormat.CHANNEL_IN_MONO
            val format = AudioFormat.ENCODING_PCM_16BIT
            val size = AudioRecord.getMinBufferSize(SAMPLE_RATE, channel, format)
            check(size > 0) { "Thiết bị không hỗ trợ micro PCM 16 kHz." }
            val input = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, SAMPLE_RATE, channel, format, size * 2)
            try {
                check(input.state == AudioRecord.STATE_INITIALIZED) { "Không mở được micro." }
                input.startRecording()
                check(input.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "Không bắt đầu được ghi âm." }
                return ReportVoiceRecorder(input, size).also { Thread(it.recording, "report-voice").start() }
            } catch (error: Exception) {
                input.release()
                throw error
            }
        }
    }
}

private val addressAnchor = Regex(
    """(?:^|[\s,])(?:địa chỉ(?: là)?|vị trí(?: là)?|tại|ở|trên|gần)\s*[:,]?\s+""",
    RegexOption.IGNORE_CASE
)
private val addressMarker = Regex(
    """(?:^|[\s,])(?:số nhà|số(?= \d)|ngõ|ngách|hẻm|đường|phố|phường|xã|quận|huyện|ngã tư|ngã ba)\s+""",
    RegexOption.IGNORE_CASE
)
private val addressEnd = Regex(
    """[.!?;]|(?:,\s*|\s+)(?:đang|bị|vừa|có|gây|khiến|lúc|hôm nay|đề nghị|mong|cần|ngập)(?=[\s,]|$)""",
    RegexOption.IGNORE_CASE
)
private val spokenDigits = mapOf(
    "không" to 0, "một" to 1, "mốt" to 1, "hai" to 2, "ba" to 3,
    "bốn" to 4, "tư" to 4, "năm" to 5, "lăm" to 5, "sáu" to 6,
    "bảy" to 7, "bẩy" to 7, "tám" to 8, "chín" to 9
)
private val numberWord = (spokenDigits.keys + listOf("mười", "mươi", "trăm", "linh", "lẻ")).joinToString("|")
private val addressNumber = Regex(
    """(?<!\S)(số(?: nhà)?|ngõ|ngách|hẻm) +((?:(?:$numberWord)(?= |,|$) *)+)""",
    RegexOption.IGNORE_CASE
)

internal fun voiceAddress(transcript: String): String? {
    val text = java.text.Normalizer.normalize(transcript, java.text.Normalizer.Form.NFC)
        .replace(Regex("""\s+"""), " ").trim()
    val anchor = addressAnchor.find(text)
    val marker = addressMarker.find(text)
    val start = anchor?.range?.last?.plus(1) ?: marker?.range?.first ?: return null
    val candidate = text.substring(start).trimStart(',', ' ').split(addressEnd, limit = 2)
        .first().trim(' ', ',')
    if (candidate.length !in 3..250 || candidate.lowercase() in setOf("đây", "đó", "nhà", "đường", "hiện trường", "ngoài đường")) {
        return null
    }
    if (addressMarker.find(candidate) == null && (anchor == null || candidate.count { it == ' ' } > 7)) return null
    if (Regex("""^(đường|phố|ngõ|hẻm) (hỏng|tắc|xấu|sập|trơn|mất|xuống cấp)(\s|$)""", RegexOption.IGNORE_CASE).containsMatchIn(candidate)) return null
    return addressNumber.replace(candidate) { match ->
        val original = match.groupValues[2]
        val number = parseAddressNumber(original.trim().lowercase().split(' '))
        if (number == null) match.value
        else match.groupValues[1] + " " + number + if (original.endsWith(' ')) " " else ""
    }
}

private fun parseAddressNumber(words: List<String>): String? {
    if (words.all { it in spokenDigits }) return words.joinToString("") { spokenDigits.getValue(it).toString() }
    var rest = words
    var total = 0
    if (rest.getOrNull(1) == "trăm") {
        total = (spokenDigits[rest.first()] ?: return null) * 100
        rest = rest.drop(2)
        if (rest.firstOrNull() in setOf("linh", "lẻ")) rest = rest.drop(1)
    }
    if (rest.firstOrNull() == "mười") {
        total += 10
        rest = rest.drop(1)
    } else if (rest.getOrNull(1) == "mươi") {
        total += (spokenDigits[rest.first()] ?: return null) * 10
        rest = rest.drop(2)
    }
    if (rest.size > 1) return null
    return (total + if (rest.isEmpty()) 0 else spokenDigits[rest.single()] ?: return null).toString()
}
