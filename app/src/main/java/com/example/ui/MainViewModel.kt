package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.content.pm.PackageManager
import com.example.data.backup.BackupManager
import com.example.data.backup.BackupPayload
import com.example.data.backup.BackupValidationResult
import com.example.data.local.AppDatabase
import com.example.data.local.dao.AppGroupSummary
import com.example.data.local.dao.ConversationGroupSummary
import com.example.data.logging.DiagnosticLogEntry
import com.example.data.logging.DiagnosticsLogger
import com.example.data.repository.NotificationRepository
import com.example.data.repository.PreferencesRepository
import com.example.data.repository.ThemeMode
import com.example.domain.engine.DeduplicationEngine
import com.example.domain.engine.NotificationProcessor
import com.example.domain.model.AppPolicy
import com.example.domain.model.CaptureGap
import com.example.domain.model.ChatPolicy
import com.example.domain.model.ExclusionMatchType
import com.example.domain.model.ExclusionRule
import com.example.domain.model.NotificationItem
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import com.example.data.media.MediaCaptureManager
import com.example.domain.model.NotificationType
import com.example.domain.model.RecorderHealth
import com.example.domain.model.RecordingPolicy
import com.example.service.NotificationRecorderService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

enum class DateFilter(val label: String) {
    ALL("All Time"),
    TODAY("Today"),
    YESTERDAY("Yesterday"),
    LAST_7_DAYS("Last 7 Days")
}

data class TimelineUiState(
    val notifications: List<NotificationItem> = emptyList(),
    val searchQuery: String = "",
    val selectedType: NotificationType? = null,
    val selectedDateFilter: DateFilter = DateFilter.ALL,
    val selectedPackage: String? = null,
    val selectedSender: String? = null,
    val availableSenders: List<String> = emptyList(),
    val isSortNewestFirst: Boolean = true,
    val selectedIds: Set<Long> = emptySet(),
    val isMultiSelectMode: Boolean = false,
    val totalCount: Int = 0
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val context: Context = application.applicationContext
    private val database = AppDatabase.getInstance(context)
    val repository = NotificationRepository(database)
    val preferencesRepository = PreferencesRepository(context)
    val diagnosticsLogger: DiagnosticsLogger = DiagnosticsLogger.getInstance(context)

    val mediaCaptureManager = MediaCaptureManager(
        context = context,
        attachmentDao = database.attachmentDao(),
        logger = diagnosticsLogger
    )

    val notificationProcessor = NotificationProcessor(
        context = context,
        notificationDao = database.notificationDao(),
        policyDao = database.policyDao(),
        exclusionRuleDao = database.exclusionRuleDao(),
        preferencesRepository = preferencesRepository,
        attachmentDao = database.attachmentDao(),
        mediaCaptureManager = mediaCaptureManager
    )

    val appDisplayName: String by lazy {
        try {
            val appInfo = context.applicationInfo
            context.packageManager.getApplicationLabel(appInfo).toString()
        } catch (_: Exception) {
            context.getString(com.example.R.string.app_name)
        }
    }

    val appVersionName: String by lazy {
        try {
            val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            pkgInfo.versionName ?: "unknown"
        } catch (_: Exception) {
            "unknown"
        }
    }

    // Setup & Health State
    private val _hasNotificationAccess = MutableStateFlow(false)
    val hasNotificationAccess: StateFlow<Boolean> = _hasNotificationAccess.asStateFlow()

    private val _isBatteryOptimizationExempt = MutableStateFlow(false)
    val isBatteryOptimizationExempt: StateFlow<Boolean> = _isBatteryOptimizationExempt.asStateFlow()

    val isServiceConnected: StateFlow<Boolean> = NotificationRecorderService.isServiceConnected

    val themeMode: StateFlow<ThemeMode> = preferencesRepository.themeModeFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemeMode.LIGHT)

    val defaultPolicy: StateFlow<RecordingPolicy> = preferencesRepository.defaultPolicyFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RecordingPolicy.TEMPORARY)

    val favoriteApps: StateFlow<Set<String>> = preferencesRepository.favoriteAppsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val defaultRetentionHours: StateFlow<Long> = preferencesRepository.defaultRetentionHoursFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 168L)

    val isSetupCompleted: StateFlow<Boolean> = preferencesRepository.isSetupCompletedFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val allAppPolicies: StateFlow<List<AppPolicy>> = repository.allAppPolicies
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allChatPolicies: StateFlow<List<ChatPolicy>> = repository.allChatPolicies
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allExclusionRules: StateFlow<List<ExclusionRule>> = repository.allExclusionRules
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _diagnosticEntries = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val diagnosticEntries: StateFlow<List<DiagnosticLogEntry>> = _diagnosticEntries.asStateFlow()

    private val _diagnosticSizeBytes = MutableStateFlow(0L)
    val diagnosticSizeBytes: StateFlow<Long> = _diagnosticSizeBytes.asStateFlow()

    val allGaps: StateFlow<List<CaptureGap>> = repository.allGaps
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val gapCount: StateFlow<Int> = repository.gapCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val recordedPackages: StateFlow<List<String>> = repository.recordedPackages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val latestNotification: StateFlow<NotificationItem?> = repository.latestNotification
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Timeline Filter State
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedType = MutableStateFlow<NotificationType?>(null)
    val selectedType: StateFlow<NotificationType?> = _selectedType.asStateFlow()

    private val _selectedDateFilter = MutableStateFlow(DateFilter.ALL)
    val selectedDateFilter: StateFlow<DateFilter> = _selectedDateFilter.asStateFlow()

    private val _selectedPackage = MutableStateFlow<String?>(null)
    val selectedPackage: StateFlow<String?> = _selectedPackage.asStateFlow()

    private val _selectedSender = MutableStateFlow<String?>(null)
    val selectedSender: StateFlow<String?> = _selectedSender.asStateFlow()

    private val _isSortNewestFirst = MutableStateFlow(true)
    val isSortNewestFirst: StateFlow<Boolean> = _isSortNewestFirst.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<Long>>(emptySet())
    val selectedIds: StateFlow<Set<Long>> = _selectedIds.asStateFlow()

    private val _isMultiSelectMode = MutableStateFlow(false)
    val isMultiSelectMode: StateFlow<Boolean> = _isMultiSelectMode.asStateFlow()

    val mediaAttachmentCount: StateFlow<Int> = repository.attachmentCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val totalMediaSizeBytes: StateFlow<Long> = repository.totalMediaSizeBytes
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0L)

    private data class TimelineQuerySpec(
        val query: String,
        val type: NotificationType?,
        val dateFilter: DateFilter,
        val pkg: String?,
        val sender: String?,
        val newestFirst: Boolean
    )

    /**
     * Infinite-scrolling Room Paging 3 stream for the main Timeline.
     * Loads records in small batches (pageSize=30) directly from SQLite as the user scrolls.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val pagedTimeline: Flow<PagingData<NotificationItem>> = combine(
        _searchQuery,
        _selectedType,
        _selectedDateFilter,
        _selectedPackage,
        _selectedSender,
        _isSortNewestFirst
    ) { params ->
        TimelineQuerySpec(
            query = params[0] as String,
            type = params[1] as NotificationType?,
            dateFilter = params[2] as DateFilter,
            pkg = params[3] as String?,
            sender = params[4] as String?,
            newestFirst = params[5] as Boolean
        )
    }.flatMapLatest { spec ->
        val (minTs, maxTs) = dateRangeFor(spec.dateFilter)
        repository.getPagedNotifications(
            query = spec.query,
            type = spec.type,
            packageName = spec.pkg,
            sender = spec.sender,
            minTimestamp = minTs,
            maxTimestamp = maxTs,
            newestFirst = spec.newestFirst,
            pageSize = 30
        ).map { pagingData ->
            pagingData.filter { !NotificationProcessor.isRedundantSummaryOrEmpty(it) }
        }
    }.cachedIn(viewModelScope)

    fun pagedAppNotifications(
        packageName: String,
        query: String,
        newestFirst: Boolean
    ): Flow<PagingData<NotificationItem>> {
        return repository.getPagedNotifications(
            query = query,
            packageName = packageName,
            newestFirst = newestFirst,
            pageSize = 30
        ).map { pagingData ->
            pagingData.filter { !NotificationProcessor.isRedundantSummaryOrEmpty(it) }
        }
    }

    fun pagedChatMessages(
        packageName: String,
        conversationId: String,
        query: String,
        newestFirst: Boolean = true
    ): Flow<PagingData<NotificationItem>> {
        return repository.getPagedNotifications(
            query = query,
            packageName = packageName,
            conversationId = conversationId,
            newestFirst = newestFirst,
            pageSize = 30
        ).map { pagingData ->
            pagingData.filter { !NotificationProcessor.isRedundantSummaryOrEmpty(it) }
        }
    }

    fun pagedApps(
        query: String,
        onlyFavorites: Boolean,
        favoritePackages: Set<String>
    ): Flow<PagingData<AppGroupSummary>> {
        return repository.getPagedApps(
            query = query,
            onlyFavorites = onlyFavorites,
            favoritePackages = favoritePackages,
            pageSize = 30
        )
    }

    fun pagedAppConversations(
        packageName: String,
        query: String,
        newestFirst: Boolean = true
    ): Flow<PagingData<ConversationGroupSummary>> {
        return repository.getPagedConversationsForApp(
            packageName = packageName,
            query = query,
            newestFirst = newestFirst,
            pageSize = 30
        )
    }

    private fun dateRangeFor(dateFilter: DateFilter): Pair<Long?, Long?> {
        if (dateFilter == DateFilter.ALL) return null to null
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = calendar.timeInMillis
        val yesterdayStart = todayStart - 86_400_000L
        val last7DaysStart = todayStart - (6 * 86_400_000L)
        return when (dateFilter) {
            DateFilter.ALL -> null to null
            DateFilter.TODAY -> todayStart to null
            DateFilter.YESTERDAY -> yesterdayStart to todayStart
            DateFilter.LAST_7_DAYS -> last7DaysStart to null
        }
    }

    // Filtered Notifications Stream (used by Apps/Chats summary grouping and bulk exports)
    val timelineState: StateFlow<TimelineUiState> = combine(
        _searchQuery.flatMapLatest { query -> repository.searchNotifications(query) },
        _searchQuery,
        _selectedType,
        _selectedDateFilter,
        _selectedPackage,
        _selectedSender,
        _isSortNewestFirst,
        _selectedIds,
        _isMultiSelectMode
    ) { params ->
        @Suppress("UNCHECKED_CAST")
        val rawList = params[0] as List<NotificationItem>
        val query = params[1] as String
        val type = params[2] as NotificationType?
        val dateFilter = params[3] as DateFilter
        val pkg = params[4] as String?
        val sender = params[5] as String?
        val newestFirst = params[6] as Boolean
        val selected = params[7] as Set<Long>
        val multiSelect = params[8] as Boolean

        val calendar = Calendar.getInstance()
        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)
        val todayStart = calendar.timeInMillis
        val yesterdayStart = todayStart - 86400000L
        val last7DaysStart = todayStart - (6 * 86400000L)

        val cleanList = DeduplicationEngine.deduplicateForDisplay(
            rawList.filterNot { NotificationProcessor.isRedundantSummaryOrEmpty(it) }
        )
        val senders = cleanList.mapNotNull { it.sender?.takeIf { s -> s.isNotBlank() } }.distinct().sorted()

        val filtered = cleanList.filter { item ->
            val matchesType = type == null || item.type == type
            val matchesPkg = pkg == null || item.packageName == pkg
            val matchesSender = sender == null || item.sender.equals(sender, ignoreCase = true)
            val matchesDate = when (dateFilter) {
                DateFilter.ALL -> true
                DateFilter.TODAY -> item.timestamp >= todayStart
                DateFilter.YESTERDAY -> item.timestamp in yesterdayStart until todayStart
                DateFilter.LAST_7_DAYS -> item.timestamp >= last7DaysStart
            }
            matchesType && matchesPkg && matchesSender && matchesDate
        }.let { list ->
            if (newestFirst) list.sortedByDescending { it.timestamp }
            else list.sortedBy { it.timestamp }
        }

        TimelineUiState(
            notifications = filtered,
            searchQuery = query,
            selectedType = type,
            selectedDateFilter = dateFilter,
            selectedPackage = pkg,
            selectedSender = sender,
            availableSenders = senders,
            isSortNewestFirst = newestFirst,
            selectedIds = selected,
            isMultiSelectMode = multiSelect,
            totalCount = cleanList.size
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), TimelineUiState())

    val healthState: StateFlow<RecorderHealth> = combine(
        isServiceConnected,
        _hasNotificationAccess,
        _isBatteryOptimizationExempt,
        latestNotification,
        gapCount,
        allGaps
    ) { params ->
        val connected = params[0] as Boolean
        val access = params[1] as Boolean
        val battery = params[2] as Boolean
        val latest = params[3] as NotificationItem?
        val gapsCount = params[4] as Int
        @Suppress("UNCHECKED_CAST")
        val gapsList = params[5] as List<CaptureGap>
        val ready = access && battery
        RecorderHealth(
            isConnected = connected,
            hasNotificationAccess = access,
            isBatteryOptimizationExempt = battery,
            lastNotificationTime = latest?.timestamp,
            possibleGapsCount = gapsCount,
            recentGaps = gapsList.take(10),
            isReady = ready
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RecorderHealth())

    init {
        refreshPermissionStates()
        // Clean expired records and auto-seed sample chats if database is fresh
        viewModelScope.launch(Dispatchers.IO) {
            repository.cleanExpired()
            if (repository.getNotificationCount() == 0) {
                loadDemoData()
            }
        }
    }

    fun refreshPermissionStates() {
        _hasNotificationAccess.value = NotificationRecorderService.isNotificationAccessGranted(context)
        _isBatteryOptimizationExempt.value = checkBatteryOptimizationExemption(context)
    }

    private fun checkBatteryOptimizationExemption(ctx: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val powerManager = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            powerManager?.isIgnoringBatteryOptimizations(ctx.packageName) ?: false
        } else {
            true
        }
    }

    // Filter Actions
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSelectedType(type: NotificationType?) {
        _selectedType.value = type
    }

    fun setSelectedDateFilter(filter: DateFilter) {
        _selectedDateFilter.value = filter
    }

    fun setSelectedPackage(pkg: String?) {
        _selectedPackage.value = pkg
    }

    fun setSelectedSender(sender: String?) {
        _selectedSender.value = sender
    }

    fun toggleSortOrder() {
        _isSortNewestFirst.value = !_isSortNewestFirst.value
    }

    // Multi-select Actions
    fun toggleMultiSelectMode() {
        val newMode = !_isMultiSelectMode.value
        _isMultiSelectMode.value = newMode
        if (!newMode) {
            _selectedIds.value = emptySet()
        }
    }

    fun toggleSelection(id: Long) {
        val current = _selectedIds.value.toMutableSet()
        if (current.contains(id)) {
            current.remove(id)
        } else {
            current.add(id)
        }
        _selectedIds.value = current
        if (current.isEmpty() && _isMultiSelectMode.value) {
            // Keep in multi-select mode if explicitly opened
        }
    }

    fun selectAll(ids: List<Long>) {
        _selectedIds.value = ids.toSet()
        _isMultiSelectMode.value = true
    }

    fun clearSelection() {
        _selectedIds.value = emptySet()
        _isMultiSelectMode.value = false
    }

    // Deletion Actions
    fun deleteNotification(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteById(id)
        }
    }

    fun deleteNotifications(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteByIds(ids)
        }
    }

    fun deleteSelectedNotifications() {
        val ids = _selectedIds.value.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteByIds(ids)
            clearSelection()
        }
    }

    fun deleteByPackage(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteByPackage(packageName)
            if (_selectedPackage.value == packageName) {
                _selectedPackage.value = null
            }
        }
    }

    fun deleteByConversation(packageName: String, conversationId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteByConversation(packageName, conversationId)
        }
    }

    fun deleteByPackages(packageNames: List<String>) {
        if (packageNames.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            packageNames.forEach { pkg ->
                repository.deleteByPackage(pkg)
                if (_selectedPackage.value == pkg) {
                    _selectedPackage.value = null
                }
            }
        }
    }

    fun deleteByConversations(targets: List<Pair<String, String>>) {
        if (targets.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            targets.forEach { (pkg, convId) ->
                repository.deleteByConversation(pkg, convId)
            }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteAll()
            clearSelection()
        }
    }

    fun cleanExpiredNow(onComplete: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val count = repository.cleanExpired()
            onComplete(count)
        }
    }

    // Policy Configuration
    fun setAppPolicy(packageName: String, appName: String, policy: RecordingPolicy, retentionHours: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setAppPolicy(packageName, appName, policy, retentionHours)
        }
    }

    fun deleteAppPolicy(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteAppPolicy(packageName)
        }
    }

    fun setChatPolicy(packageName: String, conversationId: String, conversationName: String, policy: RecordingPolicy, retentionHours: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setChatPolicy(packageName, conversationId, conversationName, policy, retentionHours)
        }
    }

    fun deleteChatPolicy(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteChatPolicy(id)
        }
    }

    fun setDefaultPolicy(policy: RecordingPolicy) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setDefaultPolicy(policy)
        }
    }

    fun setDefaultRetentionHours(hours: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setDefaultRetentionHours(hours)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setThemeMode(mode)
        }
    }

    fun completeSetup() {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setSetupCompleted(true)
        }
    }

    fun clearCaptureGaps() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearGaps()
        }
    }

    fun toggleFavoriteApp(packageName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.toggleFavoriteApp(packageName)
        }
    }

    fun setFavoriteApp(packageName: String, isFavorite: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            preferencesRepository.setFavoriteApp(packageName, isFavorite)
        }
    }

    /**
     * Load realistic demo/dummy notifications & chat threads to demonstrate
     * WhatsApp deleted messages recovery, Telegram groups, nested chats inside apps,
     * long notifications, and clickable URLs.
     */
    fun loadDemoData() {
        viewModelScope.launch(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val min = 60 * 1000L

            // 1. Mark WhatsApp and Telegram as favorites by default for demo
            preferencesRepository.setFavoriteApp("com.whatsapp", true)
            preferencesRepository.setFavoriteApp("org.telegram.messenger", true)

            // 2. WhatsApp - Sarah Connor (Includes recovered deleted message demo & URLs)
            val waSarahMessages = listOf(
                Pair(now - 55 * min, "Hey! Are you still joining us for dinner tonight? 🍕 Check out the venue menu: https://bellabistro.example.com/menu"),
                Pair(now - 48 * min, "We booked a table for 8:00 PM here: https://maps.google.com/?q=Bella+Italia+Bistro+Downtown"),
                Pair(now - 38 * min, "Actually don't tell Mark yet, we bought him the gift! 🤫"), // Original message recorded
                Pair(now - 37 * min, "This message was deleted"), // Deleted notification
                Pair(now - 25 * min, "See you there! Let me know when you leave.")
            )
            waSarahMessages.forEachIndexed { idx, (ts, text) ->
                val parsed = NotificationProcessor.ParsedNotification(
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    notificationKey = "wa_sarah_${idx}_$ts",
                    timestamp = ts,
                    title = "Sarah Connor",
                    text = text,
                    sender = "Sarah Connor",
                    conversationId = "wa_sarah_connor",
                    conversationName = "Sarah Connor",
                    isOngoing = false
                )
                notificationProcessor.processNotification(parsed)
            }

            // 3. WhatsApp - Weekend Trip Group
            val waGroupMessages = listOf(
                Triple("Alex", now - 140 * min, "Who is bringing the camping gear for the hike? 🏕️ Campsite details: https://recreation.gov/camping/sites/84210"),
                Triple("Emma", now - 120 * min, "I packed the tent, sleeping bags, and portable stove. Weather forecast looks sunny: https://weather.com/forecast/mountain-valley"),
                Triple("Alex", now - 95 * min, "Awesome! I'll bring the coolers and water packs."),
                Triple("David", now - 80 * min, "I will pick up the groceries on Friday morning.")
            )
            waGroupMessages.forEachIndexed { idx, (sender, ts, text) ->
                val parsed = NotificationProcessor.ParsedNotification(
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    notificationKey = "wa_group_${idx}_$ts",
                    timestamp = ts,
                    title = "Weekend Trip Group",
                    text = text,
                    sender = sender,
                    conversationId = "wa_trip_group",
                    conversationName = "Weekend Trip Group",
                    isOngoing = false
                )
                notificationProcessor.processNotification(parsed)
            }

            // 4. WhatsApp - Tech Support
            val waTechMessages = listOf(
                Pair(now - 220 * min, "Hello! Your support ticket #TK-84920 has been updated. Please verify your identity at https://account.security.example.com/verify?id=84920"),
                Pair(now - 210 * min, "Your cloud backup sync was completed successfully.")
            )
            waTechMessages.forEachIndexed { idx, (ts, text) ->
                val parsed = NotificationProcessor.ParsedNotification(
                    packageName = "com.whatsapp",
                    appName = "WhatsApp",
                    notificationKey = "wa_tech_${idx}_$ts",
                    timestamp = ts,
                    title = "Tech Support",
                    text = text,
                    sender = "Tech Support",
                    conversationId = "wa_tech_support",
                    conversationName = "Tech Support",
                    isOngoing = false
                )
                notificationProcessor.processNotification(parsed)
            }

            // 5. Telegram - Dev Team 🚀
            val tgMessages = listOf(
                Triple("Alex Dev", now - 180 * min, "🚀 Production release v2.4.0 deployed successfully. Changelog available at https://github.com/android/architecture-samples/releases/tag/v2.4.0"),
                Triple("Bot", now - 175 * min, "Database migration finished in 312ms. Check metrics at https://grafana.internal.infra.net/d/prod-metrics"),
                Triple("Alex Dev", now - 150 * min, "All health probes returning 200 OK ✅ Read the Jetpack Compose docs at https://developer.android.com/jetpack/compose")
            )
            tgMessages.forEachIndexed { idx, (sender, ts, text) ->
                val parsed = NotificationProcessor.ParsedNotification(
                    packageName = "org.telegram.messenger",
                    appName = "Telegram",
                    notificationKey = "tg_dev_${idx}_$ts",
                    timestamp = ts,
                    title = "Dev Team 🚀",
                    text = text,
                    sender = sender,
                    conversationId = "tg_dev_team",
                    conversationName = "Dev Team 🚀",
                    isOngoing = false
                )
                notificationProcessor.processNotification(parsed)
            }

            // 6. Telegram - Alex Dev (Direct chat)
            val tgDirectMessages = listOf(
                Pair(now - 90 * min, "Hey, can you review my pull request when you get a chance? https://github.com/kotlin/jetpack-compose/pull/1482"),
                Pair(now - 70 * min, "Thanks! Let's sync on Google Meet tomorrow: https://meet.google.com/abc-defg-hij")
            )
            tgDirectMessages.forEachIndexed { idx, (ts, text) ->
                val parsed = NotificationProcessor.ParsedNotification(
                    packageName = "org.telegram.messenger",
                    appName = "Telegram",
                    notificationKey = "tg_direct_${idx}_$ts",
                    timestamp = ts,
                    title = "Alex Dev",
                    text = text,
                    sender = "Alex Dev",
                    conversationId = "tg_alex_dev",
                    conversationName = "Alex Dev",
                    isOngoing = false
                )
                notificationProcessor.processNotification(parsed)
            }

            // 7. Instagram - Direct Message & Community
            val igParsed = NotificationProcessor.ParsedNotification(
                packageName = "com.instagram.android",
                appName = "Instagram",
                notificationKey = "ig_dm_${now - 200 * min}",
                timestamp = now - 200 * min,
                title = "sophie_art",
                text = "Sent you a post: Check out this new digital illustration ✨ View it at https://instagram.com/p/DF2918a",
                sender = "sophie_art",
                conversationId = "ig_sophie",
                conversationName = "sophie_art",
                isOngoing = false
            )
            notificationProcessor.processNotification(igParsed)

            // 8. Google Messages - Bank OTP & Delivery Package (Long Message with links)
            val smsParsed = NotificationProcessor.ParsedNotification(
                packageName = "com.google.android.apps.messaging",
                appName = "Messages",
                notificationKey = "sms_bank_${now - 300 * min}",
                timestamp = now - 300 * min,
                title = "BankOfAmerica",
                text = "Your one-time verification code is 591032. Valid for 10 minutes. For fraud protection visit https://bankofamerica.com/security",
                sender = "BankOfAmerica",
                conversationId = "sms_bank_boa",
                conversationName = "BankOfAmerica",
                isOngoing = false
            )
            notificationProcessor.processNotification(smsParsed)

            val dhlParsed = NotificationProcessor.ParsedNotification(
                packageName = "com.google.android.apps.messaging",
                appName = "Messages",
                notificationKey = "sms_dhl_${now - 260 * min}",
                timestamp = now - 260 * min,
                title = "DHL Express Delivery",
                text = "Your shipment #DHL-9482103 is scheduled for delivery today between 2:00 PM - 5:00 PM. Requires signature. Live GPS driver tracking: https://dhl.com/track/9482103 or manage delivery preferences at https://delivery.dhl.com/manage",
                sender = "DHL Express",
                conversationId = "sms_dhl",
                conversationName = "DHL Express",
                isOngoing = false
            )
            notificationProcessor.processNotification(dhlParsed)

            // 9. Long Detailed Notification (Flight Confirmation & Itinerary)
            val flightLongText = """
                CONFIRMED: Flight UA 842 from San Francisco (SFO) to New York (JFK).
                Departure: Tomorrow at 08:30 AM (Terminal 3, Gate G92).
                Arrival: Tomorrow at 04:55 PM (Terminal 4).
                Passenger: John Doe (Seat 14A - Window).
                Baggage: 1 Carry-on included, 1 Checked bag confirmed.
                Check-in online & view boarding pass: https://united.com/checkin/CONF8912
                Airport terminal map & live transit: https://flysfo.com/maps/terminal-3
                Need flight support? Visit https://united.com/help or call 1-800-UNITED-1.
            """.trimIndent()

            val flightParsed = NotificationProcessor.ParsedNotification(
                packageName = "com.united.mobile.android",
                appName = "United Airlines",
                notificationKey = "flight_ua842_${now - 360 * min}",
                timestamp = now - 360 * min,
                title = "Flight UA842 Boarding Pass Ready",
                text = flightLongText,
                sender = "United Airlines",
                conversationId = null,
                conversationName = null,
                isOngoing = false
            )
            notificationProcessor.processNotification(flightParsed)

            // 10. System Alert
            val sysParsed = NotificationProcessor.ParsedNotification(
                packageName = "android",
                appName = "Android System",
                notificationKey = "sys_update_${now - 400 * min}",
                timestamp = now - 400 * min,
                title = "System update ready",
                text = "Security patch August 2026 installed. See what's new at https://source.android.com/security/bulletin/2026-08-01. Restart your device to apply changes.",
                sender = null,
                conversationId = null,
                conversationName = null,
                isOngoing = false
            )
            notificationProcessor.processNotification(sysParsed)
        }
    }

    // Sample / Test notification recording helper
    fun injectSampleNotification(title: String, text: String, appName: String = "Test Messenger", pkg: String = "com.sample.chat", isMessaging: Boolean = true) {
        viewModelScope.launch(Dispatchers.IO) {
            val parsed = NotificationProcessor.ParsedNotification(
                packageName = pkg,
                appName = appName,
                notificationKey = "${pkg}_sample_${System.currentTimeMillis()}",
                timestamp = System.currentTimeMillis(),
                title = title,
                text = text,
                sender = if (isMessaging) "Alice" else null,
                conversationId = if (isMessaging) "chat_general" else null,
                conversationName = if (isMessaging) "General Discussion" else null,
                isOngoing = false
            )
            notificationProcessor.processNotification(parsed)
        }
    }

    // Export format generators
    fun getExportText(items: List<NotificationItem>): String = repository.exportAsText(items)
    fun getExportCsv(items: List<NotificationItem>): String = repository.exportAsCsv(items)
    fun getExportJson(items: List<NotificationItem>): String = repository.exportAsJson(items)

    // Quick per-app recording disable/enable
    fun disableRecordingForApp(packageName: String, appName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val hours = preferencesRepository.defaultRetentionHoursFlow.first()
            repository.setAppPolicy(packageName, appName, RecordingPolicy.IGNORE, hours)
        }
    }

    // Exclusion Rules Management
    fun addExclusionRule(
        pattern: String,
        matchType: ExclusionMatchType,
        packageName: String? = null,
        description: String = ""
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addExclusionRule(pattern, matchType, packageName, description, isEnabled = true)
        }
    }

    fun toggleExclusionRule(id: Long, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setExclusionRuleEnabled(id, enabled)
        }
    }

    fun deleteExclusionRule(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteExclusionRule(id)
        }
    }

    // Diagnostics Management
    fun refreshDiagnostics() {
        viewModelScope.launch(Dispatchers.IO) {
            _diagnosticEntries.value = diagnosticsLogger.getEntries()
            _diagnosticSizeBytes.value = diagnosticsLogger.getLogSizeBytes()
        }
    }

    fun getDiagnosticsReport(): String {
        return diagnosticsLogger.buildFormattedReport(appDisplayName)
    }

    fun clearDiagnostics() {
        viewModelScope.launch(Dispatchers.IO) {
            diagnosticsLogger.clearLogs()
            _diagnosticEntries.value = emptyList()
            _diagnosticSizeBytes.value = 0L
        }
    }

    // SAF JSON Backup & Restore (excludes credentials & diagnostics)
    suspend fun buildBackupJson(): String = withContext(Dispatchers.IO) {
        val payload = BackupPayload(
            themeMode = preferencesRepository.themeModeFlow.first(),
            defaultPolicy = preferencesRepository.defaultPolicyFlow.first(),
            defaultRetentionHours = preferencesRepository.defaultRetentionHoursFlow.first(),
            favoriteApps = preferencesRepository.favoriteAppsFlow.first(),
            notifications = repository.getAllNotificationsOnce(),
            appPolicies = repository.getAllAppPoliciesOnce(),
            chatPolicies = repository.getAllChatPoliciesOnce(),
            exclusionRules = repository.getAllExclusionRulesOnce()
        )
        BackupManager.exportToJson(payload)
    }

    fun restoreFromBackupJson(rawJson: String, onResult: (success: Boolean, message: String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            when (val result = BackupManager.parseAndValidate(rawJson)) {
                is BackupValidationResult.Invalid -> {
                    diagnosticsLogger.logWarn("BackupRestore", result.reason)
                    refreshDiagnostics()
                    withContext(Dispatchers.Main) {
                        onResult(false, result.reason)
                    }
                }
                is BackupValidationResult.Valid -> {
                    try {
                        val payload = result.payload
                        preferencesRepository.setThemeMode(payload.themeMode)
                        preferencesRepository.setDefaultPolicy(payload.defaultPolicy)
                        preferencesRepository.setDefaultRetentionHours(payload.defaultRetentionHours)
                        preferencesRepository.replaceFavoriteApps(payload.favoriteApps)
                        payload.appPolicies.forEach { policy ->
                            repository.setAppPolicy(policy.packageName, policy.appName, policy.policy, policy.retentionDurationHours)
                        }
                        payload.chatPolicies.forEach { policy ->
                            repository.setChatPolicy(
                                policy.packageName,
                                policy.conversationId,
                                policy.conversationName,
                                policy.policy,
                                policy.retentionDurationHours
                            )
                        }
                        val existingRules = repository.getAllExclusionRulesOnce()
                            .map { "${it.matchType.name}|${it.pattern.lowercase()}|${it.packageName.orEmpty().lowercase()}" }
                            .toSet()
                        payload.exclusionRules.forEach { rule ->
                            val key = "${rule.matchType.name}|${rule.pattern.lowercase()}|${rule.packageName.orEmpty().lowercase()}"
                            if (!existingRules.contains(key)) {
                                repository.addExclusionRule(
                                    pattern = rule.pattern,
                                    matchType = rule.matchType,
                                    packageName = rule.packageName,
                                    description = rule.description,
                                    isEnabled = rule.isEnabled
                                )
                            }
                        }
                        val addedCount = repository.insertNotificationsIfMissing(payload.notifications)
                        withContext(Dispatchers.Main) {
                            onResult(
                                true,
                                "Restored $addedCount notifications, ${payload.appPolicies.size} app policies, and ${payload.exclusionRules.size} rules."
                            )
                        }
                    } catch (e: Exception) {
                        diagnosticsLogger.logError("BackupRestore", "Failed restoring validated backup", e)
                        refreshDiagnostics()
                        withContext(Dispatchers.Main) {
                            onResult(false, "Restore failed: ${e.localizedMessage ?: "unexpected error"}")
                        }
                    }
                }
            }
        }
    }
}
