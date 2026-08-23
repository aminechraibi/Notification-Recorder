package com.example.service

import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.data.local.AppDatabase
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
        val db = AppDatabase.getInstance(applicationContext)
        preferencesRepository = PreferencesRepository(applicationContext)
        repository = NotificationRepository(db)
        processor = NotificationProcessor(
            context = applicationContext,
            notificationDao = db.notificationDao(),
            policyDao = db.policyDao(),
            preferencesRepository = preferencesRepository
        )
        Log.d(TAG, "NotificationRecorderService created")
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isServiceConnected.value = true
        Log.d(TAG, "NotificationListenerService Connected")

        serviceScope.launch {
            try {
                // Check if there was a previous disconnect gap
                val lastDisconnect = preferencesRepository.lastDisconnectTimestampFlow.first()
                if (lastDisconnect != null && lastDisconnect > 0) {
                    val now = System.currentTimeMillis()
                    val gapDuration = now - lastDisconnect
                    if (gapDuration >= 5000L) { // Gap greater than 5 seconds
                        repository.recordGap(
                            disconnectedAt = lastDisconnect,
                            reconnectedAt = now,
                            reason = "Listener disconnected for ${gapDuration / 1000}s"
                        )
                    }
                    preferencesRepository.setLastDisconnectTimestamp(null)
                }

                // Reconcile active notifications
                reconcileActiveNotifications()
            } catch (e: Exception) {
                Log.e(TAG, "Error in onListenerConnected handling", e)
            }
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isServiceConnected.value = false
        Log.w(TAG, "NotificationListenerService Disconnected")

        val disconnectTime = System.currentTimeMillis()
        serviceScope.launch {
            try {
                preferencesRepository.setLastDisconnectTimestamp(disconnectTime)
            } catch (e: Exception) {
                Log.e(TAG, "Error recording disconnect time", e)
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            try {
                requestRebind(ComponentName(this, NotificationRecorderService::class.java))
            } catch (e: Exception) {
                Log.e(TAG, "Failed to request rebind", e)
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        serviceScope.launch {
            try {
                val parsed = processor.parseStatusBarNotification(sbn)
                processor.processNotification(parsed)
            } catch (e: Exception) {
                Log.e(TAG, "Error processing posted notification from ${sbn.packageName}", e)
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        super.onNotificationRemoved(sbn)
        if (sbn == null) return

        try {
            processor.onNotificationRemoved(sbn)
        } catch (e: Exception) {
            Log.e(TAG, "Error handling notification removed", e)
        }
    }

    private suspend fun reconcileActiveNotifications() {
        try {
            val active = activeNotifications ?: return
            Log.d(TAG, "Reconciling ${active.size} active notifications")
            for (sbn in active) {
                val parsed = processor.parseStatusBarNotification(sbn)
                processor.processNotification(parsed)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error reconciling active notifications", e)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        _isServiceConnected.value = false
        serviceScope.cancel()
        Log.d(TAG, "NotificationRecorderService destroyed")
    }
}
