package com.v2ray.ang.ui

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.v2ray.ang.core.CoreServiceManager
import com.v2ray.ang.dto.SubscriptionItem
import com.v2ray.ang.handler.AngConfigManager
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.SettingsManager
import com.v2ray.ang.viewmodel.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    private val requestVpnPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            startV2RayCore()
        } else {
            Toast.makeText(this, "مجوز سیستم‌عامل برای اتصال صادر نشد.", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Sync and initialize core assets and listen broadcasts
        mainViewModel.startListenBroadcast()
        mainViewModel.initAssets(assets)
        mainViewModel.reloadServerList()

        setContent {
            val isCoreRunning by mainViewModel.isRunning.collectAsState(initial = false)

            LiquidGlassVpnApp(
                mainViewModel = mainViewModel,
                isCoreRunning = isCoreRunning,
                onConnectAction = { triggerVpnConnection() },
                onDisconnectAction = { stopV2RayCore() }
            )
        }
    }

    private fun triggerVpnConnection() {
        if (MmkvManager.getSelectServer().isNullOrEmpty()) {
            Toast.makeText(this, "لطفاً ابتدا یک سرور را انتخاب کنید یا بسازید", Toast.LENGTH_SHORT).show()
            return
        }

        if (SettingsManager.isVpnMode()) {
            val intent = VpnService.prepare(this)
            if (intent == null) {
                startV2RayCore()
            } else {
                requestVpnPermission.launch(intent)
            }
        } else {
            startV2RayCore()
        }
    }

    private fun startV2RayCore() {
        CoreServiceManager.startVService(this)
    }

    private fun stopV2RayCore() {
        CoreServiceManager.stopVService(this)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassVpnApp(
    mainViewModel: MainViewModel,
    isCoreRunning: Boolean,
    onConnectAction: () -> Unit,
    onDisconnectAction: () -> Unit
) {
    var isPersian by remember { mutableStateOf(true) }
    val layoutDirection = if (isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr
    
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Observe dynamic dynamic groups loaded straight from View Model state
    val realGroups = mainViewModel.subscriptionsList
    var searchQuery by remember { mutableStateOf("") }
    
    // Live cache configurations loaded from storage cache
    val activeConfigs = mainViewModel.serversCache
    var selectedServerGuid by remember { mutableStateOf(MmkvManager.getSelectServer().orEmpty()) }

    val filteredConfigs = activeConfigs.filter {
        it.remarks.contains(searchQuery, ignoreCase = true)
    }

    var showImportDialog by remember { mutableStateOf(false) }
    var importTab by remember { mutableStateOf(0) } // 0: Single, 1: Sub

    var inputRemarks by remember { mutableStateOf("") }
    var inputAddress by remember { mutableStateOf("") }
    var subNameInput by remember { mutableStateOf("") }
    var subUrlInput by remember { mutableStateOf("") }

    var showLoadingOverlay by remember { mutableStateOf(false) }

    val clipboardManager = androidx.compose.ui.platform.LocalClipboardManager.current
    var clipboardTextState by remember { mutableStateOf("") }

    LaunchedEffect(showImportDialog) {
        if (showImportDialog) {
            try {
                val clipText = clipboardManager.getText()?.text.orEmpty().trim()
                clipboardTextState = clipText
                if (clipText.isNotEmpty()) {
                    if (clipText.startsWith("http://", ignoreCase = true) || clipText.startsWith("https://", ignoreCase = true)) {
                        subUrlInput = clipText
                        importTab = 1
                    } else if (clipText.startsWith("vmess://", ignoreCase = true) || 
                               clipText.startsWith("vless://", ignoreCase = true) || 
                               clipText.startsWith("ss://", ignoreCase = true) || 
                               clipText.startsWith("trojan://", ignoreCase = true)) {
                        inputAddress = clipText
                        importTab = 0
                    }
                }
            } catch (e: java.lang.Exception) {
                // Ignore any system clipboard reading issues
            }
        }
    }

    val localizedMap = remember(isPersian) {
        if (isPersian) {
            mapOf(
                "title" to "کلاینت اختصاصی V2Ray",
                "subtitle" to "پوسته خام و بهینه‌سازی شده شیشه‌ای",
                "connected" to "ارتباط امن برقرار شد",
                "not_connected" to "آزاد / بدون اتصال",
                "search_placeholder" to "جستجوی سرورها...",
                "add_manual" to "افزودن کانفیگ / سابکریپشن",
                "remarks" to "نام نمایشی سرور (اختیاری)",
                "address" to "آدرس کانفیگ (Vmess / Vless / Trojan)",
                "add_confirm" to "افزودن و ذخیره",
                "cancel" to "انصراف",
                "lang_toggle" to "English",
                "empty_tip" to "لیست سرورها خالی است. برای افزودن دکمه + بالای لیست را لمس کنید.",
                "ping_all" to "پینگ همگانی",
                "auto_select" to "اتصال هوشمند"
            )
        } else {
            mapOf(
                "title" to "V2Ray VPN Engine",
                "subtitle" to "Clean Glassmorphism Client",
                "connected" to "Secure Tunnel Active",
                "not_connected" to "Disconnected",
                "search_placeholder" to "Search routing nodes...",
                "add_manual" to "Add Node or Subscription",
                "remarks" to "Remarks name (Optional)",
                "address" to "Server URI Address / JSON",
                "add_confirm" to "Add Config",
                "cancel" to "Dismiss",
                "lang_toggle" to "فارسی",
                "empty_tip" to "Server list is empty. Tap the + icon above to import nodes.",
                "ping_all" to "Ping All",
                "auto_select" to "Best Ping"
            )
        }
    }

    CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFFD1D5DB)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFF93C5FD).copy(alpha = 0.65f), Color.Transparent),
                                center = Offset(size.width * 0.85f, size.height * 0.05f),
                                radius = size.width * 0.8f
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.05f),
                            radius = size.width * 0.8f
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color(0xFFFCA5A1).copy(alpha = 0.65f), Color.Transparent),
                                center = Offset(size.width * 0.15f, size.height * 0.95f),
                                radius = size.width * 0.8f
                            ),
                            center = Offset(size.width * 0.15f, size.height * 0.95f),
                            radius = size.width * 0.8f
                        )
                    }
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                ) {
                    // Header App Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = localizedMap["title"] ?: "",
                                style = TextStyle(
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF1F2937),
                                    shadow = Shadow(color = Color(0x30000000), offset = Offset(0f, 1f), blurRadius = 3f)
                                )
                            )
                            Text(
                                text = localizedMap["subtitle"] ?: "",
                                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4B5563))
                            )
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.4f))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                .clickable { isPersian = !isPersian }
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = localizedMap["lang_toggle"] ?: "",
                                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                            )
                        }
                    }

                    // Large Glass Connection Toggle Ring Component
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(32.dp))
                                .background(Color.White.copy(alpha = 0.3f))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(32.dp))
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(170.dp)
                            ) {
                                val infiniteTransition = rememberInfiniteTransition(label = "halo")
                                val animatedPulse by infiniteTransition.animateFloat(
                                    initialValue = 1.0f,
                                    targetValue = 1.18f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(1300, easing = EaseInOutBack),
                                        repeatMode = RepeatMode.Reverse
                                    ),
                                    label = "scale"
                                )
                                
                                val activeHaloColor = if (isCoreRunning) Color(0xFF10B981) else Color.White
                                
                                Box(
                                    modifier = Modifier
                                        .size(140.dp)
                                        .scale(animatedPulse)
                                        .blur(14.dp)
                                        .background(activeHaloColor.copy(alpha = 0.25f), shape = CircleShape)
                                )

                                Box(
                                    modifier = Modifier
                                        .size(130.dp)
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.82f), Color.White.copy(alpha = 0.45f))))
                                        .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                        .clickable {
                                            if (isCoreRunning) onDisconnectAction() else onConnectAction()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(64.dp)
                                            .clip(CircleShape)
                                            .background(if (isCoreRunning) Color(0xFF10B981) else Color(0xFFEF4444)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isCoreRunning) Icons.Default.Check else Icons.Default.PlayArrow,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(32.dp)
                                        )
                                    }
                                    
                                    Text(
                                        text = if (isCoreRunning) "CONNECTED" else "DISCONNECTED",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.sp,
                                        color = Color(0xFF1F2937),
                                        modifier = Modifier.padding(top = 90.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isCoreRunning) Color(0xFF10B981).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.25f))
                                    .padding(horizontal = 14.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(8.dp).background(if (isCoreRunning) Color(0xFF10B981) else Color(0xFFEF4444), CircleShape))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isCoreRunning) (localizedMap["connected"] ?: "") else (localizedMap["not_connected"] ?: ""),
                                    color = Color(0xFF1F2937), fontSize = 12.sp, fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Simplified dynamic subscriptions row matching the exact tab structures requested
                    if (realGroups.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color.White.copy(alpha = 0.3f))
                                .border(1.dp, Color.White.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                                .padding(5.dp)
                        ) {
                            LazyRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                items(realGroups.size) { index ->
                                    val group = realGroups[index]
                                    val groupIsSelected = group.id == mainViewModel.activeSubId
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (groupIsSelected) Color.White.copy(alpha = 0.65f) else Color.Transparent)
                                            .clickable { 
                                                mainViewModel.activeSubId = group.id
                                                mainViewModel.reloadServerList()
                                            }
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = if (group.id == "sub-all" && isPersian) "همه سرورها" else group.remarks,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1F2937)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Actions Row - Search, Add Node, Pin All, Smart Connect
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text(localizedMap["search_placeholder"] ?: "", fontSize = 13.sp) },
                            leadingIcon = { Icon(Icons.Default.Search, null, modifier = Modifier.size(18.dp)) },
                            modifier = Modifier.weight(1f).height(48.dp),
                            shape = RoundedCornerShape(16.dp),
                            singleLine = true,
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = Color.White.copy(alpha = 0.5f),
                                unfocusedContainerColor = Color.White.copy(alpha = 0.3f),
                                focusedIndicatorColor = Color(0xFF3B82F6),
                                unfocusedIndicatorColor = Color.Transparent
                            )
                        )

                        // Add '+' button
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.4f))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                .clickable { showImportDialog = true },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Add, null, tint = Color(0xFF1D4ED8), modifier = Modifier.size(24.dp))
                        }

                        // Ping All button
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.4f))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                .clickable { 
                                    mainViewModel.testAllPings()
                                    Toast.makeText(context, if (isPersian) "شروع تست پینگ دسته‌ای..." else "Batch ping started...", Toast.LENGTH_SHORT).show()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Refresh, null, tint = Color(0xFF047857), modifier = Modifier.size(22.dp))
                        }

                        // Load Balancing / Smart Auto Connect Best Server
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.4f))
                                .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                                .clickable {
                                    Toast.makeText(context, if (isPersian) "یافتن بهینه‌ترین مسیر اتصال..." else "Sensing best router delay...", Toast.LENGTH_SHORT).show()
                                    mainViewModel.autoConnectBest { bestGuid ->
                                        selectedServerGuid = bestGuid
                                        Toast.makeText(context, if (isPersian) "بهترین سرور پینگ پایین انتخاب گردید!" else "Best latency routing selected!", Toast.LENGTH_LONG).show()
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Star, null, tint = Color(0xFFD97706), modifier = Modifier.size(22.dp))
                        }
                    }

                    // Servers Configuration List view
                    if (filteredConfigs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = localizedMap["empty_tip"] ?: "",
                                style = TextStyle(
                                    color = Color(0xFF4B5563),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredConfigs) { config ->
                                val isSelected = config.guid == selectedServerGuid
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (isSelected) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.25f))
                                        .border(1.5.dp, if (isSelected) Color(0xFF3B82F6) else Color.Transparent, RoundedCornerShape(18.dp))
                                        .clickable { 
                                            selectedServerGuid = config.guid
                                            MmkvManager.setSelectServer(config.guid)
                                        }
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier.size(36.dp).background(Color(0xFF3B82F6).copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(config.configType.name.take(2), fontWeight = FontWeight.Bold, fontSize = 11.sp, color = Color(0xFF1D4ED8))
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = config.remarks, 
                                                fontWeight = FontWeight.Bold, 
                                                fontSize = 14.sp, 
                                                color = Color(0xFF1F2937),
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "${config.configAddress} : ${config.configPort}", 
                                                fontSize = 11.sp, 
                                                color = Color(0xFF4B5563),
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    
                                    // Individual Interactive Ping Module
                                    val pingResult = mainViewModel.pingResults[config.guid]
                                    val isTestingPing = mainViewModel.testingPing[config.guid] ?: false

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    when {
                                                        isTestingPing -> Color.LightGray.copy(alpha = 0.3f)
                                                        pingResult == null -> Color.White.copy(alpha = 0.35f)
                                                        pingResult.contains("ms") -> Color(0xFF10B981).copy(alpha = 0.15f)
                                                        else -> Color(0xFFEF4444).copy(alpha = 0.15f)
                                                    }
                                                )
                                                .clickable { 
                                                    mainViewModel.testPing(config.guid, config.configAddress, config.configPort)
                                                }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (isTestingPing) {
                                                CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.5.dp, color = Color(0xFF1D4ED8))
                                            } else {
                                                Text(
                                                    text = pingResult ?: "⚡ Test",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = when {
                                                        pingResult == null -> Color(0xFF1F2937)
                                                        pingResult.contains("ms") -> Color(0xFF047857)
                                                        else -> Color(0xFFB91C1C)
                                                    }
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(10.dp))

                                        Box(
                                            modifier = Modifier.size(18.dp).border(2.dp, if (isSelected) Color(0xFF1D4ED8) else Color.Gray, CircleShape).padding(3.dp)
                                        ) {
                                            if (isSelected) Box(modifier = Modifier.fillMaxSize().background(Color(0xFF1D4ED8), CircleShape))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Loading cover overlay dialog
                if (showLoadingOverlay) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.4f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CircularProgressIndicator(color = Color(0xFF3B82F6))
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = if (isPersian) "در حال بارگیری اطلاعات..." else "Processing download...", 
                                    fontWeight = FontWeight.Bold, 
                                    fontSize = 13.sp,
                                    color = Color(0xFF1F2937)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Adaptive Dialog with Import Tabs
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { 
                Text(
                    text = localizedMap["add_manual"] ?: "", 
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp
                ) 
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // Two segment selector tabs
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Gray.copy(alpha = 0.15f))
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (importTab == 0) Color.White else Color.Transparent)
                                .clickable { importTab = 0 }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isPersian) "کانفیگ منفرد" else "Single Node",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F2937)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (importTab == 1) Color.White else Color.Transparent)
                                .clickable { importTab = 1 }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isPersian) "لینک سابکریپشن" else "Subscription",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F2937)
                            )
                        }
                    }

                    // Smart auto-paste quick import banner
                    if (clipboardTextState.isNotEmpty()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        showLoadingOverlay = true
                                        val result = mainViewModel.importFromText(
                                            clipboardTextState, 
                                            subNameInput.ifEmpty { if (isPersian) "اشتراک هوشمند کلیپ‌بورد" else "Smart Clipboard Sub" }
                                        )
                                        showLoadingOverlay = false
                                        withContext(Dispatchers.Main) {
                                            if (result.isSuccess) {
                                                Toast.makeText(
                                                    context, 
                                                    if (isPersian) "با موفقیت ${result.getOrNull()} سرور افزوده شد!" else "Successfully imported ${result.getOrNull()} nodes!", 
                                                    Toast.LENGTH_LONG
                                                ).show()
                                                showImportDialog = false
                                            } else {
                                                Toast.makeText(
                                                    context, 
                                                    if (isPersian) "فرمت نامعتبر در کلیپ‌بورد" else "Invalid format in clipboard", 
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                },
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFEFF6FF)),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(Color(0xFF2563EB).copy(alpha = 0.15f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add, 
                                        contentDescription = null, 
                                        tint = Color(0xFF1D4ED8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (isPersian) "📋 درون‌ریزی فوری و خودکار از کلیپ‌بورد" else "📋 Instant Auto-Import from Clipboard",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        color = Color(0xFF1D4ED8)
                                    )
                                    Text(
                                        text = if (clipboardTextState.length > 32) "${clipboardTextState.take(32)}..." else clipboardTextState,
                                        fontSize = 10.sp,
                                        color = Color.Gray,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (importTab == 0) {
                        OutlinedTextField(
                            value = inputRemarks,
                            onValueChange = { inputRemarks = it },
                            label = { Text(if (isPersian) "نام نمایشی (اختیاری)" else "Remarks (Optional)") },
                            placeholder = { Text("e.g. Frankfurt VMESS") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = inputAddress,
                            onValueChange = { inputAddress = it },
                            label = { Text(if (isPersian) "آدرس سرور یا لینک کامل" else "URI config / server address") },
                            placeholder = { Text("vmess://... or host:port") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            trailingIcon = {
                                TextButton(
                                    onClick = {
                                        try {
                                            val txt = clipboardManager.getText()?.text.orEmpty().trim()
                                            if (txt.isNotEmpty()) {
                                                inputAddress = txt
                                                Toast.makeText(context, if (isPersian) "جایگذاری شد!" else "Pasted!", Toast.LENGTH_SHORT).show()
                                            }
                                        } catch (e: Exception) {}
                                    }
                                ) {
                                    Text(if (isPersian) "جایگذاری" else "Paste", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                }
                            }
                        )
                    } else {
                        OutlinedTextField(
                            value = subNameInput,
                            onValueChange = { subNameInput = it },
                            label = { Text(if (isPersian) "نام سابکریپشن" else "Subscription Title") },
                            placeholder = { Text("e.g. VIP List") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        OutlinedTextField(
                            value = subUrlInput,
                            onValueChange = { subUrlInput = it },
                            label = { Text(if (isPersian) "لینک اشتراک (HTTP)" else "Subscription URL Link") },
                            placeholder = { Text("https://example.com/sub") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            trailingIcon = {
                                TextButton(
                                    onClick = {
                                        try {
                                            val txt = clipboardManager.getText()?.text.orEmpty().trim()
                                            if (txt.isNotEmpty()) {
                                                subUrlInput = txt
                                                Toast.makeText(context, if (isPersian) "جایگذاری شد!" else "Pasted!", Toast.LENGTH_SHORT).show()
                                            }
                                        } catch (e: Exception) {}
                                    }
                                ) {
                                    Text(if (isPersian) "جایگذاری" else "Paste", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1D4ED8))
                                }
                            }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (importTab == 0) {
                            if (inputAddress.isNotEmpty()) {
                                mainViewModel.importConfigDirectly(inputRemarks, inputAddress)
                                Toast.makeText(context, if (isPersian) "کانفینگ با موفقیت ذخیره شد!" else "Configuration saved successfully!", Toast.LENGTH_SHORT).show()
                                showImportDialog = false
                                inputRemarks = ""
                                inputAddress = ""
                            }
                        } else {
                            if (subUrlInput.isNotEmpty()) {
                                scope.launch {
                                    showLoadingOverlay = true
                                    val result = mainViewModel.importSubUrl(
                                        subNameInput.ifEmpty { if (isPersian) "اشتراک فرعی" else "New Sub" }, 
                                        subUrlInput
                                    )
                                    showLoadingOverlay = false
                                    withContext(Dispatchers.Main) {
                                        if (result.isSuccess) {
                                            Toast.makeText(context, if (isPersian) "اشتراک با ${result.getOrNull()} سرور افزوده شد!" else "Subscription added with ${result.getOrNull()} servers!", Toast.LENGTH_LONG).show()
                                            showImportDialog = false
                                            subNameInput = ""
                                            subUrlInput = ""
                                        } else {
                                            Toast.makeText(context, (if (isPersian) "خطا در دریافت اشتراک:" else "Error fetching sub:") + " " + result.exceptionOrNull()?.message, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D4ED8))
                ) { 
                    Text(localizedMap["add_confirm"] ?: "") 
                }
            },
            dismissButton = { 
                TextButton(onClick = { showImportDialog = false }) { 
                    Text(localizedMap["cancel"] ?: "") 
                } 
            }
        )
    }
}
