/* SPDX-FileCopyrightText: 2026 HouHackathon-CHP
 * SPDX-License-Identifier: Apache-2.0 */
package org.houhackathon.opencity

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
internal fun ReportEvidence(api: ApiClient, id: String, report: JSONObject) {
    val attachments = report.optJSONArray("attachment_ids") ?: return
    if (attachments.length() == 0) return
    var check by remember(id, report) { mutableStateOf(report.optJSONObject("photo_check")) }
    var error by remember(id, report) { mutableStateOf<String?>(null) }
    var requesting by remember(id, report) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val reportPath = "/reports/" + Uri.encode(id)
    val status = check?.optString("status").orEmpty()

    LaunchedEffect(id, status, check) {
        if (status != "pending") return@LaunchedEffect
        repeat(45) {
            delay(3000)
            try {
                val latest = api.item(reportPath).optJSONObject("photo_check")
                if (latest?.optString("status") != "pending") {
                    check = latest
                    return@LaunchedEffect
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Retry transient reads on the next poll.
            }
        }
        error = "Chưa tải được kết quả. Hãy làm mới hồ sơ."
    }

    Spacer(Modifier.height(16.dp))
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ảnh hiện trường", style = MaterialTheme.typography.titleMedium)
        for (index in 0 until attachments.length()) {
            val objectId = attachments.optString(index)
            if (objectId.isNotBlank()) key(objectId) { ReportImage(api, id, objectId) }
        }
        if (report.optBoolean("photo_check_enabled") || check != null) {
            Text(when (status) {
                "pending" -> "AI đang đối chiếu ảnh với mô tả."
                "supports" -> "Ảnh phù hợp với mô tả."
                "mismatch" -> "Ảnh có chi tiết chưa khớp với mô tả."
                "insufficient" -> "Ảnh chưa cho thấy đủ dấu hiệu để đối chiếu."
                "unavailable" -> "Hiện chưa thể kiểm tra ảnh."
                else -> "Ảnh chưa được đối chiếu."
            })
            check?.optString("evidence")?.takeIf { it.isNotBlank() && it != "null" }?.let { Text(it) }
            if (report.optBoolean("photo_check_enabled") && status in setOf("", "unavailable")) {
                OutlinedButton(enabled = !requesting, onClick = {
                    requesting = true
                    error = null
                    scope.launch {
                        try {
                            check = api.post(reportPath + "/photo-check")
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (failure: Exception) {
                            error = failure.message ?: "Không gửi được yêu cầu kiểm tra ảnh."
                        } finally {
                            requesting = false
                        }
                    }
                }) { Text(if (requesting) "Đang gửi…" else "Kiểm tra ảnh") }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun ReportImage(api: ApiClient, reportId: String, objectId: String) {
    var bitmap by remember(reportId, objectId) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(reportId, objectId) { mutableStateOf(false) }
    var retry by remember(reportId, objectId) { mutableIntStateOf(0) }
    LaunchedEffect(reportId, objectId, retry) {
        failed = false
        try {
            val bytes = api.reportPhoto(reportId, objectId)
            bitmap = withContext(Dispatchers.Default) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                check(bounds.outWidth > 0 && bounds.outHeight > 0)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 1600) sample *= 2
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            }
            failed = bitmap == null
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    val loaded = bitmap
    when {
        loaded != null -> Image(loaded.asImageBitmap(), "Ảnh hiện trường", Modifier.fillMaxWidth().heightIn(max = 300.dp))
        failed -> TextButton(onClick = { retry++ }) { Text("Tải lại ảnh") }
        else -> Text("Đang tải ảnh…")
    }
}
