package com.example.service

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.local.AppDatabase
import com.example.data.logging.DiagnosticsLogger
import com.example.data.repository.NotificationRepository
import com.example.data.repository.PreferencesRepository
import com.example.domain.engine.NotificationProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NotificationRecorderService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var processor: NotificationProcessor
    private lateinit var repository: NotificationRepository
    private lateinit var preferencesRepository: PreferencesRepository
    private lateinit var logger: DiagnosticsLogger

    companion object {
        private const val TAG = "NotifRecorderService"

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected: StateFlow<Boolean> = _isServiceConnected.asStateFlow()

        fun isNotificationAccessGranted(context: Context): Boolean {
            val enabledListeners = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false

            val myComponent = ComponentName(context, NotificationRecorderService::class.java).flattenToString()
            val myComponentShort = ComponentName(context, NotificationRecorderService::class.java).flattenToShortString()
            return enabledListeners.contains(myComponent) || enabledListeners.contains(myComponentShort)
        }
    }

    override fun onCreate() {
        super.onCreate()
        logger = DiagnosticsLogger.getInstance(applicationContext)
        logger.installUncaughtExceptionHandler()
        val db = AppDatabase.getInstance(applicationContext)
        preferencesRepository = PreferencesRepository(applicationContext)
        repository = NotificationRepository(db)
        val mediaCaptureManager = com.example.data.media.MediaCaptureManager(
            context = applicationContext,
            attachmentDao = db.attachmentDao(),
            logger = logger
        )
        processor = NotificationProcessor(
            context = applicationContext,
            notificationDao = db.notificationDao(),
            policyDao = db.policyDao(),
            exclusionRuleDao = db.exclusionRuleDao(),
            preferencesRepository = preferencesRepository,
            attachmentDao = db.attachmentDao(),
            mediaCaptureManager = mediaCaptureManager
        )
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isServiceConnected.value = true

        serviceScope.launch {
            try {
                // Opportunistic expired record cleanup on listener reconnect (no polling)
                repository.cleanExpired()

                val lastDisconnect = preferencesRepository.lastDisconnectTimestampFlow.first()
                if (lastDisconnect != null && lastDisconnect > 0) {
                    val now = System.currentTimeMillis()
                    val gapDuration = now - lastDisconnect
                    if (gapDuration >= 5000L) {
                        repository.recordGap(
                            disconnectedAt = lastDisconnect,
                            reconnectedAt = now,
                            reason = "Listener disconnected for ${gapDuration / 1000}s"
                        )
                    }
                    preferencesRepository.setLastDisconnectTimestamp(null)
                }

                reconcileActiveNotifications()
            } catch (e: Exception) {
                logger.logError(TAG, "Error handling onListenerConnected", e)
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isServiceConnected.value = false
        logger.logWarn(TAG, "NotificationListenerService disconnected")

        val disconnectTime = System.currentTimeMillis()
        serviceScope.launch {
            try {
                preferencesRepository.setLastDisconnectTimestamp(disconnectTime)
            } catch (e: Exception) {
                logger.logError(TAG, "Error recording disconnect timestamp", e)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, NotificationRecorderService::class.java))
            } catch (e: Exception) {
                logger.logError(TAG, "Failed to request listener rebind", e)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return
        // Never record our own notifications to avoid feedback loops
        if (sbn.packageName == packageName) return
        // Ignore Android/System UI screenshot notifications immediately (including attached images)
        if (com.example.domain.engine.ScreenshotExclusionFilter.isScreenshotNotification(sbn)) return

        serviceScope.launch {
            try {
                val parsed = processor.parseStatusBarNotification(sbn)
                processor.processNotification(parsed)
            } catch (e: Exception) {
                logger.logError(TAG, "Error processing notification from ${sbn.packageName}", e)
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn == null) return

        try {
            processor.onNotificationRemoved(sbn)
        } catch (e: Exception) {
            logger.logError(TAG, "Error handling notification removal", e)
        }
    }

    private suspend fun reconcileActiveNotifications() {
        try {
            val active = activeNotifications ?: return
            for (sbn in active) {
                if (sbn.packageName == packageName) continue
                if (com.example.domain.engine.ScreenshotExclusionFilter.isScreenshotNotification(sbn)) continue
                val parsed = processor.parseStatusBarNotification(sbn)
                processor.processNotification(parsed)
            }
        } catch (e: Exception) {
            logger.logError(TAG, "Error reconciling active notifications", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        _isServiceConnected.value = false
        serviceScope.cancel()
    }
}
