package com.truecoloros.app.access

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Reads the code that Android shows in "Pair device with pairing code" and opens that dialog for
 * the user, so pairing needs no typing at all. The system dialog cancels as soon as another app
 * comes forward, so the code has to be taken from the screen while the dialog is still open.
 *
 * Everything the flow needs lives in SharedPreferences, because MIUI kills the app process while
 * the Settings screens are in front and the accessibility service is restarted on its own.
 */
class PairAutoService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        PairAuto.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        PairAuto.onScreen(this)
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        PairAuto.detach(this)
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        PairAuto.detach(this)
        super.onDestroy()
    }
}

internal object PairAuto {
    private const val TAG = "PairAuto"
    private const val PREFS = "aod_preferences"
    private const val KEY_ARMED_AT = "adb_pair_armed_at"
    private const val KEY_STATUS = "adb_pair_status"
    private const val KEY_NAVIGATE = "adb_pair_navigate"
    private const val KEY_PORT = "adb_port"
    private const val KEY_HOST = "adb_host"
    private const val ARM_TIMEOUT_MS = 150_000L

    const val STATUS_CONNECTED = "connected"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var service: AccessibilityService? = null
    private var busy = false
    private var lastNavAttempt = 0L
    private var lastOpenAttempt = 0L
    private var lastCode: String? = null
    private var pagePort: Int? = null

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean {
        val enabled = android.provider.Settings.Secure.getString(
            context.contentResolver,
            android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return service != null
        return enabled.split(':').any { it.contains(context.packageName) }
    }

    /** Starts the flow: the service opens Wireless debugging and the pairing dialog by itself. */
    fun arm(context: Context) {
        service = service
        lastCode = null
        pagePort = null
        prefs(context).edit()
            .putLong(KEY_ARMED_AT, System.currentTimeMillis())
            .putBoolean(KEY_NAVIGATE, true)
            .putString(KEY_STATUS, "Opening Wireless debugging…")
            .apply()
    }

    fun disarm(context: Context) {
        prefs(context).edit()
            .remove(KEY_ARMED_AT)
            .putBoolean(KEY_NAVIGATE, false)
            .apply()
    }

    fun isArmed(context: Context): Boolean {
        val armedAt = prefs(context).getLong(KEY_ARMED_AT, 0L)
        return armedAt > 0L && System.currentTimeMillis() - armedAt < ARM_TIMEOUT_MS
    }

    fun status(context: Context): String? = prefs(context).getString(KEY_STATUS, null)

    fun clearStatus(context: Context) {
        prefs(context).edit().remove(KEY_STATUS).apply()
    }

    fun attach(service: AccessibilityService) {
        this.service = service
    }

    fun detach(service: AccessibilityService) {
        if (this.service === service) this.service = null
    }

    fun onScreen(service: AccessibilityService) {
        val context = service.applicationContext
        val armedAt = prefs(context).getLong(KEY_ARMED_AT, 0L)
        if (armedAt == 0L || busy) return
        if (System.currentTimeMillis() - armedAt > ARM_TIMEOUT_MS) {
            disarm(context)
            setStatus(context, "No pairing dialog found. Tap Pair automatically again.")
            return
        }
        val root = service.rootInActiveWindow
        if (prefs(context).getBoolean(KEY_NAVIGATE, false)) {
            if (clickNode(root, "Wireless debugging")) {
                prefs(context).edit().putBoolean(KEY_NAVIGATE, false).apply()
                setStatus(context, "Opening the pairing dialog…")
                return
            }
            val now = System.currentTimeMillis()
            if (now - lastNavAttempt > 900) {
                lastNavAttempt = now
                scrollForward(root)
            }
            return
        }
        val text = StringBuilder()
        collect(root, text, 0)
        val flat = text.toString()
        val code = Regex("(?<!\\d)(\\d{6})(?!\\d)").find(flat)?.groupValues?.get(1)
        val endpoint = Regex("(\\d{1,3}(?:\\.\\d{1,3}){3}):(\\d{2,5})").find(flat)
        if (code != null && endpoint != null && code != lastCode) {
            lastCode = code
            busy = true
            Log.i(TAG, "dialog: code=" + code + " at " + endpoint.groupValues[0])
            pair(context, code, endpoint.groupValues[1], endpoint.groupValues[2].toInt())
            return
        }
        if (flat.contains("Pair device with pairing code")) {
            endpoint?.let { pagePort = it.groupValues[2].toIntOrNull() }
            val now = System.currentTimeMillis()
            if (now - lastOpenAttempt > 3000) {
                lastOpenAttempt = now
                Log.d(TAG, "opening the pairing dialog")
                clickPairRow(root)
            }
        }
    }

    private fun setStatus(context: Context, status: String) {
        prefs(context).edit().putString(KEY_STATUS, status).apply()
    }

    private fun pair(context: Context, code: String, host: String, port: Int) {
        scope.launch {
            try {
                setStatus(context, "Pairing…")
                AdbBridge.prepare(context)
                val paired = AdbBridge.pair(context, host, port, code)
                if (paired.isFailure) {
                    val message = paired.exceptionOrNull()?.message ?: "unknown error"
                    Log.w(TAG, "pairing failed: " + message)
                    setStatus(context, "Pairing failed: " + message)
                    disarm(context)
                    return@launch
                }
                setStatus(context, "Paired. Connecting…")
                val candidates = listOfNotNull(pagePort, prefs(context).getInt(KEY_PORT, 0).takeIf { it > 0 })
                    .distinct()
                for (candidate in candidates) {
                    if (AdbBridge.connect(context, host, candidate)) {
                        Log.i(TAG, "connected on port " + candidate)
                        prefs(context).edit()
                            .putString(KEY_HOST, host)
                            .putInt(KEY_PORT, candidate)
                            .putString(KEY_STATUS, STATUS_CONNECTED)
                            .apply()
                        disarm(context)
                        return@launch
                    }
                }
                setStatus(context, "Paired. Open Wireless debugging, read the port, then tap Connect.")
                disarm(context)
            } catch (error: Exception) {
                Log.w(TAG, "pairing error", error)
                setStatus(context, "Pairing failed: " + (error.message ?: error.javaClass.simpleName))
                disarm(context)
            } finally {
                busy = false
            }
        }
    }

    private fun scrollForward(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        if (root.isScrollable && root.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
        for (index in 0 until root.childCount) {
            val child = root.getChild(index) ?: continue
            if (scrollForward(child)) return true
        }
        return false
    }

    private fun clickNode(root: AccessibilityNodeInfo?, label: String): Boolean {
        if (root == null) return false
        if (root.text?.toString() == label) {
            var target: AccessibilityNodeInfo? = root
            while (target != null) {
                if (target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                target = target.parent
            }
        }
        for (index in 0 until root.childCount) {
            val child = root.getChild(index) ?: continue
            if (clickNode(child, label)) return true
        }
        return false
    }

    private fun clickPairRow(root: AccessibilityNodeInfo?): Boolean {
        if (root == null) return false
        val label = root.text?.toString()
        if (label != null && label.contains("Pair device with pairing code")) {
            var target: AccessibilityNodeInfo? = root
            while (target != null) {
                if (target.isClickable && target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
                target = target.parent
            }
        }
        for (index in 0 until root.childCount) {
            val child = root.getChild(index) ?: continue
            if (clickPairRow(child)) return true
        }
        return false
    }

    private fun collect(node: AccessibilityNodeInfo?, out: StringBuilder, depth: Int) {
        if (node == null || depth > 40) return
        node.text?.let { out.append(it).append('\n') }
        node.contentDescription?.let { out.append(it).append('\n') }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            collect(child, out, depth + 1)
        }
    }
}
