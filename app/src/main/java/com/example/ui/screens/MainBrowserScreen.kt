package com.example.ui.screens

import android.app.Activity
import android.view.WindowManager
import android.webkit.WebView
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.scale
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Bookmark
import com.example.data.DnsProfile
import com.example.data.HistoryItem
import com.example.data.UserScript
import com.example.ui.components.BrowserWebView
import com.example.ui.viewmodel.BrowserViewModel
import com.example.ui.viewmodel.LogType
import com.example.ui.viewmodel.TabState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// -------------------------------------------------------------------------
// iOS GLASSMORPHISM STYLE CONSTANTS & BRUSHES
// -------------------------------------------------------------------------

val GlassColorNormal = Color.White.copy(alpha = 0.08f)
val GlassColorDark = Color.Black.copy(alpha = 0.35f)
val GlassBorderColor = Color.White.copy(alpha = 0.15f)
val AccentGradient = Brush.linearGradient(
    colors = listOf(Color(0xFF38BDF8), Color(0xFF818CF8), Color(0xFFC084FC))
)
val GlassShadowColor = Color.Black.copy(alpha = 0.15f)

// Preset Speed Dial Shortcuts
data class ShortcutItem(val name: String, val url: String, val iconColor: Color, val letter: String)

val DefaultShortcuts = listOf(
    ShortcutItem("Google", "https://google.com", Color(0xFF4285F4), "G"),
    ShortcutItem("YouTube", "https://youtube.com", Color(0xFFFF0000), "Y"),
    ShortcutItem("Facebook", "https://facebook.com", Color(0xFF1877F2), "F"),
    ShortcutItem("Wikipedia", "https://wikipedia.org", Color(0xFF94A3B8), "W"),
    ShortcutItem("GitHub", "https://github.com", Color(0xFF333333), "H"),
    ShortcutItem("Zing MP3", "https://zingmp3.vn", Color(0xFFA855F7), "Z"),
    ShortcutItem("VnExpress", "https://vnexpress.net", Color(0xFF991B1B), "V"),
    ShortcutItem("Dịch nghĩa", "https://translate.google.com", Color(0xFF0284C7), "T")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainBrowserScreen(
    viewModel: BrowserViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val controller = LocalSoftwareKeyboardController.current

    // Observe tab hierarchy from VM
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val currentTabId by viewModel.currentTabId.collectAsStateWithLifecycle()
    val isIncognito by viewModel.isIncognitoMode.collectAsStateWithLifecycle()
    val isAdBlockEnabled by viewModel.isAdBlockEnabled.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val activeDnsName by viewModel.activeDnsName.collectAsStateWithLifecycle()

    val currentTab = tabs.find { it.id == currentTabId }
    val isHome = currentTab == null || currentTab.url == "about:blank"

    // Manage in-screen sheets & menu overlays
    var showDnsDialog by remember { mutableStateOf(false) }
    var showExtensionsDialog by remember { mutableStateOf(false) }
    var showTabsDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }
    
    // Address bar input state
    var urlInputState by remember { mutableStateOf("") }
    
    // Sync address text field when loading state switches tab URLs
    LaunchedEffect(currentTab?.url) {
        if (currentTab != null && currentTab.url != "about:blank") {
            urlInputState = currentTab.url
        } else {
            urlInputState = ""
        }
    }

    // Capture OS screenshots block standard for high-security incognito mode
    LaunchedEffect(isIncognito) {
        if (activity != null) {
            if (isIncognito) {
                activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            } else {
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }

    // Active WebView reference placeholder for controlling browser back/forward buttons
    var activeWebViewRef by remember { mutableStateOf<WebView?>(null) }
    
    // Keep monitor sync to make sure we clear view reference when tab resets to home
    LaunchedEffect(currentTabId, isHome) {
        if (isHome) {
            activeWebViewRef = null
        }
    }

    // Dynamic dynamic custom organic glow background
    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = Color.Transparent
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .drawBehind {
                    // Draw iOS dynamic fluid mesh style gradient background
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFF0F1221), // Slate Midnight
                                Color(0xFF141733), // Violet twilight
                                Color(0xFF0E1022)
                            )
                        )
                    )

                    // Draw organic glowing orb 1 (top right) in transparent magenta
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFFD946EF).copy(alpha = 0.18f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.15f),
                            radius = size.width * 0.7f
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.15f),
                        radius = size.width * 0.7f
                    )

                    // Draw organic glowing orb 2 (bottom left) in cyan
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF38BDF8).copy(alpha = 0.14f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.15f, size.height * 0.85f),
                            radius = size.width * 0.7f
                        ),
                        center = Offset(size.width * 0.15f, size.height * 0.85f),
                        radius = size.width * 0.7f
                    )
                }
        ) {
            // Main Layer Stack
            Column(modifier = Modifier.fillMaxSize()) {
                
                // 1. TOP URL NAVIGATION BAR
                GlassyAddressBar(
                    url = urlInputState,
                    isLoading = currentTab?.isLoading ?: false,
                    progress = currentTab?.progress ?: 0,
                    isIncognito = isIncognito,
                    onUrlSubmit = { input ->
                        controller?.hide()
                        if (input.trim().isEmpty()) return@GlassyAddressBar

                        // Support standard search terms check or format to URL
                        var target = input.trim()
                        if (target.contains(".") && !target.contains(" ")) {
                            if (!target.startsWith("http://") && !target.startsWith("https://")) {
                                target = "https://$target"
                            }
                        } else {
                            // Default Google Search parameter
                            target = "https://www.google.com/search?q=${target.replace(" ", "+")}"
                        }

                        // Determine if tab is present, otherwise spawn one
                        val currentId = currentTabId
                        if (currentId != null) {
                            viewModel.updateTabState(currentId) { it.copy(url = target) }
                        } else {
                            viewModel.addTab(url = target)
                        }
                    },
                    onTextChanged = { urlInputState = it },
                    onAdBlockToggle = { viewModel.setAdBlockEnabled(!isAdBlockEnabled) },
                    isAdBlockEnabled = isAdBlockEnabled,
                    onIncognitoToggle = { viewModel.setIncognitoMode(!isIncognito) }
                )

                // 2. CENTRAL CONTENT VIEWPORT
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (isHome) {
                        // Display iOS Glassmorphism dashboard Home Screen
                        HomeDashboardContent(
                            viewModel = viewModel,
                            activeDnsName = activeDnsName,
                            isAdBlockEnabled = isAdBlockEnabled,
                            isIncognito = isIncognito,
                            logs = logs,
                            onShortcutTap = { shortcutUrl ->
                                val currentId = currentTabId
                                if (currentId != null) {
                                    viewModel.updateTabState(currentId) { it.copy(url = shortcutUrl) }
                                } else {
                                    viewModel.addTab(url = shortcutUrl)
                                }
                            },
                            onOpenDns = { showDnsDialog = true },
                            onOpenExtensions = { showExtensionsDialog = true },
                            onOpenHistoryBtn = { showHistoryDialog = true }
                        )
                    } else {
                        // Displays the interactive Webview Frame safely
                        currentTab?.let { tab ->
                            BrowserWebView(
                                tabId = tab.id,
                                url = tab.url,
                                isIncognito = tab.isIncognito,
                                viewModel = viewModel,
                                onWebViewCreated = { webView ->
                                    activeWebViewRef = webView
                                }
                            )
                        }
                    }
                }

                // 3. SAPPHIRE GLASS iOS 26 BOTTOM DOCKED ACTIONS BAR
                GlassyDockBar(
                    isHome = isHome,
                    canGoBack = currentTab?.canGoBack ?: false,
                    canGoForward = currentTab?.canGoForward ?: false,
                    tabCount = tabs.size,
                    isIncognito = isIncognito,
                    onGoBack = {
                        activeWebViewRef?.let {
                            if (it.canGoBack()) {
                                it.goBack()
                            }
                        }
                    },
                    onGoForward = {
                        activeWebViewRef?.let {
                            if (it.canGoForward()) {
                                it.goForward()
                            }
                        }
                    },
                    onHome = {
                        val currentId = currentTabId
                        if (currentId != null) {
                            viewModel.updateTabState(currentId) { it.copy(url = "about:blank") }
                        }
                    },
                    onOpenTabs = { showTabsDialog = true },
                    onOpenMenu = { showHistoryDialog = true }
                )
            }
        }

        // -------------------------------------------------------------------------
        // EXTENSION USER DIALOGS & OVERLAY DRAWERS
        // -------------------------------------------------------------------------

        // A. Secure DNS over HTTPS Manager Dialog
        if (showDnsDialog) {
            DnsManagerDialog(
                viewModel = viewModel,
                onDismiss = { showDnsDialog = false }
            )
        }

        // B. extensions (UserScripts) Control Dialog
        if (showExtensionsDialog) {
            ExtensionsControlDialog(
                viewModel = viewModel,
                onDismiss = { showExtensionsDialog = false }
            )
        }

        // C. Multi-Tabs Preview Overlay Drawer
        if (showTabsDialog) {
            TabsOverviewDialog(
                viewModel = viewModel,
                tabs = tabs,
                currentTabId = currentTabId,
                onDismiss = { showTabsDialog = false }
            )
        }

        // D. History, Bookmarks, and Settings Unified Glass Console Drawer
        if (showHistoryDialog) {
            HistoryBookmardsDrawer(
                viewModel = viewModel,
                onDismiss = { showHistoryDialog = false },
                onNavigate = { link ->
                    showHistoryDialog = false
                    val currentId = currentTabId
                    if (currentId != null) {
                        viewModel.updateTabState(currentId) { it.copy(url = link) }
                    } else {
                        viewModel.addTab(url = link)
                    }
                }
            )
        }
    }
}

// -------------------------------------------------------------------------
// COMPOSABLE: TOP ADRESS PILL (GLASSY STYLE)
// -------------------------------------------------------------------------

@Composable
fun GlassyAddressBar(
    url: String,
    isLoading: Boolean,
    progress: Int,
    isIncognito: Boolean,
    onUrlSubmit: (String) -> Unit,
    onTextChanged: (String) -> Unit,
    isAdBlockEnabled: Boolean,
    onAdBlockToggle: () -> Unit,
    onIncognitoToggle: () -> Unit
) {
    var rawTextState by remember(url) { mutableStateOf(url) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color.Black.copy(alpha = 0.4f))
            .padding(horizontal = 14.dp, vertical = 7.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(
                    if (isIncognito) Color(0xFF1E1B4B).copy(alpha = 0.65f)
                    else Color.White.copy(alpha = 0.07f)
                )
                .border(
                    1.dp,
                    if (isIncognito) Color(0xFF6366F1).copy(alpha = 0.40f)
                    else Color.White.copy(alpha = 0.12f),
                    RoundedCornerShape(24.dp)
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Incognito indicator toggle button
            IconButton(
                onClick = onIncognitoToggle,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (isIncognito) Icons.Default.PrivacyTip else Icons.Default.Public,
                    contentDescription = "Thao tác Ẩn Danh",
                    tint = if (isIncognito) Color(0xFFA5B4FC) else Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }

            // Input Text Field
            BasicTextField(
                value = rawTextState,
                onValueChange = {
                    rawTextState = it
                    onTextChanged(it)
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp)
                    .testTag("address_input_field"),
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(
                    color = if (isIncognito) Color(0xFFE0E7FF) else Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                ),
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Search,
                    keyboardType = KeyboardType.Uri
                ),
                keyboardActions = KeyboardActions(
                    onSearch = { onUrlSubmit(rawTextState) }
                ),
                // Placeholder decoration
                decorationBox = { innerTextField ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (rawTextState.isEmpty()) {
                            Text(
                                "Nhập địa chỉ URL hoặc Tìm trên Google...",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        innerTextField()
                    }
                }
            )

            if (rawTextState.isNotEmpty()) {
                IconButton(
                    onClick = {
                        rawTextState = ""
                        onTextChanged("")
                    },
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Clear",
                        tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Direct AdBlock Layer Shield Click
            IconButton(
                onClick = onAdBlockToggle,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Security,
                    contentDescription = "Chặn Quảng Cáo",
                    tint = if (isAdBlockEnabled) Color(0xFF34D399) else Color.White.copy(alpha = 0.4f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Interactive subtle loading progress bar matching state indicator
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, start = 8.dp, end = 8.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.1f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth((progress.toFloat() / 100f).coerceIn(0.05f, 1f))
                        .background(AccentGradient)
                )
            }
        }
    }
}

// -------------------------------------------------------------------------
// COMPOSABLE: iOS GLASSMORPHISM BOTTOM CONTROL HUB (DOCK)
// -------------------------------------------------------------------------

@Composable
fun GlassyDockBar(
    isHome: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    tabCount: Int,
    isIncognito: Boolean,
    onGoBack: () -> Unit,
    onGoForward: () -> Unit,
    onHome: () -> Unit,
    onOpenTabs: () -> Unit,
    onOpenMenu: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        color = Color.Transparent
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color.Black.copy(alpha = 0.55f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(30.dp))
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // BACK KEY
            IconButton(
                onClick = onGoBack,
                enabled = canGoBack && !isHome,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Trở về",
                    tint = if (canGoBack && !isHome) Color.White else Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(22.dp)
                )
            }

            // FORWARD KEY
            IconButton(
                onClick = onGoForward,
                enabled = canGoForward && !isHome,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ArrowForward,
                    contentDescription = "Tiếp theo",
                    tint = if (canGoForward && !isHome) Color.White else Color.White.copy(alpha = 0.25f),
                    modifier = Modifier.size(22.dp)
                )
            }

            // DOCK HOME KEY (RETURNS TO GLASS DASHBOARD)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .then(
                        if (isHome) Modifier.background(AccentGradient)
                        else Modifier.background(Color.White.copy(alpha = 0.08f))
                    )
                    .clickable { onHome() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Home,
                    contentDescription = "Trang chủ",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            // MULTI-TABS OVERALL CONTROLLER INDICATOR
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .border(1.5.dp, Color.White, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenTabs() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = tabCount.toString(),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            // UNIFIED UTILITY DRAWER TRIGGER MENU
            IconButton(
                onClick = onOpenMenu,
                modifier = Modifier.size(44.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Menu,
                    contentDescription = "Danh mục mở rộng",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

// -------------------------------------------------------------------------
// VIEW: HOME GLASSMORPHISM DASHBOARD
// -------------------------------------------------------------------------

@Composable
fun HomeDashboardContent(
    viewModel: BrowserViewModel,
    activeDnsName: String,
    isAdBlockEnabled: Boolean,
    isIncognito: Boolean,
    logs: List<com.example.ui.viewmodel.LogItem>,
    onShortcutTap: (String) -> Unit,
    onOpenDns: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenHistoryBtn: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var dnsDemoHostInput by remember { mutableStateOf("vnexpress.net") }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 24.dp)
    ) {
        // App Launcher Title Header (VIA PRO iOS transparent icon styling mockup)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(AccentGradient)
                            .padding(2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF0F1221)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                "X",
                                color = Color.White,
                                fontSize = 28.sp,
                                fontWeight = FontWeight.Black,
                                fontFamily = FontFamily.SansSerif
                            )
                        }
                    }

                    Column {
                        Text(
                            "VIA BROWSER PRO",
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399))
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                "Phiên bản Thủy tinh iOS 26",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }

        // 1. DYNAMIC GRID SPEED DIALS SHORTCUTS
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = GlassColorDark),
                border = BorderStroke(1.dp, GlassBorderColor)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "TRUY CẬP NHANH",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    // Compact tiles rows
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        maxItemsInEachRow = 4,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        DefaultShortcuts.forEach { sc ->
                            Column(
                                modifier = Modifier
                                    .width(80.dp)
                                    .padding(vertical = 8.dp)
                                    .clickable { onShortcutTap(sc.url) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .border(1.dp, Color.White.copy(alpha = 0.15f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = sc.letter,
                                        color = sc.iconColor,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = sc.name,
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. CONTROL CENTER STATUS (ADBLOCK SHIELD & CUSTOM SECURE DNS)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // AdBlock Card Widget
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .height(130.dp),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = GlassColorDark),
                    border = BorderStroke(1.dp, GlassBorderColor)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Shield Icon",
                                tint = if (isAdBlockEnabled) Color(0xFF34D399) else Color(0xFFEF4444),
                                modifier = Modifier.size(24.dp)
                            )
                            Switch(
                                checked = isAdBlockEnabled,
                                onCheckedChange = { viewModel.setAdBlockEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF10B981)
                                )
                            )
                        }

                        Column {
                            Text(
                                "CHẶN QUẢNG CÁO",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                if (isAdBlockEnabled) "ĐANG CHẶN CỰC MẠNH" else "ĐÃ TẮT BẢO VỆ",
                                color = if (isAdBlockEnabled) Color.White else Color(0xFFFCA5A5),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // Encrypted SECURE DNS Custom Provider Card
                Card(
                    modifier = Modifier
                        .weight(1f)
                        .height(130.dp)
                        .clickable { onOpenDns() },
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = GlassColorDark),
                    border = BorderStroke(1.dp, GlassBorderColor)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Dns,
                                contentDescription = "Dns Lock Icon",
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(24.dp)
                            )
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit Dns Icon",
                                tint = Color.White.copy(alpha = 0.5f),
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Column {
                            Text(
                                "MÁY CHỦ DNS BẢO MẬT (DOH)",
                                color = Color.White.copy(alpha = 0.45f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp
                            )
                            Text(
                                activeDnsName,
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // 3. SECURE UTILITIES: INCIGNITO TOGGLE AND EXTENSIONS PANEL
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = GlassColorDark),
                border = BorderStroke(1.dp, GlassBorderColor)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF6366F1).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Extension,
                                contentDescription = "Extensions Icon",
                                tint = Color(0xFFA5B4FC),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                "TIỆN ÍCH MỞ RỘNG (USERSCRIPTS)",
                                color = Color.White.copy(alpha = 0.5f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Cài đặt & Tinh chỉnh Code JS",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Button(
                        onClick = onOpenExtensions,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f)),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f))
                    ) {
                        Text("Quản lý", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // 4. EMBEDDED DNS LOOKUP TESTER (VISUAL DEMO FOR PROVING DNS CONTROL)
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.45f)),
                border = BorderStroke(1.dp, GlassBorderColor)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "DÒ TÌM BẢO MẬT & KIỂM TRA PHÂN GIẢI DNS",
                        color = Color(0xFF60A5FA),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    
                    Text(
                        "Nhập tên miền (host) bất kỳ để kiểm tra tốc độ phân giải qua giao thức DNS mã hóa DoH đã cấu hình.",
                        color = Color.White.copy(alpha = 0.6f),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search icon",
                            tint = Color.White.copy(alpha = 0.5f),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        BasicTextField(
                            value = dnsDemoHostInput,
                            onValueChange = { dnsDemoHostInput = it },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(onGo = {
                                if (dnsDemoHostInput.isNotEmpty()) {
                                    viewModel.performDemoDnsResolve(dnsDemoHostInput)
                                }
                            })
                        )
                        
                        Button(
                            onClick = {
                                if (dnsDemoHostInput.isNotEmpty()) {
                                    viewModel.performDemoDnsResolve(dnsDemoHostInput)
                                }
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Dò", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 5. UNIFIED REAL-TIME SHIELD/DNS LOG TERMINAL MONITOR
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Color.Black.copy(alpha = 0.7f)),
                border = BorderStroke(1.dp, Color(0xFF475569).copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFE11D48))
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                "LOG CHẶN CỦA TRÌNH DUYỆT (REAL-TIME)",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                letterSpacing = 1.sp
                            )
                        }

                        Text(
                            "Xóa Log",
                            color = Color(0xFF60A5FA),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickable { viewModel.clearAllLogs() }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Simulated live CLI scrolling lines
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF030712))
                            .border(1.dp, Color(0xFF1F2937), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        if (logs.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "Chưa phát hiện hoạt động mạng rác nào.\nMũ bảo vệ rảnh tay đang bật.",
                                    color = Color.White.copy(alpha = 0.35f),
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                items(logs, key = { it.id }) { log ->
                                    val prefix = when(log.type) {
                                        LogType.ADBLOCK -> "[AD-BLOCK] 🚫"
                                        LogType.DNS -> "[DNS-SECUR] 🔒"
                                        LogType.SECURITY -> "[SECURE] 🛡️"
                                        LogType.SYSTEM -> "[SYSTEM] 🌐"
                                    }
                                    val logColor = when(log.type) {
                                        LogType.ADBLOCK -> Color(0xFFF87171)
                                        LogType.DNS -> Color(0xFF60A5FA)
                                        LogType.SECURITY -> Color(0xFFC084FC)
                                        LogType.SYSTEM -> Color(0xFF9CA3AF)
                                    }
                                    Row(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "$prefix ",
                                            color = logColor,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = log.message,
                                            color = Color(0xFFD1D5DB),
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// -------------------------------------------------------------------------
// DIALOG COMPOSABLE: SECURE DNS MANAGER
// -------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DnsManagerDialog(
    viewModel: BrowserViewModel,
    onDismiss: () -> Unit
) {
    val list by viewModel.dnsProfiles.collectAsStateWithLifecycle()
    var newDnsNameInput by remember { mutableStateOf("") }
    var newDnsUrlInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, GlassBorderColor, RoundedCornerShape(24.dp)),
        containerColor = Color(0xFF0F172A),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "CẤU HÌNH DNS BẢO MẬT (DOH)",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Text(
                    "Theo mặc định, WebView sử dụng DNS nhà mạng. Trình duyệt Via X cho phép tích hợp DNS mã hoá (DNS-over-HTTPS) toàn vẹn giúp chống nghe lén, chống theo dõi ISP và rào chặn mượt mà.",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )

                // Render Profiles List
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(list) { profile ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (profile.isSelected) Color(0xFF1E3A8A).copy(alpha = 0.4f)
                                    else Color.White.copy(alpha = 0.03f)
                                )
                                .border(
                                    1.dp,
                                    if (profile.isSelected) Color(0xFF2563EB).copy(alpha = 0.5f)
                                    else Color.Transparent,
                                    RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    viewModel.selectDnsProfile(profile.id)
                                    viewModel.addLog(LogType.DNS, "Đang áp dụng máy chủ DoH: ${profile.name}")
                                }
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = profile.name,
                                        color = if (profile.isSelected) Color.White else Color.White.copy(alpha = 0.8f),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (profile.isBuiltIn) {
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text("Sẵn", color = Color.White.copy(alpha = 0.5f), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Text(
                                    text = if (profile.url == "system") "Giải quyết cục bộ mặc định qua Android OS System resolver." else profile.url,
                                    color = Color.White.copy(alpha = 0.5f),
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (profile.isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Active icon",
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                if (!profile.isBuiltIn) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    IconButton(
                                        onClick = { viewModel.deleteDnsProfile(profile) },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete config", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                // Add Custom Panel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "THÊM MÁY CHỦ DNS MỚI (DOH)",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = newDnsNameInput,
                        onValueChange = { newDnsNameInput = it },
                        label = { Text("Tên gợi nhớ (ví dụ: NextDNS Pro)", fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF3B82F6),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f)
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = newDnsUrlInput,
                        onValueChange = { newDnsUrlInput = it },
                        label = { Text("Đầu cuối DoH URL (khởi đầu bằng https://)", fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF3B82F6),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f)
                        ),
                        singleLine = true
                    )

                    Button(
                        onClick = {
                            if (newDnsNameInput.isNotEmpty() && newDnsUrlInput.isNotEmpty()) {
                                viewModel.addDnsProfile(newDnsNameInput.trim(), newDnsUrlInput.trim())
                                newDnsNameInput = ""
                                newDnsUrlInput = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Đăng ký máy chủ DNS", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    )
}

// -------------------------------------------------------------------------
// DIALOG COMPOSABLE: EXTENSIONS (USERSCRIPTS) MANAGEMENT
// -------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExtensionsControlDialog(
    viewModel: BrowserViewModel,
    onDismiss: () -> Unit
) {
    val scripts by viewModel.userScripts.collectAsStateWithLifecycle()
    
    // User fields
    var customExtName by remember { mutableStateOf("") }
    var customExtDesc by remember { mutableStateOf("") }
    var customExtPattern by remember { mutableStateOf("*") }
    var customExtJs by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, GlassBorderColor, RoundedCornerShape(24.dp)),
        containerColor = Color(0xFF0F172A),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "TIỆN ÍCH USERSCRIPST (EXTENSIONS)",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Text(
                    "Cơ chế Extensions tương tự như UserScripts của Via Browser hay Tampermonkey. Bạn có thể tự viết code hoặc dán Javascript để tùy biến hành vi của tất cả trang web.",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )

                // List
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .background(Color.Black.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                        .padding(4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(scripts) { script ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White.copy(alpha = 0.04f))
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = script.name,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = script.description,
                                        color = Color.White.copy(alpha = 0.5f),
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Nhắm mục tiêu: ${script.matchPattern}",
                                        color = Color(0xFF60A5FA),
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }

                                Switch(
                                    checked = script.isEnabled,
                                    onCheckedChange = { viewModel.toggleUserScript(script) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF818CF8)
                                    ),
                                    modifier = Modifier.scale(0.8f)
                                )
                            }
                            
                            if (!script.isBuiltIn) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = "Gỡ cài đặt",
                                        color = Color(0xFFEF4444),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { viewModel.deleteUserScript(script) }
                                            .padding(top = 4.dp, bottom = 4.dp, start = 8.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Code Inject Panel
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "THÊM TIỆN ÍCH JAVASCRIPT MỚI",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = customExtName,
                        onValueChange = { customExtName = it },
                        label = { Text("Tên tiện ích", fontSize = 10.sp, color = Color.White.copy(alpha = 0.4f)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF6366F1),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f)
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = customExtDesc,
                        onValueChange = { customExtDesc = it },
                        label = { Text("Mô tả hoạt động", fontSize = 10.sp, color = Color.White.copy(alpha = 0.4f)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF6366F1),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f)
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = customExtPattern,
                        onValueChange = { customExtPattern = it },
                        label = { Text("URL nhắm đến (Dùng * cho tất cả trang)", fontSize = 10.sp, color = Color.White.copy(alpha = 0.4f)) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF6366F1),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f)
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = customExtJs,
                        onValueChange = { customExtJs = it },
                        label = { Text("Chèn mã Javascript ở đây...", fontSize = 10.sp, color = Color.White.copy(alpha = 0.4f)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(80.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedBorderColor = Color(0xFF6366F1),
                            unfocusedBorderColor = Color.White.copy(alpha = 0.12f)
                        ),
                        textStyle = LocalTextStyle.current.copy(fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                    )

                    Button(
                        onClick = {
                            if (customExtName.isNotEmpty() && customExtJs.isNotEmpty()) {
                                viewModel.addUserScript(
                                    customExtName,
                                    customExtDesc,
                                    customExtPattern,
                                    customExtJs
                                )
                                customExtName = ""
                                customExtDesc = ""
                                customExtPattern = "*"
                                customExtJs = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6366F1)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Tiến hành nạp Engine", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    )
}

// -------------------------------------------------------------------------
// DIALOG COMPOSABLE: MULTI-TABS OVERVIEW MANAGER
// -------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabsOverviewDialog(
    viewModel: BrowserViewModel,
    tabs: List<TabState>,
    currentTabId: String?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, GlassBorderColor, RoundedCornerShape(24.dp)),
        containerColor = Color(0xFF0F172A),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "CÁC TAB ĐANG HOẠT ĐỘNG (${tabs.size})",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    
                    Button(
                        onClick = {
                            viewModel.addTab()
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Add tab", tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tab mới", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 350.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(tabs, key = { it.id }) { tab ->
                        val isSelected = tab.id == currentTabId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (isSelected) Color(0xFF1E1B4B).copy(alpha = 0.6f)
                                    else Color.White.copy(alpha = 0.04f)
                                )
                                .border(
                                    1.dp,
                                    if (isSelected) Color(0xFF818CF8).copy(alpha = 0.5f)
                                    else Color.White.copy(alpha = 0.1f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable {
                                    viewModel.selectTab(tab.id)
                                    onDismiss()
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (tab.isIncognito) Color(0xFF312E81)
                                            else Color.White.copy(alpha = 0.08f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (tab.isIncognito) Icons.Default.PrivacyTip else Icons.Default.Language,
                                        contentDescription = "Tab status icon",
                                        tint = if (tab.isIncognito) Color(0xFFA5B4FC) else Color.White.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = if (tab.url == "about:blank") "Trang chủ" else tab.title,
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (tab.url == "about:blank") "viax://home" else tab.url,
                                        color = Color.White.copy(alpha = 0.45f),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            IconButton(
                                onClick = { viewModel.removeTab(tab.id) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Close tab",
                                    tint = Color(0xFFF87171)
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}

// -------------------------------------------------------------------------
// COMPOSABLE: COGNATE HISTORY / BOOKMARKS & UTILITIES GLASS DRAWER
// -------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryBookmardsDrawer(
    viewModel: BrowserViewModel,
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit
) {
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val isIncognito by viewModel.isIncognitoMode.collectAsStateWithLifecycle()
    val isAdBlockEnabled by viewModel.isAdBlockEnabled.collectAsStateWithLifecycle()

    var activeTabIdx by remember { mutableIntStateOf(0) } // 0: Bookmarks, 1: History, 2: Command Settings

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, GlassBorderColor, RoundedCornerShape(24.dp)),
        containerColor = Color(0xFF0F172A),
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "TRUNG TÂM TIỆN ÍCH VIA X",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Black
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                // Row switches (iOS premium glassy outline look)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp)),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf("Dấu trang", "Lịch sử", "Thiết lập").forEachIndexed { idx, label ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(18.dp))
                                .then(
                                    if (activeTabIdx == idx) Modifier.background(AccentGradient)
                                    else Modifier.background(Color.Transparent)
                                )
                                .clickable { activeTabIdx = idx },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                color = if (activeTabIdx == idx) Color.White else Color.White.copy(alpha = 0.6f),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                when (activeTabIdx) {
                    // Dấu Trang Layout
                    0 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("LÊN DANH SÁCH DẤU TRANG", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                if (bookmarks.isNotEmpty()) {
                                    Text("Xóa hết", color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { viewModel.clearBookmarks() })
                                }
                            }

                            if (bookmarks.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(130.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Chưa có dấu trang được ghi nhận.", color = Color.White.copy(alpha = 0.35f), fontSize = 12.sp)
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(bookmarks) { bk ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color.White.copy(alpha = 0.03f))
                                                .clickable { onNavigate(bk.url) }
                                                .padding(8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(imageVector = Icons.Default.Bookmark, contentDescription = "bicon", tint = Color(0xFF38BDF8), modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Text(bk.title, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                            IconButton(onClick = { viewModel.deleteBookmark(bk) }, modifier = Modifier.size(24.dp)) {
                                                Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = "Clear index", tint = Color(0xFFF87171), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }

                            // Dynamic Save Current Page Bookmark Option
                            val scope = rememberCoroutineScope()
                            Button(
                                onClick = {
                                    val currentTab = viewModel.tabs.value.find { it.id == viewModel.currentTabId.value }
                                    if (currentTab != null && currentTab.url != "about:blank") {
                                        viewModel.addBookmark(currentTab.title, currentTab.url)
                                    } else {
                                        Toast.makeText(viewModel.getApplication(), "Vui lòng truy cập trang Web trước khi lưu dấu trang!", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f)),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Lưu Dấu Trang Hiện Tại 🌟", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Black)
                            }
                        }
                    }
                    
                    // Lịch sử lướt web Layout
                    1 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("LỊCH SỬ TRUY CẬP GẦN ĐÂY", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                if (history.isNotEmpty()) {
                                    Text("Xóa lịch sử", color = Color(0xFFF87171), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { viewModel.clearHistory() })
                                }
                            }

                            if (history.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(180.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Lịch sử trống. Chế độ Ẩn Danh đã xóa mục này.", color = Color.White.copy(alpha = 0.35f), fontSize = 12.sp)
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(200.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(history) { hs ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color.White.copy(alpha = 0.03f))
                                                .clickable { onNavigate(hs.url) }
                                                .padding(8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                                Icon(imageVector = Icons.Default.History, contentDescription = "hicon", tint = Color.LightGray, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(hs.title, color = Color.White, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(hs.url, color = Color.White.copy(alpha = 0.45f), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                            }
                                            IconButton(onClick = { viewModel.deleteHistoryItem(hs) }, modifier = Modifier.size(24.dp)) {
                                                Icon(imageVector = Icons.Default.DeleteOutline, contentDescription = "Clear detail", tint = Color(0xFFF87171), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Tinh Chỉnh Nhanh Settings Layout
                    2 -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("THIẾT LẬP BẢO MẬT & TRẢI NGHIỆM", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, fontWeight = FontWeight.Bold)

                            // 1. Incognito block toggle list row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Lướt Ẩn Danh Tuyệt Đối", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("Vô hiệu hóa cookies, không ghi lịch sử, mã hóa FLAG_SECURE chống màn hình chụp.", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, lineHeight = 13.sp)
                                }
                                Switch(
                                    checked = isIncognito,
                                    onCheckedChange = { viewModel.setIncognitoMode(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF6366F1))
                                )
                            }

                            // 2. AdBlock system toggle list row
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White.copy(alpha = 0.04f))
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Lưới chặn AdBlock 3.0 Pro", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    Text("Tự động áp dụng triệt tiêu mã độc, quảng cáo banner nhấp nháy, tối ưu hóa tốc độ tải trang.", color = Color.White.copy(alpha = 0.5f), fontSize = 10.sp, lineHeight = 13.sp)
                                }
                                Switch(
                                    checked = isAdBlockEnabled,
                                    onCheckedChange = { viewModel.setAdBlockEnabled(it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Color(0xFF10B981))
                                )
                            }

                            // About box
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(12.dp))
                                    .padding(10.dp)
                            ) {
                                Text(
                                    "Via X là Trình duyệt thế hệ mới, tối ưu hóa kích thước cài đặt siêu nhẹ (< 3MB) nhưng chứa năng lực giải trình duyệt tối tân độc quyền của iOS 26.",
                                    color = Color.White.copy(alpha = 0.7f),
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }
    )
}

// -------------------------------------------------------------------------
// COMPOSABLE: FLOWROW REPLACEMENT CAPABLE OF ADAPTING IN COMPOSITE SECTIONS
// -------------------------------------------------------------------------

@Composable
fun FlowRow(
    modifier: Modifier = Modifier,
    maxItemsInEachRow: Int = 4,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.SpaceBetween,
    content: @Composable () -> Unit
) {
    Layout(
        content = content,
        modifier = modifier
    ) { measurables, constraints ->
        val itemWidth = constraints.maxWidth / maxItemsInEachRow
        val placeables = measurables.map { measurable ->
            measurable.measure(constraints.copy(minWidth = itemWidth, maxWidth = itemWidth))
        }

        val rows = placeables.chunked(maxItemsInEachRow)
        val height = rows.sumOf { row -> row.maxOf { it.height } }

        layout(constraints.maxWidth, height) {
            var yOffset = 0
            rows.forEach { row ->
                var xOffset = 0
                val maxRowHeight = row.maxOf { it.height }
                row.forEach { placeable ->
                    placeable.placeRelative(xOffset, yOffset)
                    xOffset += itemWidth
                }
                yOffset += maxRowHeight
            }
        }
    }
}
