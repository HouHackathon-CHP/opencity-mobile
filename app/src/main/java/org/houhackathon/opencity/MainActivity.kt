/* Copyright 2026 HouHackathon-CHP

 Licensed under the Apache License, Version 2.0 (the "License");
 you may not use this file except in compliance with the License.
 You may obtain a copy of the License at

     http://www.apache.org/licenses/LICENSE-2.0

 Unless required by applicable law or agreed to in writing, software
 distributed under the License is distributed on an "AS IS" BASIS,
 WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 See the License for the specific language governing permissions and
 limitations under the License. */

package org.houhackathon.opencity



import android.os.Bundle

import androidx.activity.ComponentActivity

import androidx.activity.compose.BackHandler

import androidx.activity.compose.setContent

import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.animation.*

import androidx.compose.foundation.BorderStroke

import androidx.compose.foundation.background

import androidx.compose.foundation.clickable

import androidx.compose.foundation.layout.*

import androidx.compose.foundation.shape.CircleShape

import androidx.compose.foundation.shape.RoundedCornerShape

import androidx.compose.material.icons.Icons

import androidx.compose.material.icons.automirrored.filled.ArrowBack

import androidx.compose.material.icons.automirrored.filled.Article

import androidx.compose.material.icons.automirrored.filled.List

import androidx.compose.material.icons.filled.AccountCircle

import androidx.compose.material.icons.filled.Home

import androidx.compose.material.icons.filled.Map

import androidx.compose.material.icons.filled.Notifications

import androidx.compose.material.icons.filled.Person

import androidx.compose.material.icons.filled.Speed

import androidx.compose.material3.*

import androidx.compose.runtime.*

import androidx.compose.ui.Alignment

import androidx.compose.ui.Modifier

import androidx.compose.ui.draw.clip

import androidx.compose.ui.draw.shadow

import androidx.compose.ui.graphics.Color

import androidx.compose.ui.platform.LocalContext

import androidx.compose.ui.text.font.FontWeight

import androidx.compose.ui.unit.dp

import androidx.compose.ui.unit.sp



class MainActivity : ComponentActivity() {

    private val auth by lazy { AuthManager(this) }

    private val api by lazy { ApiClient(this, auth) }

    private var authMessage by mutableStateOf<String?>(null)

    private val signIn = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->

        auth.completeSignIn(result.data) { authMessage = it }

    }

    private val registerLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->

        auth.completeSignIn(result.data) { authMessage = it }

    }



    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        setContent {

            OpenCityApp(

                auth = auth,

                api = api,

                login = {

                    authMessage = null

                    signIn.launch(auth.signInIntent())

                },

                register = {

                    authMessage = null

                    registerLauncher.launch(auth.registerIntent())

                },

                authMessage = authMessage,

                clearAuthMessage = { authMessage = null }

            )

        }

    }



    override fun onDestroy() {

        auth.close()

        super.onDestroy()

    }

}



@OptIn(ExperimentalMaterial3Api::class)

@Composable

private fun OpenCityApp(

    auth: AuthManager,

    api: ApiClient,

    login: () -> Unit,

    register: () -> Unit,

    authMessage: String?,

    clearAuthMessage: () -> Unit

) {

    var page by remember { mutableStateOf("home") }

    var detailId by remember { mutableStateOf("") }

    var detailKind by remember { mutableStateOf("") }

    var detailReturnPage by remember { mutableStateOf("reports") }

    var revision by remember { mutableIntStateOf(0) }

    var notificationReturnPage by remember { mutableStateOf("home") }

    var unreadNotifications by remember { mutableIntStateOf(0) }

    var guestMode by remember { mutableStateOf(true) }

    val signedIn = auth.signedIn

    val rootPages = setOf("home", "reports", "news", "map", "account")

    val backStack = remember { mutableStateListOf<String>() }

    fun navigateTo(target: String) {

        if (target == page) return

        if (target in rootPages) {

            backStack.clear()

        } else {

            backStack.add(page)

        }

        page = target

    }

    fun navigateBack() {

        if (backStack.isNotEmpty()) {

            page = backStack.removeAt(backStack.lastIndex)

        } else if (page !in rootPages) {

            page = "home"

        }

    }

    BackHandler(enabled = page !in rootPages || backStack.isNotEmpty()) {

        navigateBack()

    }



    val tabs = listOf(

        Triple("home", "Khám phá", Icons.Default.Home),

        Triple("reports", "Phản ánh", Icons.AutoMirrored.Filled.List),

        Triple("news", "Tin tức", Icons.AutoMirrored.Filled.Article),

        Triple("map", "Bản đồ", Icons.Default.Map),

        Triple("account", "Tài khoản", Icons.Default.AccountCircle)

    )



    LaunchedEffect(signedIn, page, revision) {

        unreadNotifications = if (signedIn) runCatching {

            api.list("/notifications").count { it.text("read_at").isBlank() }

        }.getOrDefault(0) else 0

    }



    OpenCityTheme {

        Scaffold(

            topBar = {

                Surface(

                    color = OpenCityColors.CardBg,

                    shadowElevation = 0.dp,

                    modifier = Modifier.fillMaxWidth()

                ) {

                    Row(

                        modifier = Modifier

                            .fillMaxWidth()

                            .statusBarsPadding()

                            .padding(

                                start = if (page in rootPages) 14.dp else 4.dp,

                                end = 12.dp,

                                top = 6.dp,

                                bottom = 6.dp

                            ),

                        verticalAlignment = Alignment.CenterVertically,

                        horizontalArrangement = Arrangement.SpaceBetween

                    ) {

                        if (page in rootPages) {

                            OpenCityLogo(size = 32.dp, showSubtitle = true)



                            // Notification inbox and profile shortcuts

                            Row(verticalAlignment = Alignment.CenterVertically) {

                                if (signedIn) {

                                    IconButton(onClick = {

                                        notificationReturnPage = page

                                        page = "notifications"

                                    }) {

                                        BadgedBox(badge = {

                                            if (unreadNotifications > 0) Badge {

                                                Text(if (unreadNotifications > 99) "99+" else "$unreadNotifications")

                                            }

                                        }) {

                                            Icon(Icons.Default.Notifications, contentDescription = "Thông báo",

                                                tint = OpenCityColors.BrandAzure)

                                        }

                                    }

                                }

                            Box(

                                modifier = Modifier

                                    .size(38.dp)

                                    .clip(CircleShape)

                                    .background(OpenCityColors.BrandAzureLight)

                                    .clickable { page = "account" },

                                contentAlignment = Alignment.Center

                            ) {

                                Icon(

                                    imageVector = Icons.Default.Person,

                                    contentDescription = "Tài khoản",

                                    tint = OpenCityColors.BrandAzure,

                                    modifier = Modifier.size(20.dp)

                                )

                            }

                            }

                        } else {

                            Row(

                                verticalAlignment = Alignment.CenterVertically,

                                horizontalArrangement = Arrangement.spacedBy(8.dp)

                            ) {

                                IconButton(

                                    onClick = {

                                        if (page == "detail" && detailReturnPage.isNotBlank() && detailReturnPage != "reports") {

                                            val ret = detailReturnPage

                                            detailReturnPage = "reports"

                                            page = ret

                                        } else {

                                            navigateBack()

                                        }

                                    }

                                ) {

                                    Icon(

                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,

                                        contentDescription = "Quay lại",

                                        tint = OpenCityColors.TextMain

                                    )

                                }

                                Text(

                                    text = pageTitle(page, detailKind),

                                    style = MaterialTheme.typography.titleMedium,

                                    fontWeight = FontWeight.ExtraBold,

                                    color = OpenCityColors.TextMain

                                )

                            }

                        }

                    }

                }

            },

            bottomBar = {

                if (page in rootPages) {

                    NavigationBar(

                        containerColor = OpenCityColors.CardBg,

                        tonalElevation = 2.dp,

                        modifier = Modifier

                    ) {

                        tabs.forEach { (key, label, icon) ->

                            val isSelected = page == key

                            NavigationBarItem(

                                selected = isSelected,

                                onClick = { navigateTo(key) },

                                icon = {

                                    Icon(

                                        imageVector = icon,

                                        contentDescription = label,

                                        tint = if (isSelected) OpenCityColors.BrandAzure else OpenCityColors.TextMuted

                                    )

                                },

                                label = {

                                    Text(

                                        text = label,

                                        fontSize = 11.sp,

                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,

                                        color = if (isSelected) OpenCityColors.BrandAzure else OpenCityColors.TextMuted

                                    )

                                },

                                colors = NavigationBarItemDefaults.colors(

                                    indicatorColor = OpenCityColors.BrandAzureLight

                                )

                            )

                        }

                    }

                }

            }

        ) { padding ->

            Column(

                modifier = Modifier

                    .fillMaxSize()

                    .background(OpenCityColors.SurfaceBg)

                    .padding(padding)

            ) {

                // Auth Feedback Notification Banner

                authMessage?.let { msg ->

                    Surface(

                        color = OpenCityColors.BrandAmberLight,

                        shape = RoundedCornerShape(12.dp),

                        modifier = Modifier

                            .fillMaxWidth()

                            .padding(horizontal = 16.dp, vertical = 8.dp)

                    ) {

                        Row(

                            modifier = Modifier

                                .fillMaxWidth()

                                .padding(12.dp),

                            horizontalArrangement = Arrangement.SpaceBetween,

                            verticalAlignment = Alignment.CenterVertically

                        ) {

                            Text(

                                text = msg,

                                modifier = Modifier.weight(1f),

                                color = OpenCityColors.BrandAmberDark,

                                fontSize = 13.sp,

                                fontWeight = FontWeight.Medium

                            )

                            TextButton(onClick = clearAuthMessage) {

                                Text("Đóng", color = OpenCityColors.BrandAmberDark, fontWeight = FontWeight.Bold)

                            }

                        }

                    }

                }



                // Main Navigation Routing

                val publicPage = guestMode || page in setOf(

                    "home", "news", "hotlines", "catalog", "account", "bus-network", "air-quality", "traffic-simulation", "green-route",

                    "digital-wards", "communications", "community-groups", "surveys", "business-feedback"

                ) || (page == "detail" && detailKind in setOf("bulletin", "communication", "survey"))

                if (!signedIn && !publicPage) {

                    WelcomeScreen(

                        login = login,

                        register = register,

                        onExplore = { guestMode = true },

                        modifier = Modifier.fillMaxSize()

                    )

                } else {

                    when (page) {

                        "home" -> HomeScreen(

                            api = api,

                            revision = revision,

                            signedIn = signedIn,

                            onNavigate = { navigateTo(it) },

                            onDetail = { kind, id ->

                                detailKind = kind

                                detailId = id

                                page = "detail"

                            }

                        )

                        "reports" -> ListScreen(

                            api = api,

                            path = "/reports",

                            title = "Phản ánh hiện trường",

                            revision = revision,

                            onLogin = login,

                            onRegister = register,

                            onClick = {

                                detailKind = "report"

                                detailId = it

                                page = "detail"

                            },

                            action = {

                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {

                                    Button(

                                        onClick = { page = "new-report" },

                                        colors = ButtonDefaults.buttonColors(containerColor = OpenCityColors.BrandAzure),

                                        shape = RoundedCornerShape(14.dp),

                                        modifier = Modifier.fillMaxWidth()

                                    ) {

                                        Text("+ Gửi phản ánh hiện trường mới", fontWeight = FontWeight.Bold)

                                    }

                                }

                            }

                        )

                        "news" -> ListScreen(

                            api = api,

                            path = "/bulletins",

                            title = "Tin tức & cảnh báo",

                            revision = revision,

                            onClick = {

                                detailKind = "bulletin"

                                detailId = it

                                page = "detail"

                            }

                        )

                        "surveys" -> ListScreen(

                            api = api,

                            path = "/surveys",

                            title = "Khảo sát ý kiến cư dân",

                            revision = revision,

                            onLogin = login,

                            onRegister = register,

                            onClick = {

                                detailKind = "survey"

                                detailId = it

                                page = "detail"

                            }

                        )

                        "appointments" -> if (!signedIn) {

                            AuthRequiredScreen(

                                title = "Đăng nhập để đặt lịch tiếp công dân",

                                description = "Xác thực tài khoản công dân DX-OS để đăng ký lịch hẹn và nhận thông báo xác nhận.",

                                onLogin = login,

                                onRegister = register,

                                onBack = { navigateBack() }

                            )

                        } else {

                            AppointmentsScreen(api = api, revision = revision)

                        }

                        "administrative-feedback" -> if (!signedIn) {

                            AuthRequiredScreen(

                                title = "Đăng nhập để gửi phản ánh thủ tục",

                                description = "Đăng nhập tài khoản công dân DX-OS để gửi góp ý về thủ tục hành chính và theo dõi phản hồi.",

                                onLogin = login,

                                onRegister = register,

                                onBack = { navigateBack() }

                            )

                        } else {

                            AdministrativeFeedbackScreen(api = api, revision = revision)

                        }

                        "business-feedback" -> BusinessFeedbackScreen(

                            api = api,

                            revision = revision,

                            signedIn = signedIn,

                            onLogin = login,

                            onBack = { navigateBack() }

                        )

                        "air-quality" -> AirQualityScreen(api = api, revision = revision, onOpenGreenRoute = { navigateTo("green-route") })

                        "traffic-simulation" -> TrafficSimulationScreen(api = api, revision = revision)

                        "green-route" -> GreenRouteScreen(api = api, revision = revision)

                        "parking" -> ParkingScreen(api = api, revision = revision)

                        "healthcare" -> HealthcareScreen(api = api, revision = revision, initialCategory = "all")

                        "education" -> EducationScreen(api = api, revision = revision)

                        "tourism" -> TourismScreen(api = api, revision = revision)

                        "find-bus" -> BusNetworkScreen(api = api, revision = revision, initialTab = "plan")

                        "bus-routes" -> BusNetworkScreen(api = api, revision = revision, initialTab = "routes")

                        "hotlines" -> HotlinesScreen(api = api, revision = revision)

                        "communications" -> ListScreen(api = api, path = "/communications", title = "Thông tin truyền thông", revision = revision,

                            onClick = { detailKind = "communication"; detailId = it; page = "detail" })

                        "community-groups" -> if (!signedIn) {

                            AuthRequiredScreen(

                                title = "Đăng nhập để tham gia nhóm cộng đồng",

                                description = "Đăng nhập tài khoản công dân DX-OS để kết nối và trao đổi cùng cộng đồng dân cư tại khu vực của bạn.",

                                onLogin = login,

                                onRegister = register,

                                onBack = { navigateBack() }

                            )

                        } else {

                            CommunityGroupsScreen(api = api, revision = revision)

                        }

                        "social-feedback" -> if (!signedIn) {

                            AuthRequiredScreen(

                                title = "Đăng nhập để tham gia góp ý, phản biện",

                                description = "Đăng nhập tài khoản công dân DX-OS để đóng góp ý kiến vào các dự thảo và chủ trương đô thị.",

                                onLogin = login,

                                onRegister = register,

                                onBack = { navigateBack() }

                            )

                        } else {

                            SocialFeedbackScreen(api = api, revision = revision)

                        }

                        "digital-wards" -> DigitalWardScreen(api = api, revision = revision, onNavigate = { page = it })

                        "map" -> MapScreen(

                            api = api,

                            revision = revision,

                            onDetail = { kind, id ->

                                detailKind = kind

                                detailId = id

                                page = "detail"

                            },

                            onNavigate = { navigateTo(it) }

                        )

                        "account" -> AccountScreen(

                            signedIn = signedIn,

                            userName = auth.userName,

                            roleBadge = auth.roleBadge,

                            roleTitle = auth.roleTitle,

                            login = login,

                            register = register,

                            onLogout = {

                                auth.signOut()

                                page = "home"

                            },

                            onSurveys = { navigateTo("surveys") },

                            onCatalog = { navigateTo("catalog") },

                            onBusinessFeedback = { navigateTo("business-feedback") }

                        )

                        "catalog" -> CatalogScreen(

                            signedIn = signedIn,

                            onBack = { navigateBack() },

                            onNavigate = { navigateTo(it) },

                            onLogin = login,

                            onRegister = register

                        )

                        "notifications" -> if (!signedIn) {

                            AuthRequiredScreen(

                                title = "Đăng nhập để xem thông báo",

                                description = "Đăng nhập tài khoản công dân DX-OS để nhận thông báo tiến độ phản ánh và tin tức cá nhân hóa.",

                                onLogin = login,

                                onRegister = register,

                                onBack = { page = notificationReturnPage }

                            )

                        } else {

                            NotificationsScreen(

                                api = api,

                                revision = revision,

                                onReport = { id ->

                                    detailKind = "report"

                                    detailId = id

                                    revision++

                                    page = "detail"

                                }

                            )

                        }

                        "new-report" -> if (!signedIn) {

                            AuthRequiredScreen(

                                title = "Đăng nhập để gửi phản ánh hiện trường",

                                description = "Cần tài khoản công dân DX-OS để gửi hình ảnh, vị trí sự cố và theo dõi tiến độ xử lý.",

                                onLogin = login,

                                onRegister = register,

                                onBack = { navigateBack() }

                            )

                        } else {

                            NewReportScreen(

                                api = api,

                                context = LocalContext.current,

                                onCreated = { id ->

                                    detailKind = "report"

                                    detailId = id

                                    revision++

                                    page = "detail"

                                }

                            )

                        }

                        "detail" -> DetailScreen(

                            api = api,

                            kind = detailKind,

                            id = detailId,

                            revision = revision,

                            onLogin = login,

                            onRegister = register,

                            onBack = {

                                page = if (detailReturnPage.isNotBlank() && detailReturnPage != "reports") {

                                    val ret = detailReturnPage

                                    detailReturnPage = "reports"

                                    ret

                                } else when (detailKind) {

                                    "report" -> "reports"

                                    "bulletin" -> "news"

                                    "communication" -> "communications"

                                    else -> "surveys"

                                }

                            },

                            onChanged = { revision++ }

                        )

                    }

                }

            }

        }

    }

}



private fun pageTitle(page: String, detailKind: String = ""): String = when (page) {

    "reports" -> "Hồ sơ phản ánh"

    "news" -> "Tin tức & Cảnh báo"

    "map" -> "Bản đồ đô thị số"

    "account" -> "Tài khoản công dân"

    "surveys" -> "Khảo sát ý kiến"

    "appointments" -> "Tiếp công dân"

    "administrative-feedback" -> "Phản ánh thủ tục hành chính"

    "business-feedback" -> "Doanh nghiệp kiến nghị"

    "air-quality" -> "Chất lượng không khí AQI"

    "traffic-simulation" -> "Mô phỏng giao thông SUMO"

    "green-route" -> "Lộ trình xanh (AQI)"

    "parking" -> "Bãi đỗ xe"

    "healthcare" -> "Y tế & Cấp cứu"

    "education" -> "Giáo dục & Trường học"

    "tourism" -> "Du lịch & Di tích"

    "find-bus" -> "Mạng lưới xe buýt"

    "bus-routes" -> "Mạng lưới xe buýt"

    "hotlines" -> "Đường dây nóng"

    "communications" -> "Thông tin truyền thông"

    "community-groups" -> "Nhóm cộng đồng"

    "social-feedback" -> "Góp ý xã hội"

    "digital-wards" -> "Xã/phường số"

    "new-report" -> "Tạo phản ánh mới"

    "catalog" -> "Danh mục dịch vụ"

    "notifications" -> "Thông báo"

    "detail" -> when (detailKind) {

        "report" -> "Chi tiết phản ánh"

        "bulletin" -> "Chi tiết bản tin"

        "communication" -> "Thông tin truyền thông"

        "survey" -> "Biểu quyết khảo sát"

        else -> "Chi tiết"

    }

    else -> "OpenCity"

}

