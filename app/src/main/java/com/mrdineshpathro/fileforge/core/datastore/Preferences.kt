package com.mrdineshpathro.fileforge.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mrdineshpathro.fileforge.core.common.AccentColor
import com.mrdineshpathro.fileforge.core.common.ConflictPolicy
import com.mrdineshpathro.fileforge.core.common.SortKey
import com.mrdineshpathro.fileforge.core.common.ThemeMode
import com.mrdineshpathro.fileforge.core.common.ThumbSize
import com.mrdineshpathro.fileforge.core.common.UpdateChannel
import com.mrdineshpathro.fileforge.core.common.ViewMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class AppPrefs(
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val accentColor: AccentColor = AccentColor.GREEN,
    val showHidden: Boolean = false,
    val defaultSort: SortKey = SortKey.NAME,
    val sortDescending: Boolean = false,
    val foldersFirst: Boolean = true,
    val defaultView: ViewMode = ViewMode.LIST,
    val gridThumbSize: ThumbSize = ThumbSize.MEDIUM,
    val animations: Boolean = true,
    val confirmDelete: Boolean = true,
    val conflictPolicy: ConflictPolicy = ConflictPolicy.ASK,
    val trashRetentionDays: Int = 30,
    val screenshotProtection: Boolean = false,
    val startupFolder: String = "",
    val excludedDirs: List<String> = emptyList(),
    val updateAutoCheck: Boolean = true,
    val updateIntervalHours: Int = 24,
    val updateAutoDownload: Boolean = false,
    val updateWifiOnly: Boolean = true,
    val updateNotify: Boolean = true,
    val updateChannel: UpdateChannel = UpdateChannel.STABLE,
    val updateLastCheckAt: Long = 0,
    val updateEtag: String? = null,
    val updateCachedManifestJson: String? = null,
    val updateCachedAt: Long = 0,
    val updateSkipVersionCode: Long = 0,
    val updateRemindUntil: Long = 0,
    val lastCategoryScanAt: Long = 0
)

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "fileforge_settings")

private val prefsJson = Json { ignoreUnknownKeys = true }

private object Keys {
    val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val ACCENT = stringPreferencesKey("accent_color")
    val SHOW_HIDDEN = booleanPreferencesKey("show_hidden")
    val DEFAULT_SORT = stringPreferencesKey("default_sort")
    val SORT_DESC = booleanPreferencesKey("sort_descending")
    val FOLDERS_FIRST = booleanPreferencesKey("folders_first")
    val DEFAULT_VIEW = stringPreferencesKey("default_view")
    val THUMB_SIZE = stringPreferencesKey("thumb_size")
    val ANIMATIONS = booleanPreferencesKey("animations")
    val CONFIRM_DELETE = booleanPreferencesKey("confirm_delete")
    val CONFLICT_POLICY = stringPreferencesKey("conflict_policy")
    val TRASH_RETENTION = intPreferencesKey("trash_retention_days")
    val SCREENSHOT_PROTECTION = booleanPreferencesKey("screenshot_protection")
    val STARTUP_FOLDER = stringPreferencesKey("startup_folder")
    val EXCLUDED_DIRS = stringPreferencesKey("excluded_dirs")
    val UP_AUTO_CHECK = booleanPreferencesKey("up_auto_check")
    val UP_INTERVAL = intPreferencesKey("up_interval_hours")
    val UP_AUTO_DOWNLOAD = booleanPreferencesKey("up_auto_download")
    val UP_WIFI_ONLY = booleanPreferencesKey("up_wifi_only")
    val UP_NOTIFY = booleanPreferencesKey("up_notify")
    val UP_CHANNEL = stringPreferencesKey("up_channel")
    val UP_LAST_CHECK = longPreferencesKey("up_last_check")
    val UP_ETAG = stringPreferencesKey("up_etag")
    val UP_CACHED_MANIFEST = stringPreferencesKey("up_cached_manifest")
    val UP_CACHED_AT = longPreferencesKey("up_cached_at")
    val UP_SKIP_VERSION = longPreferencesKey("up_skip_version_code")
    val UP_REMIND_UNTIL = longPreferencesKey("up_remind_until")
    val LAST_SCAN_AT = longPreferencesKey("last_category_scan_at")
}

private inline fun <reified T : Enum<T>> enumOr(default: T, raw: String?): T =
    raw?.let { r -> enumValues<T>().firstOrNull { it.name == r } } ?: default

private fun Preferences.toAppPrefs(): AppPrefs = AppPrefs(
    onboardingDone = this[Keys.ONBOARDING_DONE] ?: false,
    themeMode = enumOr(ThemeMode.SYSTEM, this[Keys.THEME_MODE]),
    accentColor = enumOr(AccentColor.GREEN, this[Keys.ACCENT]),
    showHidden = this[Keys.SHOW_HIDDEN] ?: false,
    defaultSort = enumOr(SortKey.NAME, this[Keys.DEFAULT_SORT]),
    sortDescending = this[Keys.SORT_DESC] ?: false,
    foldersFirst = this[Keys.FOLDERS_FIRST] ?: true,
    defaultView = enumOr(ViewMode.LIST, this[Keys.DEFAULT_VIEW]),
    gridThumbSize = enumOr(ThumbSize.MEDIUM, this[Keys.THUMB_SIZE]),
    animations = this[Keys.ANIMATIONS] ?: true,
    confirmDelete = this[Keys.CONFIRM_DELETE] ?: true,
    conflictPolicy = enumOr(ConflictPolicy.ASK, this[Keys.CONFLICT_POLICY]),
    trashRetentionDays = this[Keys.TRASH_RETENTION] ?: 30,
    screenshotProtection = this[Keys.SCREENSHOT_PROTECTION] ?: false,
    startupFolder = this[Keys.STARTUP_FOLDER] ?: "",
    excludedDirs = runCatching {
        prefsJson.decodeFromString<List<String>>(this[Keys.EXCLUDED_DIRS] ?: "[]")
    }.getOrDefault(emptyList()),
    updateAutoCheck = this[Keys.UP_AUTO_CHECK] ?: true,
    updateIntervalHours = this[Keys.UP_INTERVAL] ?: 24,
    updateAutoDownload = this[Keys.UP_AUTO_DOWNLOAD] ?: false,
    updateWifiOnly = this[Keys.UP_WIFI_ONLY] ?: true,
    updateNotify = this[Keys.UP_NOTIFY] ?: true,
    updateChannel = enumOr(UpdateChannel.STABLE, this[Keys.UP_CHANNEL]),
    updateLastCheckAt = this[Keys.UP_LAST_CHECK] ?: 0,
    updateEtag = this[Keys.UP_ETAG]?.takeIf { it.isNotEmpty() },
    updateCachedManifestJson = this[Keys.UP_CACHED_MANIFEST],
    updateCachedAt = this[Keys.UP_CACHED_AT] ?: 0,
    updateSkipVersionCode = this[Keys.UP_SKIP_VERSION] ?: 0,
    updateRemindUntil = this[Keys.UP_REMIND_UNTIL] ?: 0,
    lastCategoryScanAt = this[Keys.LAST_SCAN_AT] ?: 0
)

@Singleton
class PreferencesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scope: CoroutineScope
) {

    private val _prefs = MutableStateFlow(AppPrefs())
    val prefs: StateFlow<AppPrefs> = _prefs.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    init {
        scope.launch {
            context.settingsDataStore.data
                .map { it.toAppPrefs() }
                .collect { parsed ->
                    _prefs.value = parsed
                    _loading.value = false
                }
        }
    }

    private suspend fun <T> edit(key: androidx.datastore.preferences.core.Preferences.Key<T>, value: T) {
        context.settingsDataStore.edit { it[key] = value }
    }

    suspend fun setOnboardingDone(done: Boolean) = edit(Keys.ONBOARDING_DONE, done)
    suspend fun setThemeMode(mode: ThemeMode) = edit(Keys.THEME_MODE, mode.name)
    suspend fun setAccent(color: AccentColor) = edit(Keys.ACCENT, color.name)
    suspend fun setShowHidden(show: Boolean) = edit(Keys.SHOW_HIDDEN, show)
    suspend fun setDefaultSort(sort: SortKey) = edit(Keys.DEFAULT_SORT, sort.name)
    suspend fun setSortDescending(desc: Boolean) = edit(Keys.SORT_DESC, desc)
    suspend fun setFoldersFirst(first: Boolean) = edit(Keys.FOLDERS_FIRST, first)
    suspend fun setDefaultView(view: ViewMode) = edit(Keys.DEFAULT_VIEW, view.name)
    suspend fun setThumbSize(size: ThumbSize) = edit(Keys.THUMB_SIZE, size.name)
    suspend fun setAnimations(enabled: Boolean) = edit(Keys.ANIMATIONS, enabled)
    suspend fun setConfirmDelete(confirm: Boolean) = edit(Keys.CONFIRM_DELETE, confirm)
    suspend fun setConflictPolicy(policy: ConflictPolicy) = edit(Keys.CONFLICT_POLICY, policy.name)
    suspend fun setTrashRetentionDays(days: Int) = edit(Keys.TRASH_RETENTION, days)
    suspend fun setScreenshotProtection(enabled: Boolean) = edit(Keys.SCREENSHOT_PROTECTION, enabled)
    suspend fun setStartupFolder(path: String) = edit(Keys.STARTUP_FOLDER, path)
    suspend fun setExcludedDirs(dirs: List<String>) =
        edit(Keys.EXCLUDED_DIRS, prefsJson.encodeToString(dirs))
    suspend fun setUpdateAutoCheck(enabled: Boolean) = edit(Keys.UP_AUTO_CHECK, enabled)
    suspend fun setIntervalHours(hours: Int) = edit(Keys.UP_INTERVAL, hours)
    suspend fun setAutoDownload(enabled: Boolean) = edit(Keys.UP_AUTO_DOWNLOAD, enabled)
    suspend fun setWifiOnly(enabled: Boolean) = edit(Keys.UP_WIFI_ONLY, enabled)
    suspend fun setNotify(enabled: Boolean) = edit(Keys.UP_NOTIFY, enabled)
    suspend fun setChannel(channel: UpdateChannel) = edit(Keys.UP_CHANNEL, channel.name)
    suspend fun setLastCheck(at: Long) = edit(Keys.UP_LAST_CHECK, at)
    suspend fun setEtag(tag: String?) = edit(Keys.UP_ETAG, tag ?: "")
    suspend fun setCachedManifest(json: String?, at: Long) {
        context.settingsDataStore.edit {
            if (json != null) {
                it[Keys.UP_CACHED_MANIFEST] = json
                it[Keys.UP_CACHED_AT] = at
            } else {
                it.remove(Keys.UP_CACHED_MANIFEST)
                it.remove(Keys.UP_CACHED_AT)
            }
        }
    }

    suspend fun setSkipVersion(code: Long) = edit(Keys.UP_SKIP_VERSION, code)
    suspend fun setRemindUntil(at: Long) = edit(Keys.UP_REMIND_UNTIL, at)
    suspend fun setLastCategoryScan(at: Long) = edit(Keys.LAST_SCAN_AT, at)
}
