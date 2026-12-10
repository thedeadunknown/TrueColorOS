package com.truecoloros.app.access

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.ServiceCompat
import com.truecoloros.app.MainActivity
import com.truecoloros.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * Keeps the pairing flow alive while the system "Pair device with pairing code" dialog is open.
 *
 * The dialog cancels as soon as another app comes to the front, so the code cannot be typed into
 * TrueColorOS itself. Like Shizuku, this service puts the code field into a notification: the
 * notification shade floats above Settings without backgrounding it, so the user can read the
 * code from the dialog and submit it without ever leaving the dialog.
 *
 * The service discovers the short-lived pairing ports over mDNS, pairs, then connects to the
 * wireless debugging port and reports progress through the same preference keys the app polls.
 */
class AdbPairingService : Service() {

    private data class PairPoint(val host: String?, val port: Int)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val prefs by lazy { getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val notificationManager by lazy { getSystemService(NotificationManager::class.java) }

    private var discovery: AdbDiscovery? = null
    private var discoveryJob: Job? = null

    /** Pairing endpoints in discovery order; the newest dialog advertises a new port. */
    private val pairPoints = mutableListOf<PairPoint>()
    private var connectHost: String? = null
    /** Connect endpoints in priority order: the app's current port first, then mDNS, then saved. */
    private val connectPoints = mutableListOf<PairPoint>()
    private var pairingStarted = false
    private var notificationConnected = false

    private var statusText = "Waiting for the pairing dialog…"

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> cancel()
            ACTION_CODE -> {
                val code = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(KEY_CODE)
                    ?.toString()
                    ?.trim()
                if (code.isNullOrEmpty()) {
                    setStatus("No code entered. Tap the notification and type the 6-digit code.")
                    updateNotification()
                } else {
                    submitCode(code)
                }
            }
            else -> start(intent)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        discoveryJob?.cancel()
        runCatching { discovery?.close() }
        discovery = null
        scope.cancel()
        super.onDestroy()
    }

    private fun start(intent: Intent?) {
        val typedPort = intent?.getIntExtra(EXTRA_CONNECT_PORT, 0) ?: 0
        if (typedPort > 0) {
            connectPoints.add(0, PairPoint(null, typedPort))
            Log.i(TAG, "App reported wireless debugging port $typedPort")
        }
        setStatus("Waiting for the pairing dialog…")
        startForegroundCompat()
        startDiscovery()
        scope.launch {
            delay(TIMEOUT_MS)
            if (!notificationConnected) {
                setStatus("Pairing timed out. Open Developer options → Wireless debugging and try again.")
                updateNotification()
                stopSelf()
            }
        }
    }

    private fun startDiscovery() {
        if (discovery != null) return
        val mdns = AdbDiscovery(applicationContext)
        discovery = mdns
        runCatching { mdns.start() }.onFailure { Log.w(TAG, "Could not start ADB discovery", it) }
        discoveryJob = scope.launch {
            mdns.state.collect { snapshot ->
                if (!pairingStarted) {
                    val points = snapshot.pairDevices
                        .map { PairPoint(it.host, it.port) }
                        .distinctBy { it.port }
                    if (points.isNotEmpty()) {
                        val before = pairPoints.size
                        points.forEach { point ->
                            if (pairPoints.none { it.port == point.port }) pairPoints.add(point)
                        }
                        while (pairPoints.size > MAX_PAIR_POINTS) pairPoints.removeAt(0)
                        val newest = points.last()
                        if (points.size != before) {
                            setStatus(
                                "Pairing port ${newest.port} found. Enter the 6-digit code in this notification.",
                            )
                            updateNotification()
                        }
                    }
                }
                snapshot.connectDevices.firstOrNull()?.let { endpoint ->
                    if (!notificationConnected) {
                        connectHost = endpoint.host
                        if (connectPoints.none { it.port == endpoint.port }) {
                            connectPoints.add(PairPoint(endpoint.host, endpoint.port))
                            while (connectPoints.size > MAX_CONNECT_POINTS) {
                                connectPoints.removeAt(connectPoints.lastIndex)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun submitCode(code: String) {
        if (pairingStarted) return
        setStatus("Looking for the pairing port…")
        updateNotification()
        scope.launch { pair(code) }
    }

    private suspend fun pair(code: String) {
        val deadline = System.currentTimeMillis() + PAIR_PORT_WAIT_MS
        while (pairPoints.isEmpty() && System.currentTimeMillis() < deadline) delay(200)
        if (pairPoints.isEmpty()) {
            setStatus("No pairing port found. Keep the pair-with-code dialog open, then enter the code again.")
            updateNotification()
            return
        }

        pairingStarted = true
        setStatus("Pairing…")
        updateNotification()

        var lastError: String? = null
        for (point in pairPoints.asReversed()) {
            val result = AdbBridge.pair(applicationContext, point.host, point.port, code)
            if (result.isSuccess) {
                Log.i(TAG, "Paired on port ${point.port}")
                setStatus("Paired. Connecting…")
                updateNotification()
                val connected = awaitConnection()
                if (connected > 0) {
                    onConnected(connected)
                } else {
                    setStatus("Paired. Open Wireless debugging, then tap Connect in TrueColorOS with the port shown there.")
                    updateNotification()
                }
                return
            }
            lastError = result.exceptionOrNull()?.message
            Log.w(TAG, "Pairing on port ${point.port} failed: $lastError")
        }

        pairingStarted = false
        setStatus("Pairing failed: ${lastError ?: "no pairing service answered"}")
        updateNotification()
    }

    /** The wireless debugging port is separate from the short-lived pairing port. */
    private suspend fun awaitConnection(): Int {
        val deadline = System.currentTimeMillis() + CONNECT_WAIT_MS
        while (System.currentTimeMillis() < deadline) {
            val savedPort = prefs.getInt(KEY_PORT, 0)
            if (savedPort > 0 && connectPoints.none { it.port == savedPort }) {
                connectPoints.add(PairPoint(prefs.getString(KEY_HOST, null), savedPort))
            }
            for (point in connectPoints.toList()) {
                val host = point.host ?: connectHost
                if (AdbBridge.connect(applicationContext, host, point.port)) return point.port
            }
            delay(1_200)
        }
        return 0
    }

    private fun onConnected(port: Int) {
        notificationConnected = true
        connectPoints.clear()
        setStatus("Connected on port $port. Return to TrueColorOS.")
        // Keep the sentinel the app polls; the display text above is for the notification only.
        prefs.edit()
            .putString(KEY_HOST, connectHost ?: prefs.getString(KEY_HOST, null))
            .putInt(KEY_PORT, port)
            .putString(KEY_STATUS, STATUS_CONNECTED)
            .apply()
        updateNotification()
        scope.launch {
            delay(4_000)
            stopForegroundCompat()
            stopSelf()
        }
    }

    private fun cancel() {
        setStatus("Pairing cancelled.")
        stopForegroundCompat()
        stopSelf()
    }

    private fun setStatus(text: String) {
        statusText = text
        prefs.edit().putString(KEY_STATUS, text).apply()
    }

    private fun ensureChannel() {
        // A channel's importance can never be changed after creation, and Android restores the old
        // settings if an id is deleted and recreated. The first release created this channel as
        // IMPORTANCE_LOW, which ColorOS treats as a silent notification and keeps out of the status
        // bar, so retire that id and create the pairing channel anew at high importance.
        if (notificationManager.getNotificationChannel(LEGACY_CHANNEL_ID) != null) {
            notificationManager.deleteNotificationChannel(LEGACY_CHANNEL_ID)
        }
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Wireless debugging pairing",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Shows the pairing code field while the system pairing dialog is open."
            // High importance with no sound still shows a heads-up banner and a status bar icon,
            // but does not chime. Vibration stays on so Android does not classify it as silent
            // (and therefore hide its status bar icon). Kept in line with Shizuku's channel.
            setSound(null, null)
            enableVibration(true)
            setShowBadge(false)
            setAllowBubbles(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun startForegroundCompat() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(), type)
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun updateNotification() {
        runCatching { notificationManager.notify(NOTIFICATION_ID, buildNotification()) }
    }

    private fun buildNotification(): Notification {
        val appIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent(this, MainActivity::class.java)
        appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val openApp = PendingIntent.getActivity(
            this,
            1,
            appIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val openSettings = PendingIntent.getActivity(
            this,
            2,
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, AdbPairingService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val replyIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val replyIntent = PendingIntent.getService(
            this,
            4,
            Intent(this, AdbPairingService::class.java).setAction(ACTION_CODE),
            replyIntentFlags,
        )
        val remoteInput = RemoteInput.Builder(KEY_CODE)
            .setLabel("6-digit pairing code")
            .build()

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pairing)
            .setContentTitle("Wireless debugging pairing")
            .setContentText(statusText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(statusText))
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (!notificationConnected) {
            builder.addAction(
                NotificationCompat.Action.Builder(
                    0,
                    "Enter code",
                    replyIntent,
                ).addRemoteInput(remoteInput).build(),
            )
            builder.addAction(0, "Wireless debugging", openSettings)
        }
        builder.addAction(0, "Cancel", cancelIntent)
        return builder.build()
    }

    companion object {
        private const val TAG = "AdbPairing"
        private const val LEGACY_CHANNEL_ID = "adb_pairing"
        private const val CHANNEL_ID = "adb_pairing_v2"
        private const val NOTIFICATION_ID = 0x0ADB
        private const val PREFS = "aod_preferences"
        private const val KEY_STATUS = "adb_pair_status"
        private const val KEY_PORT = "adb_port"
        private const val KEY_HOST = "adb_host"
        private const val KEY_CODE = "pairing_code"
        private const val TIMEOUT_MS = 180_000L
        private const val PAIR_PORT_WAIT_MS = 10_000L
        private const val CONNECT_WAIT_MS = 30_000L
        private const val MAX_PAIR_POINTS = 6
        private const val MAX_CONNECT_POINTS = 5

        const val STATUS_CONNECTED = "connected"
        const val ACTION_START = "com.truecoloros.app.action.PAIR_START"
        const val ACTION_CODE = "com.truecoloros.app.action.PAIR_CODE"
        const val ACTION_CANCEL = "com.truecoloros.app.action.PAIR_CANCEL"
        const val EXTRA_CONNECT_PORT = "connect_port"
    }
}
