/* SPDX-FileCopyrightText: 2026 HouHackathon-CHP
 * SPDX-License-Identifier: Apache-2.0 */
package org.houhackathon.opencity

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private fun JSONArray.objects() = (0 until length()).mapNotNull { optJSONObject(it) }

@Composable
internal fun CitizenAppsScreen(api: ApiClient, revision: Int) {
    if (!api.auth.signedIn) {
        Text("Đăng nhập để xem hồ sơ nghiệp vụ được cấp quyền.", Modifier.padding(16.dp))
        return
    }
    val scope = rememberCoroutineScope()
    var packages by remember { mutableStateOf(emptyList<JSONObject>()) }
    var cases by remember { mutableStateOf(emptyList<JSONObject>()) }
    var detail by remember { mutableStateOf<JSONObject?>(null) }
    var selected by remember { mutableStateOf<String?>(null) }
    var fields by remember { mutableStateOf<JSONObject?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf<Pair<String, String>?>(null) }
    val values = remember { mutableStateMapOf<String, String>() }

    suspend fun refresh() {
        packages = JSONArray(api.apps("/packages")).objects()
        cases = JSONArray(api.apps("/cases?limit=200")).objects()
    }
    suspend fun runOperation(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            error = failure.message ?: "Không tải được hồ sơ nghiệp vụ."
        } finally {
            busy = false
        }
    }
    LaunchedEffect(revision) { runOperation { refresh() } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Ứng dụng nghiệp vụ", style = MaterialTheme.typography.headlineSmall)
        OutlinedButton(enabled = !busy, onClick = { scope.launch { runOperation { refresh() } } }) { Text("Làm mới") }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        packages.filter { it.optBoolean("enabled") }.forEach { pkg ->
            val models = pkg.optJSONObject("models") ?: return@forEach
            for (model in models.keys().asSequence()) {
                val metadata = models.getJSONObject(model)
                val roles = metadata.optJSONArray("create_roles") ?: continue
                if ((0 until roles.length()).none { roles.optString(it) in api.auth.roles }) continue
                val path = "/packages/" + Uri.encode(pkg.getString("id")) + "/models/" + Uri.encode(model)
                OutlinedButton(enabled = !busy, onClick = {
                    scope.launch {
                        runOperation {
                            selected = null
                            fields = null
                            val form = JSONObject(api.apps(path + "/form")).getJSONObject("fields")
                            values.clear()
                            attempt = null
                            fields = form
                            selected = path
                        }
                    }
                }) { Text(pkg.optString("name") + " · " + metadata.optString("name", model)) }
            }
        }
        val form = fields
        val path = selected
        if (form != null && path != null) {
            Text("Tạo hồ sơ", style = MaterialTheme.typography.titleMedium)
            for (name in form.keys().asSequence()) {
                val field = form.getJSONObject(name)
                val label = field.optString("label", name) + if (field.optBoolean("required")) " *" else ""
                val choices = field.optJSONArray("choices")
                when {
                    field.optString("type") == "boolean" -> Row {
                        Checkbox(values[name] == "true", { values[name] = it.toString() }, enabled = !busy)
                        Text(label, Modifier.padding(top = 14.dp))
                    }
                    choices != null && choices.length() > 0 -> {
                        Text(label)
                        for (index in 0 until choices.length()) {
                            val choice = choices.getString(index)
                            FilterChip(values[name] == choice, { values[name] = choice }, { Text(choice) }, enabled = !busy)
                        }
                    }
                    else -> OutlinedTextField(values[name].orEmpty(), { value ->
                        values[name] = value.take(field.optInt("max_length", 2000).coerceAtLeast(1))
                    }, Modifier.fillMaxWidth(), label = { Text(label) }, enabled = !busy)
                }
            }
            Button(enabled = !busy, onClick = {
                scope.launch {
                    runOperation {
                        val payload = JSONObject()
                        for (name in form.keys().asSequence()) {
                            val field = form.getJSONObject(name)
                            val value = values[name].orEmpty()
                            val label = field.optString("label", name)
                            val type = field.optString("type")
                            if (type == "boolean") {
                                payload.put(name, value == "true")
                            } else if (value.isBlank()) {
                                check(!field.optBoolean("required")) { "Hãy nhập " + label }
                            } else {
                                val parsed: Any = when (type) {
                                    "integer" -> value.toLongOrNull() ?: error("Cần nhập số nguyên cho " + label)
                                    "number" -> value.toDoubleOrNull()?.takeIf { it.isFinite() } ?: error("Cần nhập số cho " + label)
                                    else -> value
                                }
                                payload.put(name, parsed)
                            }
                        }
                        val body = JSONObject().put("payload", payload)
                        val signature = path + body.toString()
                        val key = attempt?.takeIf { it.first == signature }?.second ?: UUID.randomUUID().toString()
                        attempt = signature to key
                        detail = JSONObject(api.apps(path + "/cases", body, key))
                        fields = null
                        attempt = null
                        refresh()
                    }
                }
            }) { Text("Gửi hồ sơ") }
        }
        HorizontalDivider()
        Text("Hồ sơ của bạn", style = MaterialTheme.typography.titleMedium)
        if (!busy && cases.isEmpty()) Text("Chưa có hồ sơ được cấp quyền xem.")
        cases.forEach { case ->
            TextButton(enabled = !busy, onClick = {
                scope.launch { runOperation { detail = JSONObject(api.apps("/cases/" + Uri.encode(case.getString("id")))) } }
            }) {
                Text(case.optString("model") + " · #" + case.optString("id").take(8) + " · " + case.optString("state"))
            }
        }
        detail?.let { case ->
            HorizontalDivider()
            Text("Hồ sơ #" + case.optString("id").take(8), style = MaterialTheme.typography.titleMedium)
            Text("Trạng thái: " + case.optString("state"))
            case.optJSONObject("payload")?.let { payload ->
                val labels = case.optJSONObject("form")?.optJSONObject("fields")
                for (name in payload.keys().asSequence()) {
                    Text((labels?.optJSONObject(name)?.optString("label", name) ?: name) + ": " + payload.optString(name))
                }
            }
        }
    }
}
