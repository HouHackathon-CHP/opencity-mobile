/* SPDX-FileCopyrightText: 2026 HouHackathon-CHP
 * SPDX-License-Identifier: Apache-2.0 */

package org.houhackathon.opencity

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.LocationManager
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Build
import android.os.CancellationSignal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume

private val categories = listOf("Hạ tầng", "Môi trường", "Giao thông", "Chiếu sáng", "Cây xanh", "Khác")
private const val DRAFT = "report-draft"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewReportScreen(
    api: ApiClient,
    context: Context,
    onCreated: (String) -> Unit
) {
    val prefs = remember { context.getSharedPreferences("drafts", Context.MODE_PRIVATE) }
    val saved = remember {
        runCatching { JSONObject(prefs.getString(DRAFT, "{}") ?: "{}") }.getOrDefault(JSONObject())
    }

    var title by remember { mutableStateOf(saved.optString("title")) }
    var description by remember { mutableStateOf(saved.optString("description")) }
    var address by remember { mutableStateOf(saved.optString("address")) }
    var category by remember { mutableStateOf(saved.optString("category", categories.first())) }
    var latitude by remember { mutableStateOf(saved.number("latitude")) }
    var longitude by remember { mutableStateOf(saved.number("longitude")) }
    var photo by remember { mutableStateOf<Uri?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var isSuccessMessage by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var locating by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    var isRecording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableIntStateOf(0) }
    var transcribing by remember { mutableStateOf(false) }
    var recorder by remember { mutableStateOf<ReportVoiceRecorder?>(null) }
    var voiceTitle by remember { mutableStateOf("") }
    var voiceText by remember { mutableStateOf("") }
    var voiceLocation by remember { mutableStateOf("") }
    var manualCategory by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { recorder?.stop() }
    }

    fun stopAndTranscribeVoice() {
        val capture = recorder ?: return
        recorder = null
        isRecording = false
        transcribing = true
        scope.launch {
            try {
                val wav = withContext(Dispatchers.IO) { capture.finish() }
                val result = if (wav.isEmpty()) null else api.transcribeVoice(wav)
                val text = result?.optString("text", "")?.trim().orEmpty()
                if (text.isBlank()) {
                    message = "Chưa nghe rõ lời nói. Hãy thu lại."
                    isSuccessMessage = false
                    return@launch
                }
                val nextDescription = when {
                    description.isBlank() || description == voiceText -> text
                    voiceText.isNotBlank() && description.endsWith("\n" + voiceText) ->
                        description.dropLast(voiceText.length) + text
                    else -> description + "\n" + text
                }
                if (nextDescription.length > 2000) {
                    message = "Bản ghi làm mô tả vượt 2.000 ký tự. Hãy thu đoạn ngắn hơn."
                    isSuccessMessage = false
                    return@launch
                }
                if (title.isBlank() || title == voiceTitle) {
                    voiceTitle = result?.optString("suggested_title", "")?.takeIf { it.isNotBlank() && it != "null" }
                        ?.take(120) ?: text.substringBefore('.').take(120)
                    title = voiceTitle
                }
                val suggestedCategory = result?.optString("suggested_category").orEmpty()
                if (!manualCategory && suggestedCategory in categories) category = suggestedCategory
                val location = voiceAddress(text)
                if (location != null && (address.isBlank() || address == voiceLocation)) {
                    address = location
                    voiceLocation = location
                }
                description = nextDescription
                voiceText = text
                message = "Đã điền nội dung từ giọng nói. Hãy kiểm tra trước khi gửi."
                isSuccessMessage = true
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = "Lỗi nhận diện giọng nói: ${error.message ?: "Không kết nối được AI"}"
                isSuccessMessage = false
            } finally {
                transcribing = false
            }
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingSeconds = 0
            repeat(30) {
                delay(1000L)
                recordingSeconds++
            }
            stopAndTranscribeVoice()
        }
    }

    fun startVoiceRecording() {
        runCatching { ReportVoiceRecorder.start() }.onSuccess {
            recorder = it
            isRecording = true
            message = null
        }.onFailure {
            message = "Không thể khởi động micro: ${it.message ?: "Lỗi thiết bị"}"
            isSuccessMessage = false
        }
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            startVoiceRecording()
        } else {
            message = "Cần cấp quyền Micro để phản ánh bằng giọng nói."
            isSuccessMessage = false
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) photo = uri
    }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        if (success) photo = cameraUri
    }

    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) {
            locating = true
            val addressAtStart = address
            scope.launch {
                val point = withTimeoutOrNull(10_000) { currentLocation(context) }
                if (point == null) {
                    message = "Không lấy được tọa độ. Bạn vẫn có thể nhập địa chỉ bằng tay."
                    isSuccessMessage = false
                } else {
                    latitude = point.first
                    longitude = point.second
                    val resolved = withTimeoutOrNull(4_000) { resolveReportAddress(context, point.first, point.second) }
                    if (address == addressAtStart) {
                        address = resolved ?: String.format(Locale.US, "%.5f, %.5f", point.first, point.second)
                        voiceLocation = ""
                    }
                    message = "Đã lấy tọa độ hiện trường."
                    isSuccessMessage = true
                }
                locating = false
            }
        } else {
            message = "Hãy cấp quyền vị trí để lấy tọa độ."
            isSuccessMessage = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(OpenCityColors.SurfaceBg)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Form Intro Card
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OpenCityColors.BorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(OpenCityColors.BrandAzureLight),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Campaign,
                        contentDescription = null,
                        tint = OpenCityColors.BrandAzure,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column {
                    Text(
                        text = "Gửi phản ánh hiện trường",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = OpenCityColors.TextMain
                    )
                    Text(
                        text = "Thông tin sẽ được chuyển tiếp trực tiếp đến cơ quan tiếp nhận chuyên trách.",
                        fontSize = 12.sp,
                        color = OpenCityColors.TextSecondary,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Voice AI Card
        Surface(
            color = Color(0xFFF0F9FF),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OpenCityColors.BrandAzureBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = if (isRecording) OpenCityColors.BrandRedLight else OpenCityColors.BrandAzureLight,
                        shape = CircleShape,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isRecording) Icons.Default.GraphicEq else Icons.Default.Mic,
                                contentDescription = null,
                                tint = if (isRecording) OpenCityColors.BrandRedDark else OpenCityColors.BrandAzure,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Phản ánh bằng Giọng nói AI",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = OpenCityColors.TextMain
                        )
                        Text(
                            text = "Nói mô tả sự cố, AI sẽ tự động điền tiêu đề, nội dung và lĩnh vực.",
                            fontSize = 11.5.sp,
                            color = OpenCityColors.TextSecondary,
                            lineHeight = 15.sp
                        )
                    }
                }

                Button(
                    onClick = {
                        if (isRecording) {
                            stopAndTranscribeVoice()
                        } else {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) startVoiceRecording() else askMic.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    enabled = !transcribing && !busy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRecording) Color(0xFFDC2626) else OpenCityColors.BrandAzure
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(44.dp)
                ) {
                    if (transcribing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        Text("AI đang nhận diện giọng nói...", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    } else if (isRecording) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dừng & chuyển văn bản (${recordingSeconds}s)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Thu âm phản ánh ngay", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Feedback / Error Banner
        message?.let { msg ->
            Surface(
                color = if (isSuccessMessage) OpenCityColors.BrandMintLight else OpenCityColors.BrandRedLight,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, if (isSuccessMessage) OpenCityColors.BrandMintBorder else OpenCityColors.BrandRedBorder),
                modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isSuccessMessage) Icons.Default.CheckCircle else Icons.Default.Warning,
                        contentDescription = null,
                        tint = if (isSuccessMessage) OpenCityColors.BrandMintDark else OpenCityColors.BrandRedDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = msg,
                        modifier = Modifier.weight(1f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isSuccessMessage) OpenCityColors.BrandMintDark else OpenCityColors.BrandRedDark
                    )
                    IconButton(onClick = { message = null }, modifier = Modifier.size(24.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Đóng", tint = OpenCityColors.TextMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Section 1: Thông tin phân loại & Tiêu đề
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OpenCityColors.BorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "1. Lĩnh vực phản ánh *",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OpenCityColors.TextMain
                )

                Spacer(Modifier.height(10.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(categories) { name ->
                        val isSelected = category == name
                        FilterChip(
                            selected = isSelected,
                            onClick = { manualCategory = true; category = name },
                            label = {
                                Text(
                                    text = name,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OpenCityColors.BrandAzure,
                                selectedLabelColor = Color.White,
                                containerColor = OpenCityColors.SurfaceBg,
                                labelColor = OpenCityColors.TextMain
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isSelected) OpenCityColors.BrandAzure else OpenCityColors.BorderColor
                            )
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Text(
                    text = "Tiêu đề phản ánh *",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OpenCityColors.TextMain
                )

                Spacer(Modifier.height(6.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("Ví dụ: Hố ga mất nắp trước số 45 Tràng Tiền", fontSize = 13.sp, color = OpenCityColors.TextLight) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OpenCityColors.BrandAzure,
                        unfocusedBorderColor = OpenCityColors.BorderColor,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    supportingText = {
                        Text(
                            text = "${title.trim().length}/5 ký tự tối thiểu",
                            fontSize = 11.sp,
                            color = if (title.trim().length >= 5) OpenCityColors.BrandMintDark else OpenCityColors.TextLight
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Section 2: Chi tiết sự việc
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OpenCityColors.BorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "2. Mô tả chi tiết hiện trường *",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OpenCityColors.TextMain
                )

                Spacer(Modifier.height(6.dp))

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = {
                        Text(
                            "Mô tả cụ thể mức độ hư hại, nguy cơ an toàn hoặc yêu cầu xử lý...",
                            fontSize = 13.sp,
                            color = OpenCityColors.TextLight
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 4,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OpenCityColors.BrandAzure,
                        unfocusedBorderColor = OpenCityColors.BorderColor,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    ),
                    supportingText = {
                        Text(
                            text = "${description.trim().length}/15 ký tự tối thiểu",
                            fontSize = 11.sp,
                            color = if (description.trim().length >= 15) OpenCityColors.BrandMintDark else OpenCityColors.TextLight
                        )
                    }
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // Section 3: Vị trí & GPS
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OpenCityColors.BorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "3. Địa điểm xảy ra sự việc *",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OpenCityColors.TextMain
                )

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it; voiceLocation = "" },
                    placeholder = { Text("Số nhà, ngõ/ngách, tên đường, phường/xã...", fontSize = 13.sp, color = OpenCityColors.TextLight) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Default.Place, contentDescription = null, tint = OpenCityColors.BrandAzure)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = OpenCityColors.BrandAzure,
                        unfocusedBorderColor = OpenCityColors.BorderColor,
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White
                    )
                )

                Spacer(Modifier.height(12.dp))

                // GPS Coordinate status / action
                if (latitude != null && longitude != null) {
                    Surface(
                        color = OpenCityColors.BrandMintLight,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OpenCityColors.BrandMintBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(imageVector = Icons.Default.MyLocation, contentDescription = null, tint = OpenCityColors.BrandMintDark, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "Tọa độ %.5f, %.5f".format(latitude, longitude),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = OpenCityColors.BrandMintDark
                                )
                            }
                            TextButton(
                                onClick = {
                                    askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                                }
                            ) {
                                Text("Lấy lại", fontSize = 11.sp, color = OpenCityColors.BrandMintDark, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                        },
                        enabled = !locating,
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OpenCityColors.BrandAzureBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = OpenCityColors.BrandAzure)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (locating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = OpenCityColors.BrandAzure)
                                Text("Đang lấy tọa độ…", fontSize = 13.sp)
                            } else {
                                Icon(imageVector = Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Lấy tọa độ", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Section 4: Ảnh minh chứng hiện trường
        Surface(
            color = Color.White,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, OpenCityColors.BorderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "4. Hình ảnh minh chứng hiện trường",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = OpenCityColors.TextMain
                )

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { pickPhoto.launch("image/*") },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OpenCityColors.BorderColor)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Image, contentDescription = null, tint = OpenCityColors.BrandAzure, modifier = Modifier.size(16.dp))
                            Text("Thư viện", fontSize = 13.sp, color = OpenCityColors.TextMain, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val file = File(context.cacheDir, "photos/capture-${System.currentTimeMillis()}.jpg")
                            file.parentFile?.mkdirs()
                            cameraUri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                            takePhoto.launch(cameraUri!!)
                        },
                        modifier = Modifier.weight(1f).height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, OpenCityColors.BorderColor)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(imageVector = Icons.Default.PhotoCamera, contentDescription = null, tint = OpenCityColors.BrandCyan, modifier = Modifier.size(16.dp))
                            Text("Chụp ảnh", fontSize = 13.sp, color = OpenCityColors.TextMain, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                photo?.let { uri ->
                    Spacer(Modifier.height(10.dp))
                    ReportPhotoPreview(context, uri)
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        color = OpenCityColors.BrandAzureLight,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, OpenCityColors.BrandAzureBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(imageVector = Icons.Default.CheckCircle, contentDescription = null, tint = OpenCityColors.BrandAzure, modifier = Modifier.size(18.dp))
                                Column {
                                    Text(text = "Đã đính kèm ảnh minh chứng", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = OpenCityColors.BrandAzureDark)
                                    Text(text = uri.lastPathSegment ?: "photo.jpg", fontSize = 10.sp, color = OpenCityColors.TextSecondary)
                                }
                            }
                            IconButton(onClick = { photo = null }, modifier = Modifier.size(24.dp)) {
                                Icon(imageVector = Icons.Default.Delete, contentDescription = "Xóa ảnh", tint = OpenCityColors.BrandRedDark, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))

        // Action Buttons Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    val draft = JSONObject()
                        .put("title", title)
                        .put("description", description)
                        .put("category", category)
                        .put("address", address)
                    if (latitude != null && longitude != null) {
                        draft.put("latitude", latitude)
                        draft.put("longitude", longitude)
                    }
                    prefs.edit().putString(DRAFT, draft.toString()).apply()
                    message = "Đã lưu bản nháp vào thiết bị an toàn."
                    isSuccessMessage = true
                },
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, OpenCityColors.BorderColor)
            ) {
                Text("Lưu nháp", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = OpenCityColors.TextSecondary)
            }

            Button(
                onClick = {
                    if (title.trim().length < 5 || description.trim().length < 15 || address.isBlank()) {
                        message = "Vui lòng nhập: Tiêu đề (tối thiểu 5 ký tự), Mô tả (tối thiểu 15 ký tự) và Địa chỉ."
                        isSuccessMessage = false
                    } else {
                        busy = true
                        message = null
                        scope.launch {
                            try {
                                val result = api.createReport(title, description, category, address, latitude, longitude, photo)
                                prefs.edit().remove(DRAFT).apply()
                                onCreated(result.text("id"))
                            } catch (e: Exception) {
                                message = e.message ?: "Không gửi được phản ánh hiện trường. Vui lòng kiểm tra lại."
                                isSuccessMessage = false
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                enabled = !busy && !isRecording && !transcribing && !locating,
                modifier = Modifier.weight(2f).height(52.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = OpenCityColors.BrandAzure)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (busy) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Text("Đang gửi...", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    } else {
                        Icon(imageVector = Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Gửi phản ánh ngay", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(30.dp))
    }
}

private suspend fun currentLocation(context: Context): Pair<Double, Double>? {
    val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!fine && !coarse) return null

    val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    val provider = when {
        fine && manager.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
        manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
        else -> return null
    }

    val last = runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
    if (last != null && System.currentTimeMillis() - last.time < 120_000) {
        return last.latitude to last.longitude
    }

    if (Build.VERSION.SDK_INT < 30) {
        return last?.let { it.latitude to it.longitude }
    }

    return suspendCancellableCoroutine { continuation ->
        val signal = CancellationSignal()
        continuation.invokeOnCancellation { signal.cancel() }
        manager.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(context)) { point ->
            if (continuation.isActive) {
                continuation.resume(point?.let { it.latitude to it.longitude })
            }
        }
    }
}

private suspend fun resolveReportAddress(context: Context, latitude: Double, longitude: Double): String? {
    if (!Geocoder.isPresent()) return null
    val geocoder = Geocoder(context, Locale.forLanguageTag("vi-VN"))
    val result = try {
        if (Build.VERSION.SDK_INT >= 33) {
            suspendCancellableCoroutine<Address?> { continuation ->
                geocoder.getFromLocation(latitude, longitude, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (continuation.isActive) continuation.resume(addresses.firstOrNull())
                    }
                    override fun onError(errorMessage: String?) {
                        if (continuation.isActive) continuation.resume(null)
                    }
                })
            }
        } else {
            withContext(Dispatchers.IO) {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }
    return result?.getAddressLine(0)?.trim()?.takeIf { it.isNotEmpty() && it.length <= 250 }
}

@Composable
private fun ReportPhotoPreview(context: Context, uri: Uri) {
    var enlarged by remember(uri) { mutableStateOf(false) }
    val photo by produceState<Bitmap?>(null, uri) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                if (Build.VERSION.SDK_INT >= 28) {
                    ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                        val largestSide = maxOf(info.size.width, info.size.height)
                        val sample = maxOf(1, (largestSide + 1199) / 1200)
                        decoder.setTargetSampleSize(sample)
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } else {
                    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                    var sample = 1
                    while (maxOf(options.outWidth, options.outHeight) / sample > 1200) sample *= 2
                    options.inJustDecodeBounds = false
                    options.inSampleSize = sample
                    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
                }
            }.getOrNull()
        }
    }
    val bitmap = photo
    if (bitmap != null) {
        val image = remember(bitmap) { bitmap.asImageBitmap() }
        Image(image, "Xem trước ảnh minh chứng",
            Modifier.fillMaxWidth().height(210.dp).clip(RoundedCornerShape(10.dp))
                .background(OpenCityColors.SurfaceBg).clickable(onClickLabel = "Mở ảnh") { enlarged = true },
            contentScale = ContentScale.Fit)
        if (enlarged) {
            AlertDialog(onDismissRequest = { enlarged = false },
                text = { Image(image, "Ảnh minh chứng", Modifier.fillMaxWidth(), contentScale = ContentScale.Fit) },
                confirmButton = { TextButton(onClick = { enlarged = false }) { Text("Đóng") } })
        }
    }
}
