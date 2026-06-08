package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.UUID

data class TabState(
    val id: String = UUID.randomUUID().toString(),
    val url: String = "about:blank",
    val title: String = "Trang chủ",
    val progress: Int = 0,
    val isLoading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val isIncognito: Boolean = false
)

enum class LogType {
    ADBLOCK, DNS, SECURITY, SYSTEM
}

data class LogItem(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val type: LogType,
    val message: String
)

class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val db = BrowserDatabase.getDatabase(application)
    private val bookmarkDao = db.bookmarkDao()
    private val historyDao = db.historyDao()
    private val scriptDao = db.userScriptDao()
    private val dnsDao = db.dnsProfileDao()

    // UI state flows
    val bookmarks: StateFlow<List<Bookmark>> = bookmarkDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<HistoryItem>> = historyDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val userScripts: StateFlow<List<UserScript>> = scriptDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val dnsProfiles: StateFlow<List<DnsProfile>> = dnsDao.getAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Tabs State
    private val _tabs = MutableStateFlow<List<TabState>>(listOf())
    val tabs: StateFlow<List<TabState>> = _tabs.asStateFlow()

    private val _currentTabId = MutableStateFlow<String?>(null)
    val currentTabId: StateFlow<String?> = _currentTabId.asStateFlow()

    // Global Settings & Metrics Toggle
    private val _isAdBlockEnabled = MutableStateFlow(true)
    val isAdBlockEnabled: StateFlow<Boolean> = _isAdBlockEnabled.asStateFlow()

    private val _isIncognitoMode = MutableStateFlow(false)
    val isIncognitoMode: StateFlow<Boolean> = _isIncognitoMode.asStateFlow()

    // Network & AdBlock Logs Console
    private val _logs = MutableStateFlow<List<LogItem>>(listOf())
    val logs: StateFlow<List<LogItem>> = _logs.asStateFlow()

    // Active DNS Name
    private val _activeDnsName = MutableStateFlow("Mặc định hệ thống")
    val activeDnsName: StateFlow<String> = _activeDnsName.asStateFlow()

    // Native bootstrap client for DNS Over HTTPS json queries
    private val bootstrapClient = OkHttpClient.Builder().build()

    init {
        // Log initialization
        addLog(LogType.SYSTEM, "Khởi động lõi trình duyệt Via X bảo mật...")
        
        // Add default initial tab
        addTab(url = "about:blank", isIncognito = false)

        // Monitor selected DNS name
        viewModelScope.launch {
            dnsProfiles.collect { list ->
                val active = list.find { it.isSelected }
                val dnsName = active?.name ?: "Mặc định hệ thống"
                _activeDnsName.value = dnsName
                addLog(LogType.DNS, "DNS Hoạt động: $dnsName")
            }
        }
    }

    // -------------------------------------------------------------------------
    // TABS MANAGEMENT
    // -------------------------------------------------------------------------

    fun addTab(url: String = "about:blank", isIncognito: Boolean = _isIncognitoMode.value) {
        val newTab = TabState(id = UUID.randomUUID().toString(), url = url, title = if (url == "about:blank") "Trang chủ" else url, isIncognito = isIncognito)
        val list = _tabs.value.toMutableList()
        list.add(newTab)
        _tabs.value = list
        _currentTabId.value = newTab.id
        addLog(LogType.SYSTEM, "Mở tab mới ${if (isIncognito) "Ẩn danh 🔐" else "Thường 🌐"}")
    }

    fun removeTab(tabId: String) {
        val list = _tabs.value.toMutableList()
        val index = list.indexOfFirst { it.id == tabId }
        if (index != -1) {
            list.removeAt(index)
            _tabs.value = list

            if (_currentTabId.value == tabId) {
                if (list.isNotEmpty()) {
                    _currentTabId.value = list[maxOf(0, index - 1)].id
                } else {
                    _currentTabId.value = null
                    // Always keep at least one tab open
                    addTab()
                }
            }
            addLog(LogType.SYSTEM, "Đã đóng Tab")
        }
    }

    fun selectTab(tabId: String) {
        if (_tabs.value.any { it.id == tabId }) {
            _currentTabId.value = tabId
            // If selecting, sync incognito state with the current tab
            val tab = _tabs.value.find { it.id == tabId }
            if (tab != null) {
                _isIncognitoMode.value = tab.isIncognito
            }
        }
    }

    fun updateTabState(tabId: String, transform: (TabState) -> TabState) {
        _tabs.value = _tabs.value.map { tab ->
            if (tab.id == tabId) transform(tab) else tab
        }
    }

    // -------------------------------------------------------------------------
    // GLOBAL SETTINGS TOGGLES
    // -------------------------------------------------------------------------

    fun setAdBlockEnabled(enabled: Boolean) {
        _isAdBlockEnabled.value = enabled
        addLog(
            LogType.SECURITY,
            if (enabled) "Đã kích hoạt Chặn quảng cáo đa lớp (AdBlock 3.0)"
            else "Đã vô hiệu hóa Chặn quảng cáo (Hiện quảng cáo)"
        )
    }

    fun setIncognitoMode(enabled: Boolean) {
        _isIncognitoMode.value = enabled
        // Change current tab status
        val currentId = _currentTabId.value
        if (currentId != null) {
            updateTabState(currentId) { it.copy(isIncognito = enabled) }
        }
        addLog(
            LogType.SECURITY,
            if (enabled) "Mở rộng bảo mật: Chuyển tab hiện tại sang Ẩn danh tuyệt đối 🔐 (Không lưu cookie, xóa sạch lịch sử, khóa ảnh chụp màn hình)"
            else "Tắt chế độ ẩn danh. Trở lại lướt web chuẩn."
        )
    }

    fun clearAllLogs() {
        _logs.value = emptyList()
    }

    fun addLog(type: LogType, message: String) {
        val trimmedMsg = if (message.length > 120) message.take(117) + "..." else message
        val current = _logs.value.toMutableList()
        current.add(0, LogItem(type = type, message = trimmedMsg))
        if (current.size > 100) {
            current.removeAt(current.size - 1)
        }
        _logs.value = current
    }

    // -------------------------------------------------------------------------
    // BOOKMARKS & HISTORY DATABASE OPERATIONS
    // -------------------------------------------------------------------------

    fun addBookmark(title: String, url: String) {
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDao.insert(Bookmark(title = title, url = url))
            addLog(LogType.SYSTEM, "Đã lưu dấu trang: $title")
        }
    }

    fun deleteBookmark(bookmark: Bookmark) {
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDao.delete(bookmark)
            addLog(LogType.SYSTEM, "Đã xóa dấu trang")
        }
    }

    fun clearBookmarks() {
        viewModelScope.launch(Dispatchers.IO) {
            bookmarkDao.clear()
            addLog(LogType.SYSTEM, "Đã xóa toàn bộ dấu trang")
        }
    }

    fun registerHistory(title: String, url: String) {
        // Never save history in incognito mode
        val current = _tabs.value.find { it.id == _currentTabId.value }
        if (current?.isIncognito == true || _isIncognitoMode.value) {
            addLog(LogType.SECURITY, "🔒 Ẩn danh: Chặn ghi lịch sử lướt web cho: $url")
            return
        }

        if (url == "about:blank" || url.trim().isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            historyDao.insert(HistoryItem(title = title, url = url))
        }
    }

    fun deleteHistoryItem(item: HistoryItem) {
        viewModelScope.launch(Dispatchers.IO) {
            historyDao.delete(item)
            addLog(LogType.SYSTEM, "Đã xóa 1 mục lịch sử")
        }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            historyDao.clear()
            addLog(LogType.SYSTEM, "Đã dọn dẹp sạch lịch sử lướt web")
        }
    }

    // -------------------------------------------------------------------------
    // EXTENSIONS/USERSCRIPTS MANAGEMENT
    // -------------------------------------------------------------------------

    fun addUserScript(name: String, description: String, pattern: String, code: String) {
        viewModelScope.launch(Dispatchers.IO) {
            scriptDao.insert(UserScript(name = name, description = description, matchPattern = pattern, scriptCode = code))
            addLog(LogType.SECURITY, "Đã lắp đặt tiện ích UserScript: $name")
        }
    }

    fun toggleUserScript(script: UserScript) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = script.copy(isEnabled = !script.isEnabled)
            scriptDao.update(updated)
            addLog(
                LogType.SECURITY,
                if (updated.isEnabled) "Kích hoạt tiện ích: ${script.name}"
                else "Vô hiệu hóa tiện ích: ${script.name}"
            )
        }
    }

    fun deleteUserScript(script: UserScript) {
        viewModelScope.launch(Dispatchers.IO) {
            if (script.isBuiltIn) {
                addLog(LogType.SYSTEM, "Không thể xóa tiện ích mặc định hệ thống.")
                return@launch
            }
            scriptDao.delete(script)
            addLog(LogType.SYSTEM, "Đã gỡ tiện ích: ${script.name}")
        }
    }

    // -------------------------------------------------------------------------
    // SECURE DNS PROFILES MANAGEMENT
    // -------------------------------------------------------------------------

    fun addDnsProfile(name: String, url: String) {
        if (!url.startsWith("https://") && url != "system") {
            addLog(LogType.DNS, "Lỗi: Đầu vào DNS Over HTTPS phải sử dụng giao thức bảo mật khởi đầu bằng https://")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            dnsDao.insert(DnsProfile(name = name, url = url))
            addLog(LogType.DNS, "Đã thêm máy chủ DNS bảo mật mới: $name")
        }
    }

    fun selectDnsProfile(profileId: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            dnsDao.selectProfile(profileId)
        }
    }

    fun deleteDnsProfile(profile: DnsProfile) {
        viewModelScope.launch(Dispatchers.IO) {
            if (profile.isBuiltIn) {
                addLog(LogType.DNS, "Không thể xóa DNS mặc định hệ thống.")
                return@launch
            }
            if (profile.isSelected) {
                // If it was selected, fallback to system DNS
                val list = dnsProfiles.value
                val systemProfile = list.find { it.url == "system" }
                if (systemProfile != null) {
                    dnsDao.selectProfile(systemProfile.id)
                }
            }
            dnsDao.delete(profile)
            addLog(LogType.DNS, "Đã xóa cấu hình DNS: ${profile.name}")
        }
    }

    /**
     * Resolves DNS queries securely using selected DNS Profile (Mock or DoH Json endpoint).
     * This creates a highly visual performance benchmark where DNS requests can be query-logged.
     */
    fun performDemoDnsResolve(host: String) {
        viewModelScope.launch(Dispatchers.IO) {
            addLog(LogType.DNS, "🔍 Đang phân giải tên miền: $host...")
            val start = System.currentTimeMillis()
            
            val activeDns = dnsDao.getSelectedDns()
            val dnsUrl = activeDns?.url ?: "system"

            if (dnsUrl == "system") {
                try {
                    val address = InetAddress.getAllByName(host)
                    val time = System.currentTimeMillis() - start
                    val results = address.joinToString(", ") { it.hostAddress ?: "" }
                    addLog(LogType.DNS, "✔️ $host -> [$results] (Phân giải qua System DNS - ${time}ms)")
                } catch (e: Exception) {
                    addLog(LogType.DNS, "❌ Lỗi phân giải tên miền qua System: ${e.message}")
                }
            } else {
                // Perform a real DNS-over-HTTPS JSON query for the demonstration
                try {
                    // Check standard Google or Cloudflare DoH format query
                    val requestUrl = if (dnsUrl.contains("google")) {
                        "$dnsUrl?name=$host&type=A"
                    } else {
                        // Cloudflare DoH endpoint. To query via DoH:
                        // standard HTTP requests: curl -H "accept: application/dns-json" "https://cloudflare-dns.com/dns-query?name=google.com&type=A"
                        "$dnsUrl?name=$host&type=A"
                    }

                    val request = Request.Builder()
                        .url(requestUrl)
                        .header("accept", "application/dns-json")
                        .build()

                    bootstrapClient.newCall(request).execute().use { response ->
                        val time = System.currentTimeMillis() - start
                        if (response.isSuccessful) {
                            val bodyText = response.body?.string() ?: ""
                            val json = JSONObject(bodyText)
                            val answerArray = json.optJSONArray("Answer")
                            
                            if (answerArray != null && answerArray.length() > 0) {
                                val resolvedIpList = mutableListOf<String>()
                                for (i in 0 until answerArray.length()) {
                                    val answerObj = answerArray.getJSONObject(i)
                                    val data = answerObj.optString("data")
                                    if (data.isNotEmpty()) {
                                        resolvedIpList.add(data)
                                    }
                                }
                                val results = resolvedIpList.joinToString(", ")
                                addLog(LogType.DNS, "🔒 DoH bảo đảm ($activeDns): $host -> [$results] (${time}ms)")
                            } else {
                                addLog(LogType.DNS, "⚠️ $host: DoH phản hồi rỗng hoặc bản ghi không tồn tại (${time}ms)")
                            }
                        } else {
                            addLog(LogType.DNS, "❌ DoH Server trả về lỗi HTTP Code: ${response.code}")
                        }
                    }
                } catch (e: Exception) {
                    addLog(LogType.DNS, "❌ DoH resolve error: ${e.message}. Đang phục hồi qua DNS Hệ thống.")
                    // Fallback to System
                    try {
                        val address = InetAddress.getAllByName(host)
                        addLog(LogType.DNS, "✔️ $host -> [${address.firstOrNull()?.hostAddress}] (Fallback thành công)")
                    } catch (ex: Exception) {
                        addLog(LogType.DNS, "❌ Lỗi phân giải DNS toàn diện: ${ex.message}")
                    }
                }
            }
        }
    }
}
