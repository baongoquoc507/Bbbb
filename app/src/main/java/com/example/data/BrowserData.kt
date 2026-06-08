package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// -------------------------------------------------------------------------
// 1. ENTITIES
// -------------------------------------------------------------------------

@Entity(tableName = "bookmarks")
data class Bookmark(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "history")
data class HistoryItem(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val url: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "extensions")
data class UserScript(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val description: String,
    val matchPattern: String, // e.g. "*", "*.youtube.com"
    val scriptCode: String,
    val isEnabled: Boolean = true,
    val isBuiltIn: Boolean = false
)

@Entity(tableName = "dns_profiles")
data class DnsProfile(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val url: String, // DNS-over-HTTPS URL
    val isSelected: Boolean = false,
    val isBuiltIn: Boolean = false
)

// -------------------------------------------------------------------------
// 2. DAOS
// -------------------------------------------------------------------------

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY timestamp DESC")
    fun getAll(): Flow<List<Bookmark>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: Bookmark)

    @Delete
    suspend fun delete(bookmark: Bookmark)

    @Query("DELETE FROM bookmarks")
    suspend fun clear()
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM history ORDER BY timestamp DESC LIMIT 200")
    fun getAll(): Flow<List<HistoryItem>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: HistoryItem)

    @Delete
    suspend fun delete(item: HistoryItem)

    @Query("DELETE FROM history")
    suspend fun clear()
}

@Dao
interface UserScriptDao {
    @Query("SELECT * FROM extensions")
    fun getAll(): Flow<List<UserScript>>

    @Query("SELECT * FROM extensions WHERE isEnabled = 1")
    suspend fun getActiveScripts(): List<UserScript>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(script: UserScript)

    @Update
    suspend fun update(script: UserScript)

    @Delete
    suspend fun delete(script: UserScript)
}

@Dao
interface DnsProfileDao {
    @Query("SELECT * FROM dns_profiles")
    fun getAll(): Flow<List<DnsProfile>>

    @Query("SELECT * FROM dns_profiles WHERE isSelected = 1 LIMIT 1")
    suspend fun getSelectedDns(): DnsProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: DnsProfile)

    @Update
    suspend fun update(profile: DnsProfile)

    @Delete
    suspend fun delete(profile: DnsProfile)

    @Transaction
    suspend fun selectProfile(id: Int) {
        val all = getSyncAll()
        for (profile in all) {
            update(profile.copy(isSelected = profile.id == id))
        }
    }

    @Query("SELECT * FROM dns_profiles")
    suspend fun getSyncAll(): List<DnsProfile>
}

// -------------------------------------------------------------------------
// 3. DATABASE
// -------------------------------------------------------------------------

@Database(
    entities = [Bookmark::class, HistoryItem::class, UserScript::class, DnsProfile::class],
    version = 1,
    exportSchema = false
)
abstract class BrowserDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun historyDao(): HistoryDao
    abstract fun userScriptDao(): UserScriptDao
    abstract fun dnsProfileDao(): DnsProfileDao

    companion object {
        @Volatile
        private var INSTANCE: BrowserDatabase? = null

        fun getDatabase(context: Context): BrowserDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    BrowserDatabase::class.java,
                    "viax_browser_db"
                )
                .addCallback(DatabaseCallback())
                .build()
                INSTANCE = instance
                instance
            }
        }

        private class DatabaseCallback : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                // Seed default extensions and secure DNS profiles
                INSTANCE?.let { database ->
                    CoroutineScope(Dispatchers.IO).launch {
                        seedDefaultData(database)
                    }
                }
            }
        }

        private suspend fun seedDefaultData(db: BrowserDatabase) {
            // 1. Seed DNS Profiles
            val dnsDao = db.dnsProfileDao()
            dnsDao.insert(DnsProfile(name = "Mặc định hệ thống", url = "system", isSelected = true, isBuiltIn = true))
            dnsDao.insert(DnsProfile(name = "Cloudflare DNS (1.1.1.1)", url = "https://1.1.1.1/dns-query", isSelected = false, isBuiltIn = true))
            dnsDao.insert(DnsProfile(name = "Google Security DNS", url = "https://dns.google/dns-query", isSelected = false, isBuiltIn = true))
            dnsDao.insert(DnsProfile(name = "AdGuard AdBlock DNS", url = "https://dns.adguard-dns.com/dns-query", isSelected = false, isBuiltIn = true))

            // 2. Seed Custom Built-in extension UserScripts
            val scriptDao = db.userScriptDao()
            
            // Ultra Dark Mode Script
            scriptDao.insert(UserScript(
                name = "Force Dark Mode (Giao diện Tối)",
                description = "Chuyển các trang web sang chế độ tối bảo vệ mắt, kể cả trang không tự hỗ trợ.",
                matchPattern = "*",
                scriptCode = """
(function() {
    if (window.__force_dark_applied) return;
    window.__force_dark_applied = true;
    const style = document.createElement('style');
    style.id = 'force-dark-mode-style';
    style.innerHTML = `
        html, body, div, section, article, nav, header, footer {
            background-color: #121212 !important;
            color: #e0e0e0 !important;
            border-color: #333333 !important;
        }
        a {
            color: #3b82f6 !important;
        }
        img, video {
            filter: brightness(0.85) contrast(1.1) !important;
        }
    `;
    document.head.appendChild(style);
})();
                """.trimIndent(),
                isEnabled = false,
                isBuiltIn = true
            ))

            // Video Controller Script (Speed and PiP trigger)
            scriptDao.insert(UserScript(
                name = "Video Speed Controller (Tăng tốc Video)",
                description = "Thêm phím tắt nổi để chỉnh tốc độ tua video (0.5x - 3.0x) và kích hoạt chế độ Picture-in-Picture.",
                matchPattern = "*",
                scriptCode = """
(function() {
    if (window.__video_speed_controller_applied) return;
    window.__video_speed_controller_applied = true;
    
    function addController() {
        const videos = document.getElementsByTagName('video');
        if (videos.length === 0) return;
        
        for (let i = 0; i < videos.length; i++) {
            const v = videos[i];
            if (v.dataset.hasController) continue;
            v.dataset.hasController = "true";
            
            const btn = document.createElement('div');
            btn.style.position = 'absolute';
            btn.style.top = '10px';
            btn.style.left = '10px';
            btn.style.zIndex = '99999';
            btn.style.background = 'rgba(0,0,0,0.7)';
            btn.style.color = 'white';
            btn.style.padding = '5px 10px';
            btn.style.borderRadius = '20px';
            btn.style.fontSize = '12px';
            btn.style.cursor = 'pointer';
            btn.innerHTML = 'Speed 1x ⚡';
            
            btn.onclick = (e) => {
                e.stopPropagation();
                let cur = parseFloat(v.playbackRate) || 1.0;
                if (cur >= 2.5) cur = 0.5;
                else cur += 0.5;
                v.playbackRate = cur;
                btn.innerHTML = 'Speed ' + cur + 'x ⚡';
            };
            
            if (v.parentElement) {
                v.parentElement.style.position = 'relative';
                v.parentElement.appendChild(btn);
            }
        }
    }
    
    setInterval(addController, 2000);
})();
                """.trimIndent(),
                isEnabled = false,
                isBuiltIn = true
            ))

            // Custom Element-Hiding AdBlocker Injector
            scriptDao.insert(UserScript(
                name = "Element Hider Pro (Triệt tiêu Banner Quảng Cáo)",
                description = "Tự động truy tìm các div quảng cáo rác, các lớp overlay và ẩn chúng đi rảnh tay.",
                matchPattern = "*",
                scriptCode = """
(function() {
    const adSelectors = [
        '.adsbygoogle', '.ad-banner', '.ad-box', '.adv-placement', 
        'div[id*="google_ads"]', 'iframe[src*="doubleclick"]',
        'div[class*="ad-zone"]', '[class*="advertisement"]'
    ];
    function cleanAds() {
        adSelectors.forEach(sel => {
            document.querySelectorAll(sel).forEach(el => {
                el.style.display = 'none';
            });
        });
    }
    cleanAds();
    setInterval(cleanAds, 1500);
})();
                """.trimIndent(),
                isEnabled = true,
                isBuiltIn = true
            ))
        }
    }
}
