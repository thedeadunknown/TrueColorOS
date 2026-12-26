package com.truecoloros.app

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.truecoloros.app.access.AdbBridge
import com.truecoloros.app.access.AdbDiscovery
import com.truecoloros.app.access.AdbPairingService
import com.truecoloros.app.access.AdbShellAccess
import com.truecoloros.app.access.PairAuto
import com.truecoloros.app.access.PropReader
import com.truecoloros.app.access.RootBridge
import com.truecoloros.app.access.RootShellAccess
import com.truecoloros.app.access.RootStatus
import com.truecoloros.app.access.ShellAccess
import com.truecoloros.app.access.ShizukuBridge
import com.truecoloros.app.access.ShizukuShellAccess
import com.truecoloros.app.data.AnimSettings
import com.truecoloros.app.data.AodSettings
import com.truecoloros.app.data.DeviceInfoReader
import com.truecoloros.app.data.MemoryStore
import com.truecoloros.app.model.AccessMode
import com.truecoloros.app.model.AodPower
import com.truecoloros.app.model.AodUiState
import com.truecoloros.app.model.Notice
import com.truecoloros.app.model.ShizukuStatus
import com.truecoloros.app.model.ThemeMode
import com.truecoloros.app.model.UpdateState
import com.truecoloros.app.model.ccGlassSupported
import com.truecoloros.app.model.grantLabel
import com.truecoloros.app.model.needsAccess
import com.truecoloros.app.update.UpdateChecker
import com.truecoloros.app.update.UpdateInstaller
import com.truecoloros.app.update.UpdateNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

class AodViewModel(application: Application) : AndroidViewModel(application) {
    /** Set by the activity so the pairing notification can ask for POST_NOTIFICATIONS. */
    var requestNotifications: (() -> Unit)? = null

    private val appContext = application.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val shizukuAccess = ShizukuShellAccess()
    private val rootAccess = RootShellAccess()
    private val adbAccess = AdbShellAccess()
    private var autoPairJob: Job? = null
    private var pendingPairPort: Int? = null
    private var adbDiscovery: AdbDiscovery? = null
    private var adbDiscoveryJob: Job? = null
    private val shellMutex = Mutex()
    private var pendingApplyAod: Boolean? = null
    private var pendingApplyProp: PendingPropAction? = null
    private var pendingApplyLiveCc: Boolean? = null
    private var pendingApplyContourGlow: Boolean? = null
    private var pendingApplyWallpaperBlur: Boolean? = null
    private var pendingApplySmallestWidthDp: Int? = null
    private var pendingRestartSystemUi = false
    /** The last port that actually answered `id -u`; mDNS can still advertise stale ones. */
    private var verifiedAdbPort: Int? = null

    private var updateCheckJob: Job? = null
    private var updateDownloadJob: Job? = null
    private var downloadedUpdate: File? = null
    private var awaitingInstallPermission = false

    /** A blur toggle the user asked for while no shell access was available. */
    private data class PendingPropAction(
        val enabled: Boolean,
        val prop: String,
        val enabledKey: String,
        val backupKey: String,
        val label: String,
    )

    var uiState by mutableStateOf(loadInitialState())
        private set

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { code, result ->
        if (code != SHIZUKU_REQUEST_CODE) return@OnRequestPermissionResultListener
        viewModelScope.launch {
            val granted = result == PackageManager.PERMISSION_GRANTED
            updateShizukuStatus()
            if (granted) {
                runPendingActions("Shizuku access granted.")
            } else {
                pendingApplyAod = null
                pendingApplyProp = null
                pendingRestartSystemUi = false
                uiState = uiState.copy(restartNeedsAccess = false)
                setNotice("Shizuku permission was denied.", isError = true)
            }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        viewModelScope.launch {
            updateShizukuStatus()
            if (uiState.autoRefreshOnOpen) refreshAll()
        }
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        viewModelScope.launch {
            updateShizukuStatus()
        }
    }

    init {
        runCatching {
            Shizuku.addRequestPermissionResultListener(permissionListener)
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
        }
        loadDeviceInfo()
        updateShizukuStatus()
        AdbBridge.prepare(appContext)
        restoreAdbSession()
        if (uiState.accessMode == AccessMode.AUTO || uiState.accessMode == AccessMode.ROOT) {
            viewModelScope.launch {
                val status = RootBridge.probe()
                uiState = uiState.copy(rootStatus = status)
                if (status == RootStatus.GRANTED && uiState.autoRefreshOnOpen) {
                    refreshAll()
                }
            }
        }
        if (uiState.autoRefreshOnOpen) {
            refreshAll()
        } else {
            readAnimLevel()
        }
    }

    override fun onCleared() {
        adbDiscoveryJob?.cancel()
        adbDiscoveryJob = null
        runCatching { adbDiscovery?.close() }
        runCatching { AdbBridge.disconnect() }
        runCatching {
            Shizuku.removeRequestPermissionResultListener(permissionListener)
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
        }
        super.onCleared()
    }

    private fun loadInitialState(): AodUiState {
        val fullScreen = prefs.getBoolean(PREF_FULL_SCREEN, true)
        val allDay = prefs.getBoolean(PREF_ALL_DAY, true)
        val cached = if (MemoryStore.hasCached(appContext)) MemoryStore.load(appContext) else emptyMap()
        val power = if (cached.isNotEmpty()) evaluatePower(cached, fullScreen, allDay) else AodPower.UNKNOWN
        val accessMode = runCatching {
            AccessMode.valueOf(prefs.getString(PREF_ACCESS_MODE, AccessMode.AUTO.name) ?: AccessMode.AUTO.name)
        }.getOrDefault(AccessMode.AUTO)
        val themeMode = runCatching {
            ThemeMode.valueOf(prefs.getString(PREF_THEME_MODE, ThemeMode.DARK.name) ?: ThemeMode.DARK.name)
        }.getOrDefault(ThemeMode.DARK)

        return AodUiState(
            accessMode = accessMode,
            power = power,
            aodValues = cached,
            fullScreenAod = fullScreen,
            allDayPanoramic = allDay,
            autoRefreshOnOpen = prefs.getBoolean(PREF_AUTO_REFRESH, true),
            instantAnimApply = prefs.getBoolean(PREF_INSTANT_ANIM, false),
            ccGlassBlur = prefs.getBoolean(PREF_CC_GLASS, false),
            liveCcBlur = prefs.getBoolean(PREF_LIVE_CC_BLUR, false),
            contourGlow = prefs.getBoolean(PREF_CONTOUR_GLOW, false),
            liveAlertBlur = prefs.getBoolean(PREF_LIVE_ALERT, false),
            wallpaperBlur = prefs.getBoolean(PREF_WALLPAPER_BLUR, false),
            smallestWidthDp = appContext.resources.configuration.smallestScreenWidthDp.takeIf { it > 0 } ?: 360,
            restartPending = prefs.getBoolean(PREF_RESTART_PENDING, false),
            themeMode = themeMode,
            monetEnabled = prefs.getBoolean(PREF_MONET, false),
            keyColor = prefs.getInt(PREF_KEY_COLOR, 0),
            pureBlack = prefs.getBoolean(PREF_PURE_BLACK, false),
            blurEnabled = prefs.getBoolean(PREF_BLUR, true),
            blurIntensity = prefs.getInt(PREF_BLUR_INTENSITY, DEFAULT_BLUR_INTENSITY)
                .coerceIn(MIN_BLUR_INTENSITY, MAX_BLUR_INTENSITY),
            liquidGlassEnabled = prefs.getBoolean(PREF_LIQUID_GLASS, true),
            floatingBottomBar = prefs.getBoolean(PREF_FLOATING_BOTTOM_BAR, false),
        )
    }

    private fun loadDeviceInfo() {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { DeviceInfoReader.read(appContext) }
            uiState = uiState.copy(device = info)
            dropUnsupportedGlassBlur()
        }
    }

    /** ColorOS below 17 ignores the key, so clear any state left behind by another device. */
    private fun dropUnsupportedGlassBlur() {
        if (uiState.ccGlassSupported) return
        if (!uiState.ccGlassBlur && !prefs.getBoolean(PREF_CC_GLASS, false)) return
        prefs.edit()
            .putBoolean(PREF_CC_GLASS, false)
            .remove(PREF_CC_BACKUP)
            .apply()
        pendingApplyProp = null
        uiState = uiState.copy(ccGlassBlur = false)
    }

    fun dismissNotice() {
        uiState = uiState.copy(notice = null)
    }

    private fun setNotice(text: String, isError: Boolean = false) {
        uiState = uiState.copy(notice = Notice(text, isError))
    }

    private fun setBusy(busy: Boolean, text: String = "") {
        uiState = uiState.copy(busy = busy, busyText = if (busy) text else "")
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(PREF_THEME_MODE, mode.name).apply()
        uiState = uiState.copy(themeMode = mode)
    }

    fun setMonetEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_MONET, enabled).apply()
        uiState = uiState.copy(monetEnabled = enabled)
    }

    fun setKeyColor(argb: Int) {
        prefs.edit().putInt(PREF_KEY_COLOR, argb).apply()
        uiState = uiState.copy(keyColor = argb)
    }

    fun setBlurEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_BLUR, enabled).apply()
        uiState = uiState.copy(blurEnabled = enabled)
    }

    fun setBlurIntensity(dp: Int) {
        val clamped = dp.coerceIn(MIN_BLUR_INTENSITY, MAX_BLUR_INTENSITY)
        prefs.edit().putInt(PREF_BLUR_INTENSITY, clamped).apply()
        uiState = uiState.copy(blurIntensity = clamped)
    }

    fun setPureBlack(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_PURE_BLACK, enabled).apply()
        uiState = uiState.copy(pureBlack = enabled)
    }

    fun setLiquidGlassEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_LIQUID_GLASS, enabled).apply()
        uiState = uiState.copy(liquidGlassEnabled = enabled)
    }

    fun setFloatingBottomBar(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_FLOATING_BOTTOM_BAR, enabled).apply()
        uiState = uiState.copy(floatingBottomBar = enabled)
    }

    fun setAutoRefreshOnOpen(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_AUTO_REFRESH, enabled).apply()
        uiState = uiState.copy(autoRefreshOnOpen = enabled)
    }

    fun setInstantAnimApply(enabled: Boolean) {
        prefs.edit().putBoolean(PREF_INSTANT_ANIM, enabled).apply()
        uiState = uiState.copy(instantAnimApply = enabled)
    }

    fun setAccessMode(mode: AccessMode) {
        prefs.edit().putString(PREF_ACCESS_MODE, mode.name).apply()
        uiState = uiState.copy(accessMode = mode)
    }

    fun setFullScreenAod(fullScreen: Boolean) {
        prefs.edit().putBoolean(PREF_FULL_SCREEN, fullScreen).apply()
        uiState = uiState.copy(fullScreenAod = fullScreen)
        // This switch owns Setting_AodState only; panoramic keys stay untouched.
        if (uiState.isOn) {
            writeAodSetting(AodSettings.MASTER_KEY, AodSettings.masterValue(fullScreen), keepPanoramic = true)
        }
    }

    private fun writeAodSetting(key: String, value: String, keepPanoramic: Boolean) {
        if (uiState.busy) return
        viewModelScope.launch { performWriteSetting(key, value, keepPanoramic) }
    }

    private suspend fun performWriteSetting(key: String, value: String, keepPanoramic: Boolean) =
        shellMutex.withLock {
            setBusy(true, "Updating AOD settings…")
            val access = resolveShellForAod(allowPrompt = true)
            if (access == null) {
                setBusy(false)
                updateShizukuStatus()
                setNotice(noAccessNotice(), isError = true)
                return@withLock
            }
            val panoramicBefore = if (keepPanoramic) readAodValues(access)[AodSettings.PANORAMIC_KEY] else null
            val res = access.execute("settings put secure $key $value")
            if (!res.isSuccess) {
                setBusy(false)
                setNotice("${access.label} command failed: ${res.output.take(120)}", isError = true)
                return@withLock
            }
            // ColorOS zeroes panoramic_aod_enable whenever the master switch moves.
            // Put the user's own value back so this toggle touches nothing but Setting_AodState.
            if (keepPanoramic && panoramicBefore == "1" &&
                readAodValues(access)[AodSettings.PANORAMIC_KEY] != "1"
            ) {
                access.execute("settings put secure ${AodSettings.PANORAMIC_KEY} 1")
            }
            val values = readAodValues(access)
            setBusy(false)
            if (values.isEmpty()) {
                setNotice("Key written, but reading back failed. Tap Refresh.", isError = true)
                return@withLock
            }
            MemoryStore.save(appContext, values)
            uiState = uiState.copy(
                aodValues = values,
                power = evaluatePower(values, uiState.fullScreenAod, uiState.allDayPanoramic),
            )
        }

    fun setAllDayPanoramic(allDay: Boolean) {
        prefs.edit().putBoolean(PREF_ALL_DAY, allDay).apply()
        uiState = uiState.copy(allDayPanoramic = allDay)
        // This switch owns the all-day key only.
        if (uiState.isOn) {
            writeAodSetting(AodSettings.ALL_DAY_KEY, if (allDay) "1" else "0", keepPanoramic = false)
        }
    }

    fun updateShizukuStatus() {
        val status = when {
            ShizukuBridge.isAuthorized() -> ShizukuStatus.AUTHORIZED
            ShizukuBridge.isRunning() -> ShizukuStatus.PERMISSION_REQUIRED
            ShizukuBridge.isInstalled(appContext) -> ShizukuStatus.NOT_RUNNING
            else -> ShizukuStatus.NOT_INSTALLED
        }
        uiState = uiState.copy(
            shizukuStatus = status,
            shizukuUid = ShizukuBridge.uidLabel(),
        )
    }

    fun requestShizukuPermission() {
        updateShizukuStatus()
        when (uiState.shizukuStatus) {
            ShizukuStatus.AUTHORIZED -> {
                setNotice("Shizuku is already authorized.")
                refreshAll()
            }
            ShizukuStatus.PERMISSION_REQUIRED -> {
                val ok = ShizukuBridge.requestPermission(SHIZUKU_REQUEST_CODE)
                setNotice(
                    if (ok) "Approve the Shizuku permission prompt to continue."
                    else "Could not open the Shizuku permission prompt.",
                    isError = !ok,
                )
            }
            ShizukuStatus.NOT_RUNNING -> {
                openShizukuManager()
                setNotice("Start Shizuku, then return and tap Shizuku again.")
            }
            ShizukuStatus.NOT_INSTALLED -> openShizukuDownload()
            ShizukuStatus.CHECKING -> setNotice("Checking Shizuku status…")
        }
    }

    private fun openShizukuManager() {
        val pkg = ShizukuBridge.managerPackage(appContext) ?: return
        val intent = appContext.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return
        runCatching { appContext.startActivity(intent) }
            .onFailure { setNotice("Could not open Shizuku.", isError = true) }
    }

    private fun openShizukuDownload() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { appContext.startActivity(intent) }
            .onFailure { setNotice("Install Shizuku from shizuku.rikka.app.", isError = true) }
    }

    // ---- Wireless ADB (built-in pairing, no Shizuku) ----

    /** Reconnects to the adbd port used last time, so a paired device needs no extra taps. */
    fun restoreAdbSession() {
        if (syncPairingResult()) return
        if (uiState.adbBusy) return
        restoreSavedAdbSession()
    }

    /**
     * The pairing helper runs outside this process, so its result is read back on resume even if
     * the watcher was frozen or the process was killed while Settings was in front.
     */
    private fun syncPairingResult(): Boolean {
        val status = PairAuto.status(appContext) ?: return false
        if (status != PairAuto.STATUS_CONNECTED) return false
        val port = prefs.getInt(PREF_ADB_PORT, 0)
        PairAuto.clearStatus(appContext)
        if (port > 0) verifiedAdbPort = port
        uiState = uiState.copy(
            adbBusy = false,
            adbConnected = true,
            adbConnectPort = port.takeIf { it > 0 },
            adbStatus = if (port > 0) "Connected on port $port." else "Wireless ADB connected.",
        )
        setNotice("Wireless ADB connected.")
        refreshAll()
        return true
    }

    private fun restoreSavedAdbSession() {
        val port = prefs.getInt(PREF_ADB_PORT, 0)
        if (port <= 0) return
        viewModelScope.launch {
            val host = prefs.getString(PREF_ADB_HOST, null)
            val connected = AdbBridge.connect(appContext, host, port)
            if (connected) verifiedAdbPort = port
            uiState = uiState.copy(adbConnected = connected, adbConnectPort = if (connected) port else null)
            if (connected && uiState.autoRefreshOnOpen) refreshAll()
        }
    }

    /** Follows mDNS for the pairing and connect endpoints of Wireless debugging. */
    /** Opens the pairing sheet from anywhere; discovery runs only while it is visible. */
    fun openAdbDialog() {
        uiState = uiState.copy(adbDialogOpen = true)
        startAdbDiscovery()
    }

    fun closeAdbDialog() {
        uiState = uiState.copy(adbDialogOpen = false)
        stopAdbDiscovery()
    }

    /** Home and Tweaks grant buttons: Root first, then Shizuku if running, then Wireless ADB. */
    fun requestAccess() {
        if (uiState.busy) return
        when (uiState.accessMode) {
            AccessMode.SHIZUKU, AccessMode.ROOT -> grantAccess()
            AccessMode.ADB -> openAdbDialog()
            AccessMode.AUTO -> requestAutoAccess()
        }
    }

    private fun requestAutoAccess() {
        viewModelScope.launch {
            val rootOk = uiState.rootStatus == RootStatus.GRANTED || run {
                val probed = RootBridge.probe()
                uiState = uiState.copy(rootStatus = probed)
                probed == RootStatus.GRANTED
            }
            if (rootOk) {
                runPendingActions("Root access granted.")
                return@launch
            }
            updateShizukuStatus()
            when (uiState.shizukuStatus) {
                ShizukuStatus.AUTHORIZED -> runPendingActions("Shizuku access granted.")
                ShizukuStatus.PERMISSION_REQUIRED -> requestShizukuPermission()
                ShizukuStatus.NOT_RUNNING,
                ShizukuStatus.NOT_INSTALLED,
                ShizukuStatus.CHECKING,
                -> {
                    if (prefs.getInt(PREF_ADB_PORT, 0) > 0) {
                        connectAdbForPending()
                    } else {
                        openAdbDialog()
                    }
                }
            }
        }
    }

    fun startAdbDiscovery() {
        if (adbDiscovery == null) adbDiscovery = AdbDiscovery(appContext)
        adbDiscoveryJob?.cancel()
        adbDiscoveryJob = viewModelScope.launch {
            val discovery = adbDiscovery ?: return@launch
            discovery.start()
            discovery.state.collect { snapshot ->
                val pairing = snapshot.pairDevices.firstOrNull()
                val connect = snapshot.connectDevices.lastOrNull()
                uiState = uiState.copy(
                    adbPairingHost = pairing?.host ?: uiState.adbPairingHost,
                    adbPairingPort = pairing?.port ?: uiState.adbPairingPort,
                    adbConnectPort = verifiedAdbPort ?: connect?.port ?: uiState.adbConnectPort,
                )
            }
        }
    }

    fun stopAdbDiscovery() {
        adbDiscoveryJob?.cancel()
        adbDiscoveryJob = null
        runCatching { adbDiscovery?.stop() }
    }

    /**
     * Manual pairing that survives the system dialog. The code field lives in a notification
     * because the "Pair device with pairing code" dialog cancels as soon as TrueColorOS comes
     * forward, while the notification shade can be opened without leaving the dialog.
     */
    fun startPairingWithNotification(portOverride: Int? = null) {
        if (uiState.adbBusy) return
        pendingPairPort = portOverride
        if (needsNotificationPermission()) {
            uiState = uiState.copy(adbStatus = "Allow notifications so the code field can open.")
            requestNotifications?.invoke()
            return
        }
        launchPairingService()
    }

    fun onNotificationPermissionResult(granted: Boolean) {
        if (granted) {
            launchPairingService()
        } else {
            pendingPairPort = null
            uiState = uiState.copy(
                adbStatus = "Notifications are off. Allow them for TrueColorOS, then tap Pair manually via notification.",
            )
        }
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED

    private fun launchPairingService() {
        val port = pendingPairPort ?: uiState.adbConnectPort
        pendingPairPort = null
        val intent = Intent(appContext, AdbPairingService::class.java)
            .setAction(AdbPairingService.ACTION_START)
            .putExtra(AdbPairingService.EXTRA_CONNECT_PORT, port ?: 0)
        val started = runCatching { ContextCompat.startForegroundService(appContext, intent) }.isSuccess
        if (!started) {
            uiState = uiState.copy(adbStatus = "Could not start the pairing helper.")
            setNotice("Could not start the pairing helper.", isError = true)
            return
        }
        // Do not wait for the app to come back: discovery runs inside the service.
        stopAdbDiscovery()
        uiState = uiState.copy(adbBusy = true, adbStatus = "Opening Wireless debugging…")
        runCatching {
            appContext.startActivity(
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        watchNotificationPairing()
    }

    /** Polls the helper's progress, since pairing itself runs outside the app process. */
    private fun watchNotificationPairing() {
        autoPairJob?.cancel()
        autoPairJob = viewModelScope.launch {
            val deadline = System.currentTimeMillis() + 200_000
            while (System.currentTimeMillis() < deadline) {
                delay(600)
                val status = PairAuto.status(appContext) ?: continue
                if (status == PairAuto.STATUS_CONNECTED) {
                    val port = prefs.getInt(PREF_ADB_PORT, 0)
                    PairAuto.clearStatus(appContext)
                    if (port > 0) verifiedAdbPort = port
                    uiState = uiState.copy(
                        adbBusy = false,
                        adbConnected = true,
                        adbConnectPort = port.takeIf { it > 0 },
                        adbStatus = if (port > 0) "Connected on port $port." else "Wireless ADB connected.",
                    )
                    setNotice("Wireless ADB connected.")
                    refreshAll()
                    return@launch
                }
                uiState = uiState.copy(adbStatus = status)
                if (status.startsWith("Pairing failed") ||
                    status.startsWith("Pairing timed out") ||
                    status.startsWith("Pairing cancelled")
                ) {
                    PairAuto.clearStatus(appContext)
                    uiState = uiState.copy(adbBusy = false)
                    return@launch
                }
            }
            uiState = uiState.copy(adbBusy = false)
        }
    }


    /**
     * One-tap pairing. The system dialog closes (and cancels pairing) the moment another app comes
     * forward, so the code is read straight from the dialog by the accessibility service, which
     * also opens Wireless debugging and the pairing dialog by itself.
     */
    fun startAutoPair() {
        if (uiState.adbBusy) return
        if (!PairAuto.isEnabled(appContext)) {
            uiState = uiState.copy(
                adbStatus = "1. In Accessibility, open Downloaded apps → TrueColorOS and turn it on.\n" +
                    "2. Come back and tap Pair automatically.",
            )
            runCatching {
                appContext.startActivity(
                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }.onFailure { setNotice("Open Settings → Accessibility and enable TrueColorOS.", isError = true) }
            return
        }
        PairAuto.arm(appContext)
        uiState = uiState.copy(
            adbBusy = true,
            adbStatus = "Opening Wireless debugging. Nothing to type: the code is read from the dialog.",
        )
        runCatching {
            appContext.startActivity(
                Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure {
            uiState = uiState.copy(
                adbBusy = false,
                adbStatus = "Open Developer options → Wireless debugging, then tap Pair automatically.",
            )
        }
        watchAutoPair()
    }

    /** The accessibility service does the pairing, so its result is polled instead of returned. */
    private fun watchAutoPair() {
        autoPairJob?.cancel()
        autoPairJob = viewModelScope.launch {
            val deadline = System.currentTimeMillis() + 160_000
            while (System.currentTimeMillis() < deadline) {
                delay(600)
                val status = PairAuto.status(appContext) ?: continue
                if (status == PairAuto.STATUS_CONNECTED) {
                    val port = prefs.getInt(PREF_ADB_PORT, 0)
                    PairAuto.clearStatus(appContext)
                    if (port > 0) verifiedAdbPort = port
                    uiState = uiState.copy(
                        adbBusy = false,
                        adbConnected = true,
                        adbConnectPort = port.takeIf { it > 0 },
                        adbStatus = "Connected on port " + port + ".",
                    )
                    setNotice("Wireless ADB connected.")
                    refreshAll()
                    return@launch
                }
                uiState = uiState.copy(adbStatus = status)
                if (!status.startsWith("Paired") && !status.startsWith("Pairing")) {
                    uiState = uiState.copy(adbBusy = false)
                    break
                }
            }
            uiState = uiState.copy(adbBusy = false)
        }
    }

    fun connectAdb(portOverride: Int? = null) {
        if (uiState.adbBusy) return
        val port = portOverride ?: uiState.adbConnectPort ?: uiState.adbPairingPort
        if (port == null) {
            setNotice("No ADB port found. Enter the port shown under Wireless debugging.", isError = true)
            return
        }
        viewModelScope.launch {
            uiState = uiState.copy(adbBusy = true)
            val host = uiState.adbPairingHost ?: prefs.getString(PREF_ADB_HOST, null)
            val connected = AdbBridge.connect(appContext, host, port)
            uiState = uiState.copy(
                adbBusy = false,
                adbConnected = connected,
                adbConnectPort = if (connected) port else null,
            )
            if (connected) {
                verifiedAdbPort = port
                prefs.edit()
                    .putInt(PREF_ADB_PORT, port)
                    .putString(PREF_ADB_HOST, host)
                    .apply()
                setNotice("Wireless ADB connected.")
                refreshAll()
            } else {
                setNotice("Could not connect on port $port. Keep Wireless debugging on and try again.", isError = true)
            }
        }
    }

    fun disconnectAdb() {
        AdbBridge.disconnect()
        verifiedAdbPort = null
        prefs.edit().remove(PREF_ADB_PORT).remove(PREF_ADB_HOST).apply()
        adbDiscovery?.stop()
        uiState = uiState.copy(adbConnected = false, adbConnectPort = null)
        setNotice("Wireless ADB disconnected.")
    }

    // ---- App updates -----------------------------------------------------

    /** Called from the activity on every resume: pairing and updater both settle here. */
    fun onAppResume() {
        restoreAdbSession()
        continuePendingInstall()
        checkForUpdatesOnLaunch()
    }

    fun checkForUpdatesOnLaunch() {
        val lastCheck = prefs.getLong(PREF_UPDATE_CHECKED_AT, 0L)
        if (System.currentTimeMillis() - lastCheck < UPDATE_CHECK_INTERVAL_MS) return
        checkForUpdates(manual = false)
    }

    fun checkForUpdates(manual: Boolean = true) {
        if (uiState.update.checking) {
            if (manual) setNotice("Already checking for updates…")
            return
        }
        if (uiState.update.downloading) {
            uiState = uiState.copy(update = uiState.update.copy(dialogOpen = true))
            return
        }

        updateCheckJob?.cancel()
        uiState = uiState.copy(update = uiState.update.copy(checking = true, error = null))
        updateCheckJob = viewModelScope.launch {
            val result = UpdateChecker.fetchLatest()
            prefs.edit().putLong(PREF_UPDATE_CHECKED_AT, System.currentTimeMillis()).apply()
            result.fold(
                onSuccess = { release ->
                    if (release != null && UpdateChecker.isNewer(
                            release,
                            BuildConfig.VERSION_NAME,
                            BuildConfig.VERSION_CODE,
                        )
                    ) {
                        val dismissed = prefs.getString(PREF_DISMISSED_UPDATE, null)
                        val open = manual || release.versionName != dismissed
                        uiState = uiState.copy(
                            update = UpdateState(
                                dialogOpen = open,
                                release = release,
                            ),
                        )
                        if (manual) setNotice("TrueColorOS ${release.versionName} is available.")
                    } else {
                        uiState = uiState.copy(update = UpdateState())
                        if (manual) {
                            setNotice("You're on the latest version (${BuildConfig.VERSION_NAME}).")
                        }
                    }
                },
                onFailure = { error ->
                    val message = error.message ?: "Could not reach GitHub."
                    uiState = uiState.copy(update = UpdateState(error = message))
                    if (manual) setNotice("Update check failed: $message", isError = true)
                },
            )
        }
    }

    fun openUpdateDialog() {
        val release = uiState.update.release
        if (release != null &&
            UpdateChecker.isNewer(release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        ) {
            uiState = uiState.copy(update = uiState.update.copy(dialogOpen = true, error = null))
        } else {
            checkForUpdates(manual = true)
        }
    }

    /** Notification tapped: show the cached release immediately, otherwise refresh first. */
    fun openUpdateFromNotification() {
        val release = uiState.update.release
        if (release != null && UpdateChecker.isNewer(release, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)) {
            uiState = uiState.copy(update = uiState.update.copy(dialogOpen = true, error = null))
        } else {
            checkForUpdates(manual = true)
        }
    }

    fun dismissUpdateDialog() {
        uiState.update.release?.let { release ->
            prefs.edit().putString(PREF_DISMISSED_UPDATE, release.versionName).apply()
        }
        uiState = uiState.copy(update = uiState.update.copy(dialogOpen = false))
    }

    fun startUpdateDownload() {
        val release = uiState.update.release ?: return
        if (uiState.update.downloading) return
        updateDownloadJob?.cancel()
        downloadedUpdate = null
        UpdateNotifier.cancel(appContext)
        uiState = uiState.copy(
            update = uiState.update.copy(
                downloading = true,
                progress = 0f,
                downloaded = false,
                error = null,
                dialogOpen = true,
            ),
        )
        updateDownloadJob = viewModelScope.launch {
            try {
                val apk = UpdateInstaller.download(appContext, release) { progress ->
                    // The downloader reports from an IO thread; keep Compose state on main.
                    viewModelScope.launch {
                        uiState = uiState.copy(update = uiState.update.copy(progress = progress))
                    }
                }
                downloadedUpdate = apk
                uiState = uiState.copy(
                    update = uiState.update.copy(downloading = false, progress = 1f, downloaded = true),
                )
                installDownloadedUpdate()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                uiState = uiState.copy(
                    update = uiState.update.copy(
                        downloading = false,
                        progress = null,
                        error = error.message ?: "Download failed.",
                    ),
                )
            }
        }
    }

    fun cancelUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        uiState = uiState.copy(update = uiState.update.copy(downloading = false, progress = null))
    }

    fun installDownloadedUpdate() {
        val apk = downloadedUpdate ?: return
        if (!apk.exists()) {
            downloadedUpdate = null
            uiState = uiState.copy(update = uiState.update.copy(downloaded = false, error = "The update file is gone. Download it again."))
            return
        }
        when (val result = UpdateInstaller.install(appContext, apk)) {
            UpdateInstaller.InstallResult.Started -> {
                awaitingInstallPermission = false
                uiState = uiState.copy(update = uiState.update.copy(downloaded = true, error = null))
            }
            UpdateInstaller.InstallResult.NeedsPermission -> {
                awaitingInstallPermission = true
                setNotice("Allow TrueColorOS to install unknown apps, then come back — the install continues.")
            }
            is UpdateInstaller.InstallResult.Failed -> {
                awaitingInstallPermission = false
                uiState = uiState.copy(update = uiState.update.copy(error = result.reason))
                setNotice(result.reason, isError = true)
            }
        }
    }

    /** After the user grants "install unknown apps", finish the pending install on return. */
    private fun continuePendingInstall() {
        if (!awaitingInstallPermission) return
        awaitingInstallPermission = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !appContext.packageManager.canRequestPackageInstalls()
        ) {
            return
        }
        installDownloadedUpdate()
    }

    /**
     * Home button while no access is granted: ask Shizuku first, fall back to root.
     * Never redirects to a download page, and the queued toggle applies on success.
     */
    fun grantAccess() {
        if (uiState.busy) return
        updateShizukuStatus()
        when {
            uiState.accessMode == AccessMode.ADB -> connectAdbForPending()
            uiState.accessMode == AccessMode.ROOT ->
                grantRoot("No su found. Root this device, then tap again.")
            uiState.shizukuStatus == ShizukuStatus.AUTHORIZED -> {
                pendingApplyAod = null
                refreshAll()
            }
            uiState.shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED -> {
                if (pendingApplyAod == null) pendingApplyAod = !uiState.isOn
                requestShizukuPermission()
            }
            uiState.shizukuStatus == ShizukuStatus.NOT_RUNNING -> {
                if (pendingApplyAod == null) pendingApplyAod = !uiState.isOn
                openShizukuManager()
                setNotice("Start Shizuku, then tap again.")
            }
            prefs.getInt(PREF_ADB_PORT, 0) > 0 -> connectAdbForPending()
            uiState.accessMode == AccessMode.SHIZUKU ->
                setNotice("Shizuku is not installed. Install and start it, then tap again.")
            else -> grantRoot("No shell access yet. Pair Wireless ADB in Settings, install Shizuku, or root this device.")
        }
    }

    /** Home button with ADB selected: reconnect silently, otherwise explain the pairing screen. */
    private fun connectAdbForPending() {
        val port = prefs.getInt(PREF_ADB_PORT, 0).takeIf { it > 0 } ?: uiState.adbConnectPort
        if (port == null) {
            setNotice("Open Settings → Wireless ADB to pair this device with Wireless debugging.")
            return
        }
        if (pendingApplyAod == null) pendingApplyAod = !uiState.isOn
        viewModelScope.launch {
            val connected = AdbBridge.connect(appContext, prefs.getString(PREF_ADB_HOST, null), port)
            if (connected) verifiedAdbPort = port
            uiState = uiState.copy(adbConnected = connected, adbConnectPort = if (connected) port else null)
            if (connected) {
                runPendingActions("Wireless ADB connected.")
            } else {
                pendingApplyAod = null
                setNotice("Could not reconnect Wireless ADB. Re-pair in Settings.", isError = true)
            }
        }
    }

    /** After access arrives, replay whatever the user asked for while it was missing. */
    private suspend fun runPendingActions(grantedMessage: String) {
        val aodPending = pendingApplyAod
        val propPending = pendingApplyProp
        val liveCcPending = pendingApplyLiveCc
        val contourPending = pendingApplyContourGlow
        val wallpaperPending = pendingApplyWallpaperBlur
        val swPending = pendingApplySmallestWidthDp
        val restartQueued = pendingRestartSystemUi
        pendingApplyAod = null
        pendingApplyProp = null
        pendingApplyLiveCc = null
        pendingApplyContourGlow = null
        pendingApplyWallpaperBlur = null
        pendingApplySmallestWidthDp = null
        pendingRestartSystemUi = false
        uiState = uiState.copy(restartNeedsAccess = false)

        if (aodPending != null) {
            setNotice("$grantedMessage Applying AOD settings.")
            performApplyAod(aodPending)
            return
        }
        if (propPending != null) {
            setNotice("$grantedMessage Applying ${propPending.label}.")
            performDebugPropToggle(
                enabled = propPending.enabled,
                prop = propPending.prop,
                enabledKey = propPending.enabledKey,
                backupKey = propPending.backupKey,
                label = propPending.label,
            ) { state, _ -> applyPropState(propPending.prop, state) }
            return
        }
        if (liveCcPending != null) {
            setNotice("$grantedMessage Applying Live blur in the control center.")
            performLiveCcBlurToggle(liveCcPending)
            return
        }
        if (contourPending != null) {
            setNotice("$grantedMessage Applying Contour glow.")
            performContourGlowToggle(contourPending)
            return
        }
        if (wallpaperPending != null) {
            setNotice("$grantedMessage Applying Wallpaper blur.")
            performWallpaperBlurToggle(wallpaperPending)
            return
        }
        if (swPending != null) {
            setNotice("$grantedMessage Applying smallest width ${swPending}dp.")
            performSetSmallestWidth(swPending)
            return
        }
        if (restartQueued) {
            setNotice("$grantedMessage Restarting SystemUI.")
            restartSystemUi()
            return
        }
        setNotice(grantedMessage)
        refreshAll()
    }

    private fun applyPropState(prop: String, enabled: Boolean) {
        uiState = when (prop) {
            CC_BLUR_PROP -> uiState.copy(ccGlassBlur = enabled)
            LIVE_ALERT_PROP -> uiState.copy(liveAlertBlur = enabled)
            else -> uiState
        }
    }

    fun grantRoot(noSuMessage: String = "su was not found on this device.") {
        if (uiState.busy) return
        viewModelScope.launch {
            setBusy(true, "Requesting root…")
            val status = RootBridge.probe()
            uiState = uiState.copy(rootStatus = status)
            setBusy(false)
            when (status) {
                RootStatus.GRANTED -> runPendingActions("Root access granted.")

                RootStatus.DENIED -> setNotice("Root access was denied.", isError = true)
                RootStatus.NOT_AVAILABLE -> setNotice(noSuMessage, isError = true)
                RootStatus.UNKNOWN -> Unit
            }
        }
    }

    fun refreshAll() {
        updateShizukuStatus()
        readAnimLevel()
        refreshAodSettings()
    }

    private suspend fun resolveShellForAod(allowPrompt: Boolean): ShellAccess? {
        updateShizukuStatus()
        return when (uiState.accessMode) {
            AccessMode.SHIZUKU -> {
                if (uiState.shizukuStatus == ShizukuStatus.AUTHORIZED) shizukuAccess
                else {
                    if (allowPrompt) requestShizukuPermission()
                    null
                }
            }
            AccessMode.ADB -> {
                if (adbAccessAvailable()) adbAccess else null
            }
            AccessMode.ROOT -> {
                if (uiState.rootStatus == RootStatus.GRANTED) rootAccess
                else {
                    val status = RootBridge.probe()
                    uiState = uiState.copy(rootStatus = status)
                    if (status == RootStatus.GRANTED) rootAccess else null
                }
            }
            AccessMode.AUTO -> {
                val rootOk = uiState.rootStatus == RootStatus.GRANTED || (
                    uiState.rootStatus == RootStatus.UNKNOWN && run {
                        val probed = RootBridge.probe()
                        uiState = uiState.copy(rootStatus = probed)
                        probed == RootStatus.GRANTED
                    }
                )
                when {
                    rootOk -> rootAccess
                    uiState.shizukuStatus == ShizukuStatus.AUTHORIZED -> shizukuAccess
                    adbAccessAvailable() -> adbAccess
                    else -> {
                        if (allowPrompt && uiState.shizukuStatus == ShizukuStatus.PERMISSION_REQUIRED) {
                            ShizukuBridge.requestPermission(SHIZUKU_REQUEST_CODE)
                        }
                        null
                    }
                }
            }
        }
    }

    /** True when the built-in ADB client can run commands right now. */
    private suspend fun adbAccessAvailable(): Boolean {
        if (AdbBridge.isConnected) {
            if (!uiState.adbConnected) uiState = uiState.copy(adbConnected = true)
            return true
        }
        val port = prefs.getInt(PREF_ADB_PORT, 0)
        if (port <= 0) {
            if (uiState.adbConnected) uiState = uiState.copy(adbConnected = false)
            return false
        }
        val connected = AdbBridge.connect(appContext, prefs.getString(PREF_ADB_HOST, null), port)
        if (connected) verifiedAdbPort = port
        uiState = uiState.copy(
            adbConnected = connected,
            adbConnectPort = if (connected) port else uiState.adbConnectPort,
        )
        return connected
    }

    fun refreshAodSettings() {
        viewModelScope.launch {
            shellMutex.withLock {
                val access = resolveShellForAod(allowPrompt = false) ?: return@withLock
                val values = readAodValues(access)
                if (values.isNotEmpty()) {
                    MemoryStore.save(appContext, values)
                    val power = evaluatePower(values, uiState.fullScreenAod, uiState.allDayPanoramic)
                    uiState = uiState.copy(aodValues = values, power = power)
                }
            }
        }
    }

    /** Explains the missing access instead of a dead-end error. */
    private fun noAccessNotice(): String =
        if (uiState.needsAccess) "${uiState.grantLabel} to change AOD settings."
        else "Shell access dropped. Reconnect Shizuku, Wireless ADB, or root, then try again."

    fun toggleAod() {
        if (uiState.busy) return
        applyAod(!uiState.isOn)
    }

    private fun applyAod(enabled: Boolean) {
        if (uiState.busy) return
        viewModelScope.launch { performApplyAod(enabled) }
    }

    private suspend fun performApplyAod(enabled: Boolean) = shellMutex.withLock {
        setBusy(true, if (enabled) "Enabling Always on Display…" else "Disabling Always on Display…")
        val access = resolveShellForAod(allowPrompt = true)
        if (access == null) {
            pendingApplyAod = enabled
            setBusy(false)
            updateShizukuStatus()
            setNotice(noAccessNotice(), isError = true)
            return@withLock
        }

        val pairs = if (enabled) {
            AodSettings.enablePairs(uiState.fullScreenAod, uiState.allDayPanoramic)
        } else {
            AodSettings.disablePairs
        }

        val cmd = pairs.joinToString("; ") { (k, v) -> "settings put secure $k $v" }
        val writeRes = access.execute(cmd)
        if (!writeRes.isSuccess) {
            setBusy(false)
            setNotice("${access.label} command failed: ${writeRes.output.take(120)}", isError = true)
            return@withLock
        }

        val readBack = readAodValues(access)
        if (readBack.isEmpty()) {
            setBusy(false)
            setNotice("Settings written, but reading back failed. Tap Refresh.", isError = true)
            return@withLock
        }

        MemoryStore.save(appContext, readBack)
        val power = evaluatePower(readBack, uiState.fullScreenAod, uiState.allDayPanoramic)
        uiState = uiState.copy(aodValues = readBack, power = power)
        setBusy(false)

        val mismatch = pairs.count { (k, expected) -> readBack[k] != expected }
        if (enabled) {
            if (mismatch == 0) {
                val modeTxt = if (uiState.fullScreenAod) "full screen" else "partial screen"
                setNotice("Always on Display enabled ($modeTxt). All ${pairs.size} secure keys verified.")
            } else {
                setNotice("$mismatch key(s) kept an unexpected value. Tap Refresh to verify.", isError = true)
            }
        } else {
            if (mismatch == 0) {
                setNotice("Always on Display disabled. All ${pairs.size} AOD keys reset to 0.")
            } else {
                setNotice("AOD disabled, but $mismatch key(s) did not reset.", isError = true)
            }
        }
    }

    private suspend fun readAodValues(access: ShellAccess): Map<String, String?> {
        val cmd = AodSettings.entries.joinToString("; ") { entry ->
            "printf '${entry.key}='; settings get secure ${entry.key}"
        }
        val res = access.execute(cmd)
        if (!res.isSuccess) return emptyMap()
        val map = linkedMapOf<String, String?>()
        res.output.lines().forEach { line ->
            val idx = line.indexOf('=')
            if (idx > 0) {
                val key = line.substring(0, idx).trim()
                val rawVal = line.substring(idx + 1).trim()
                map[key] = if (rawVal.isEmpty() || rawVal == "null") null else rawVal
            }
        }
        return map
    }

    private fun evaluatePower(
        values: Map<String, String?>,
        fullScreen: Boolean,
        allDay: Boolean,
    ): AodPower {
        if (values.isEmpty()) return AodPower.UNKNOWN
        val expectedOn = AodSettings.enablePairs(fullScreen, allDay)
        val onMatches = expectedOn.count { (k, v) -> values[k] == v }
        if (onMatches == expectedOn.size) return AodPower.ON
        val master = values[AodSettings.MASTER_KEY]
        if (master == "1" || master == "2") {
            return if (values[AodSettings.LOCAL_KEY] == "1") AodPower.ON else AodPower.PARTIAL
        }
        val anyNonZero = AodSettings.entries.any { entry ->
            val v = values[entry.key]
            v != null && v != "0"
        }
        return if (anyNonZero) AodPower.PARTIAL else AodPower.OFF
    }

    fun readAnimLevel() {
        viewModelScope.launch {
            val raw = PropReader.getprop(AnimSettings.PROP_KEY)
            val parsed = AnimSettings.Level.fromValue(raw)
            val ccRaw = PropReader.getprop(CC_BLUR_PROP)
            val liveRaw = PropReader.getprop(LIVE_ALERT_PROP)
            val currentSw = appContext.resources.configuration.smallestScreenWidthDp
                .takeIf { it > 0 } ?: uiState.smallestWidthDp
            uiState = uiState.copy(
                animLevelRaw = raw,
                animLevelApplied = parsed,
                animLevelSelected = parsed ?: uiState.animLevelSelected,
                ccGlassBlur = ccRaw == "1" && uiState.ccGlassSupported,
                liveAlertBlur = liveRaw == "1",
                smallestWidthDp = currentSw,
            )
        }
    }

    fun selectAnimLevel(level: AnimSettings.Level) {
        uiState = uiState.copy(animLevelSelected = level)
        if (uiState.instantAnimApply) applyAnimLevel(level)
    }

    fun applySelectedAnimLevel() {
        applyAnimLevel(uiState.animLevelSelected)
    }

    private fun applyAnimLevel(level: AnimSettings.Level) {
        if (uiState.busy) return
        viewModelScope.launch {
            shellMutex.withLock {
                setBusy(true, "Applying ${AnimSettings.PROP_KEY} = ${level.value}…")
                // A persist.sys property can only be written by su; Shizuku's shell uid is refused.
                val rootOk = when {
                    uiState.accessMode == AccessMode.SHIZUKU -> false
                    uiState.rootStatus == RootStatus.GRANTED -> true
                    else -> {
                        val probed = RootBridge.probe()
                        uiState = uiState.copy(rootStatus = probed)
                        probed == RootStatus.GRANTED
                    }
                }

                if (!rootOk) {
                    setBusy(false)
                    val shizukuTried = uiState.accessMode == AccessMode.SHIZUKU || ShizukuBridge.isAuthorized()
                    setNotice(
                        if (shizukuTried) {
                            "Failed to change the animation level with Shizuku. Root access is required."
                        } else {
                            "Root access is required to change the animation level."
                        },
                        isError = true,
                    )
                    return@withLock
                }

                val access: ShellAccess = rootAccess

                val cmd = "setprop ${AnimSettings.PROP_KEY} ${level.value}"
                val result = access.execute(cmd)
                val verify = PropReader.getprop(AnimSettings.PROP_KEY)
                val parsed = AnimSettings.Level.fromValue(verify)
                uiState = uiState.copy(
                    animLevelRaw = verify,
                    animLevelApplied = parsed,
                    animLevelSelected = parsed ?: level,
                )
                setBusy(false)

                if (result.isSuccess && verify == level.value) {
                    setNotice("Applied ${AnimSettings.PROP_KEY} = ${level.value} (${level.shortName}).")
                } else if (!result.isSuccess) {
                    setNotice("Root could not change the animation level: ${result.output.take(120)}", isError = true)
                } else {
                    setNotice(
                        "Property readback was '${verify.ifBlank { "empty" }}'. Root (su) may be required.",
                        isError = true,
                    )
                }
            }
        }
    }

    // ---- Debug property toggles (glass blur + live alert blur) ----

    fun setControlCenterGlassBlur(enabled: Boolean) {
        if (enabled && !uiState.ccGlassSupported) {
            val version = uiState.device.osLine
            setNotice("Control center glass blur needs ColorOS 17 or newer. This device reports $version.", isError = true)
            return
        }
        setDebugPropToggle(
            enabled = enabled,
            prop = CC_BLUR_PROP,
            enabledKey = PREF_CC_GLASS,
            backupKey = PREF_CC_BACKUP,
            label = "Glass blur",
        ) { state, pending ->
            uiState = uiState.copy(ccGlassBlur = state)
            // Queue the write so granting access finishes what the user asked for.
            pendingApplyProp = if (pending) PendingPropAction(enabled, CC_BLUR_PROP, PREF_CC_GLASS, PREF_CC_BACKUP, "Glass blur") else null
        }
    }

    /**
     * The control center reads two System settings plus one prop, so this toggle writes all three
     * and keeps a snapshot of each value so turning it off restores exactly what was there.
     */
    fun setLiveCcBlur(enabled: Boolean) {
        if (uiState.busy) return
        viewModelScope.launch { performLiveCcBlurToggle(enabled) }
    }

    private suspend fun performLiveCcBlurToggle(enabled: Boolean) = shellMutex.withLock {
        setBusy(true, if (enabled) "Enabling Live blur in the control center…" else "Restoring Live blur in the control center…")
        val access = resolveShellForAod(allowPrompt = true)
        if (access == null) {
            setBusy(false)
            updateShizukuStatus()
            uiState = uiState.copy(liveCcBlur = false)
            pendingApplyLiveCc = true
            return@withLock
        }
        if (uiState.restartNeedsAccess) uiState = uiState.copy(restartNeedsAccess = false)

        val backups = LIVE_CC_SETTINGS.associateWith { key -> LIVE_CC_BACKUP_PREFIX + key }
        var failed: String? = null

        for ((key, backupKey) in backups) {
            if (enabled) {
                if (!prefs.contains(backupKey)) {
                    val current = runCatching { access.execute("settings get system $key") }
                        .getOrNull()?.takeIf { it.isSuccess }?.output?.trim().orEmpty()
                    prefs.edit().putString(backupKey, current.ifBlank { "null" }).apply()
                }
                val result = access.execute("settings put system $key 1")
                if (!result.isSuccess) failed = failed ?: result.output.take(120)
            } else {
                val backup = prefs.getString(backupKey, null)
                val cmd = when {
                    backup == null || backup == "null" -> "settings delete system $key"
                    backup.isEmpty() -> "settings put system $key ''"
                    else -> "settings put system $key $backup"
                }
                val result = access.execute(cmd)
                if (!result.isSuccess) failed = failed ?: result.output.take(120)
                if (backup != null) prefs.edit().remove(backupKey).apply()
            }
        }

        // gaussblur_level is shared with the glass toggle: only touch it when that one is off.
        if (!uiState.ccGlassBlur) {
            if (enabled) {
                if (!prefs.contains(PREF_LIVE_CC_BACKUP_GAUSS)) {
                    val current = access.execute("getprop $CC_BLUR_PROP")
                    val value = if (current.isSuccess) current.output.trim() else ""
                    prefs.edit().putString(PREF_LIVE_CC_BACKUP_GAUSS, value).apply()
                }
                val result = access.execute("setprop $CC_BLUR_PROP 1")
                if (!result.isSuccess) failed = failed ?: result.output.take(120)
            } else {
                val backup = prefs.getString(PREF_LIVE_CC_BACKUP_GAUSS, null)
                val cmd = if (backup.isNullOrEmpty()) "setprop $CC_BLUR_PROP ''" else "setprop $CC_BLUR_PROP $backup"
                access.execute(cmd)
                prefs.edit().remove(PREF_LIVE_CC_BACKUP_GAUSS).apply()
            }
        }

        if (enabled && failed == null) {
            val ok = LIVE_CC_SETTINGS.all { key ->
                access.execute("settings get system $key").let { it.isSuccess && it.output.trim() == "1" }
            }
            if (!ok) failed = "the settings did not change"
        }

        prefs.edit()
            .putBoolean(PREF_LIVE_CC_BLUR, enabled && failed == null)
            .putBoolean(PREF_RESTART_PENDING, true)
            .apply()
        uiState = uiState.copy(liveCcBlur = enabled && failed == null, restartPending = true)
        setBusy(false)
        when {
            failed != null -> setNotice("Live blur failed: $failed", isError = true)
            enabled -> setNotice("Live blur on: the three keys are set to 1. Restart SystemUI to apply it.")
            else -> setNotice("Live blur off: the three keys are back to their original values. Restart SystemUI to apply it.")
        }
    }

    /** Contour glow is a single System setting: 1 on, and the previous value back when off. */
    fun setContourGlow(enabled: Boolean) {
        if (uiState.busy) return
        viewModelScope.launch { performContourGlowToggle(enabled) }
    }

    private suspend fun performContourGlowToggle(enabled: Boolean) = shellMutex.withLock {
        setBusy(true, if (enabled) "Enabling Contour glow…" else "Restoring Contour glow…")
        val access = resolveShellForAod(allowPrompt = true)
        if (access == null) {
            setBusy(false)
            updateShizukuStatus()
            uiState = uiState.copy(contourGlow = false)
            pendingApplyContourGlow = true
            return@withLock
        }
        if (uiState.restartNeedsAccess) uiState = uiState.copy(restartNeedsAccess = false)

        val previous = prefs.getString(PREF_CONTOUR_GLOW_BACKUP, null)
        var failure: String? = null

        if (enabled) {
            if (previous == null) {
                val current = access.execute("settings get system $SETTING_CONTOUR_GLOW")
                val value = if (current.isSuccess) current.output.trim() else ""
                prefs.edit().putString(PREF_CONTOUR_GLOW_BACKUP, value.ifBlank { "null" }).apply()
            }
            val result = access.execute("settings put system $SETTING_CONTOUR_GLOW 1")
            if (!result.isSuccess) {
                failure = result.output.take(120)
            } else {
                val applied = access.execute("settings get system $SETTING_CONTOUR_GLOW")
                if (!(applied.isSuccess && applied.output.trim() == "1")) failure = "the setting did not change"
            }
        } else {
            val cmd = when {
                previous == null || previous == "null" -> "settings delete system $SETTING_CONTOUR_GLOW"
                else -> "settings put system $SETTING_CONTOUR_GLOW $previous"
            }
            val result = access.execute(cmd)
            if (!result.isSuccess) failure = result.output.take(120)
            prefs.edit().remove(PREF_CONTOUR_GLOW_BACKUP).apply()
        }

        val on = enabled && failure == null
        prefs.edit()
            .putBoolean(PREF_CONTOUR_GLOW, on)
            .putBoolean(PREF_RESTART_PENDING, true)
            .apply()
        uiState = uiState.copy(contourGlow = on, restartPending = true)
        setBusy(false)
        when {
            failure != null -> setNotice("Contour glow failed: $failure", isError = true)
            enabled -> setNotice("Contour glow on (was ${if (previous.isNullOrEmpty() || previous == "null") "unset" else previous}). Restart SystemUI to apply it.")
            else -> setNotice("Contour glow off: system_material_stroke_enable restored. Restart SystemUI to apply it.")
        }
    }

    fun setLiveAlertBlur(enabled: Boolean) = setDebugPropToggle(
        enabled = enabled,
        prop = LIVE_ALERT_PROP,
        enabledKey = PREF_LIVE_ALERT,
        backupKey = PREF_LIVE_ALERT_BACKUP,
        label = "Live alert blur",
    ) { state, pending ->
        uiState = uiState.copy(liveAlertBlur = state)
        pendingApplyProp = if (pending) PendingPropAction(enabled, LIVE_ALERT_PROP, PREF_LIVE_ALERT, PREF_LIVE_ALERT_BACKUP, "Live alert blur") else null
    }

    /** Wallpaper blur sets animationBlurrySwitch to 1 when on and 0 when off. */
    fun setWallpaperBlur(enabled: Boolean) {
        if (uiState.busy) return
        viewModelScope.launch { performWallpaperBlurToggle(enabled) }
    }

    private suspend fun performWallpaperBlurToggle(enabled: Boolean) = shellMutex.withLock {
        setBusy(true, if (enabled) "Enabling Wallpaper blur…" else "Disabling Wallpaper blur…")
        val access = resolveShellForAod(allowPrompt = true)
        if (access == null) {
            setBusy(false)
            updateShizukuStatus()
            uiState = uiState.copy(wallpaperBlur = false)
            pendingApplyWallpaperBlur = enabled
            return@withLock
        }
        if (uiState.restartNeedsAccess) uiState = uiState.copy(restartNeedsAccess = false)

        val target = if (enabled) "1" else "0"
        var failure: String? = null
        val result = access.execute("settings put system $SETTING_WALLPAPER_BLUR $target")
        if (!result.isSuccess) {
            failure = result.output.take(120)
        } else {
            val applied = access.execute("settings get system $SETTING_WALLPAPER_BLUR")
            if (!(applied.isSuccess && applied.output.trim() == target)) {
                failure = "the setting did not change"
            }
        }

        val on = enabled && failure == null
        prefs.edit()
            .putBoolean(PREF_WALLPAPER_BLUR, on)
            .putBoolean(PREF_RESTART_PENDING, true)
            .apply()
        uiState = uiState.copy(wallpaperBlur = on, restartPending = true)
        setBusy(false)
        when {
            failure != null -> setNotice("Wallpaper blur failed: $failure", isError = true)
            enabled -> setNotice("Wallpaper blur on (animationBlurrySwitch = 1). Restart SystemUI to apply it.")
            else -> setNotice("Wallpaper blur off (animationBlurrySwitch = 0). Restart SystemUI to apply it.")
        }
    }

    /** Changes Developer Options → Smallest width (dp) immediately via `wm density`. */
    fun setSmallestWidthDp(targetDp: Int) {
        if (uiState.busy) return
        val clamped = targetDp.coerceIn(MIN_SMALLEST_WIDTH_DP, MAX_SMALLEST_WIDTH_DP)
        viewModelScope.launch { performSetSmallestWidth(clamped) }
    }

    private suspend fun performSetSmallestWidth(targetDp: Int) = shellMutex.withLock {
        setBusy(true, "Setting smallest width to ${targetDp}dp…")
        val access = resolveShellForAod(allowPrompt = true)
        if (access == null) {
            setBusy(false)
            updateShizukuStatus()
            pendingApplySmallestWidthDp = targetDp
            return@withLock
        }
        if (uiState.restartNeedsAccess) uiState = uiState.copy(restartNeedsAccess = false)

        val infoRes = access.execute("wm size; wm density")
        val sizeRegex = Regex("""(?:Override|Physical) size:\s*(\d+)x(\d+)""")
        val sizeMatches = sizeRegex.findAll(infoRes.output).toList()
        val chosenSize = sizeMatches.lastOrNull()
        val dm = appContext.resources.displayMetrics
        val minSidePx = if (chosenSize != null) {
            minOf(chosenSize.groupValues[1].toInt(), chosenSize.groupValues[2].toInt())
        } else {
            minOf(dm.widthPixels, dm.heightPixels)
        }
        val physicalDensity = Regex("""Physical density:\s*(\d+)""")
            .find(infoRes.output)?.groupValues?.getOrNull(1)?.toIntOrNull()

        val targetDensity = ((minSidePx * 160f) / targetDp).roundToInt().coerceIn(120, 960)
        val useReset = physicalDensity != null && abs(targetDensity - physicalDensity) <= 2
        val cmd = if (useReset) "wm density reset" else "wm density $targetDensity"
        val res = access.execute(cmd)

        setBusy(false)
        if (!res.isSuccess) {
            setNotice("Smallest width failed: ${res.output.take(120)}", isError = true)
            return@withLock
        }
        val appliedDensity = if (useReset && physicalDensity != null) physicalDensity else targetDensity
        val appliedDp = ((minSidePx * 160f) / appliedDensity).roundToInt()
        uiState = uiState.copy(smallestWidthDp = appliedDp)
        setNotice(
            if (useReset) "Smallest width reset to default (${appliedDp}dp)."
            else "Smallest width set to ${appliedDp}dp (density $appliedDensity).",
        )
    }

    private fun setDebugPropToggle(
        enabled: Boolean,
        prop: String,
        enabledKey: String,
        backupKey: String,
        label: String,
        applyState: (Boolean, Boolean) -> Unit,
    ) {
        if (uiState.busy) return
        viewModelScope.launch { performDebugPropToggle(enabled, prop, enabledKey, backupKey, label, applyState) }
    }

    private suspend fun performDebugPropToggle(
        enabled: Boolean,
        prop: String,
        enabledKey: String,
        backupKey: String,
        label: String,
        applyState: (Boolean, Boolean) -> Unit,
    ) = shellMutex.withLock {
        setBusy(true, if (enabled) "Enabling $label…" else "Restoring $label…")
        val access = resolveShellForAod(allowPrompt = true)
        if (access == null) {
            setBusy(false)
            updateShizukuStatus()
            applyState(false, true)
            return@withLock
        }
        if (uiState.restartNeedsAccess) uiState = uiState.copy(restartNeedsAccess = false)

        if (!enabled && prop == CC_BLUR_PROP && uiState.liveCcBlur) {
            // Live blur writes the same key; leave it at 1 for that toggle to own.
            prefs.edit().putBoolean(enabledKey, false).remove(backupKey).apply()
            applyState(false, false)
            setBusy(false)
            setNotice("$label off. gaussblur_level stays 1 while Live blur in control center is on.")
            return@withLock
        }

        if (!enabled) {
            val backup = if (prefs.contains(backupKey)) prefs.getString(backupKey, "").orEmpty() else null
            // No snapshot means the app never set the key: fall back to an explicit off value.
            val value = backup ?: "0"
            val cmd = if (value.isEmpty()) "setprop $prop ''" else "setprop $prop $value"
            val result = access.execute(cmd)
            prefs.edit()
                .remove(backupKey)
                .putBoolean(enabledKey, false)
                .putBoolean(PREF_RESTART_PENDING, true)
                .apply()
            applyState(false, false)
            uiState = uiState.copy(restartPending = true)
            setBusy(false)
            if (result.isSuccess) {
                setNotice("$label off. Key restored to ${if (value.isEmpty()) "unset" else value}. Restart SystemUI to apply it.")
            } else {
                setNotice("Could not restore the key: ${result.output.take(120)}", isError = true)
            }
            return@withLock
        }

        // Remember what was there so turning the switch off can put it back.
        val backup = if (prefs.contains(backupKey)) {
            prefs.getString(backupKey, "").orEmpty()
        } else {
            val current = access.execute("getprop $prop")
            val value = if (current.isSuccess) current.output.trim() else ""
            prefs.edit().putString(backupKey, value).apply()
            value
        }
        val result = access.execute("setprop $prop 1")
        if (!result.isSuccess) {
            setBusy(false)
            setNotice("Could not set $prop: ${result.output.take(120)}", isError = true)
            return@withLock
        }
        val applied = access.execute("getprop $prop")
        val ok = applied.isSuccess && applied.output.trim() == "1"
        prefs.edit()
            .putBoolean(enabledKey, ok)
            .putBoolean(PREF_RESTART_PENDING, true)
            .apply()
        applyState(ok, false)
        uiState = uiState.copy(restartPending = true)
        setBusy(false)
        if (ok) {
            setNotice("$label on (was ${if (backup.isEmpty()) "unset" else backup}). Restart SystemUI to apply it.")
        } else {
            setNotice("The key did not change. Shizuku or Root access may be blocked.", isError = true)
        }
    }


    fun restartSystemUi() {
        if (uiState.busy) return
        viewModelScope.launch {
            shellMutex.withLock {
                setBusy(true, "Restarting SystemUI…")
                // Any working shell can kill SystemUI, so accept Shizuku as well as root.
                val access = resolveShellForAod(allowPrompt = true)
                if (access == null) {
                    setBusy(false)
                    updateShizukuStatus()
                    pendingRestartSystemUi = true
                    uiState = uiState.copy(restartNeedsAccess = true)
                    setNotice("Shell access is required to restart SystemUI. Connect Wireless ADB or grant Root, or reboot instead.", isError = true)
                    return@withLock
                }
                val before = access.execute("pidof com.android.systemui").output.trim()
                // Root can signal the process. Wireless ADB and Shizuku run as the shell user, which
                // cannot, so fall back to the activity manager crashing it (it restarts on its own).
                val kill = access.execute("pkill -f com.android.systemui")
                val result = when {
                    kill.isSuccess -> kill
                    else -> access.execute("am crash com.android.systemui").let { crash ->
                        if (crash.isSuccess) crash else access.execute("cmd activity crash com.android.systemui")
                    }
                }
                // The crash request is asynchronous, so give SystemUI a few seconds to come back.
                var restarted = kill.isSuccess && access.execute("pidof com.android.systemui").output.trim() != before
                if (!restarted && result.isSuccess) {
                    for (attempt in 0 until 16) {
                        delay(500)
                        if (access.execute("pidof com.android.systemui").output.trim() != before) {
                            restarted = true
                            break
                        }
                    }
                }
                setBusy(false)
                if (restarted) {
                    pendingRestartSystemUi = false
                    uiState = uiState.copy(restartNeedsAccess = false, restartPending = false)
                    prefs.edit().putBoolean(PREF_RESTART_PENDING, false).apply()
                    setNotice("SystemUI restarted. The blur changes now take effect.")
                } else {
                    val detail = (result.output.ifBlank { kill.output }).trim().take(100)
                    setNotice(
                        if (detail.isBlank()) "Could not restart SystemUI. Reboot the phone to apply the changes."
                        else "Could not restart SystemUI: $detail",
                        isError = true,
                    )
                }
            }
        }
    }

    fun rebootSystem() {
        if (uiState.busy) return
        viewModelScope.launch {
            shellMutex.withLock {
                setBusy(true, "Rebooting…")
                val status = if (uiState.rootStatus == RootStatus.GRANTED) {
                    RootStatus.GRANTED
                } else {
                    RootBridge.probe().also { uiState = uiState.copy(rootStatus = it) }
                }
                if (status != RootStatus.GRANTED) {
                    setBusy(false)
                    setNotice("Root access is required to reboot.", isError = true)
                    return@withLock
                }
                val res = rootAccess.execute("(svc power reboot || reboot) >/dev/null 2>&1 &")
                // The device goes down almost immediately; only failures surface here.
                setBusy(false)
                setNotice("Rebooting… ${AnimSettings.PROP_KEY} applies fully after the restart.")
                if (!res.isSuccess) {
                    setNotice("Could not reboot: ${res.output.take(100)}", isError = true)
                }
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "aod_preferences"
        private const val SHIZUKU_REQUEST_CODE = 10042
        private const val PREF_FULL_SCREEN = "aod_full_screen"
        private const val PREF_ALL_DAY = "aod_all_day"
        private const val PREF_ACCESS_MODE = "access_mode"
        private const val PREF_ADB_HOST = "adb_host"
        private const val PREF_ADB_PORT = "adb_port"
        private const val PREF_THEME_MODE = "theme_mode"
        private const val PREF_MONET = "monet_enabled"
        private const val PREF_KEY_COLOR = "key_color"
        private const val PREF_PURE_BLACK = "pure_black"
        private const val PREF_BLUR = "blur_enabled"
        private const val PREF_BLUR_INTENSITY = "blur_intensity"
        private const val DEFAULT_BLUR_INTENSITY = 4
        private const val MIN_BLUR_INTENSITY = 2
        private const val MAX_BLUR_INTENSITY = 20
        private const val PREF_LIQUID_GLASS = "liquid_glass_enabled"
        private const val PREF_FLOATING_BOTTOM_BAR = "floating_bottom_bar"
        private const val PREF_AUTO_REFRESH = "auto_refresh_on_open"
        private const val PREF_INSTANT_ANIM = "instant_anim_apply"
        private const val PREF_CC_GLASS = "cc_glass_blur_enabled"
        private const val PREF_CC_BACKUP = "cc_glass_blur_backup"
        private const val PREF_LIVE_ALERT = "live_alert_blur_enabled"
        private const val PREF_LIVE_ALERT_BACKUP = "live_alert_blur_backup"
        private const val PREF_LIVE_CC_BLUR = "live_cc_blur_enabled"
        private const val PREF_LIVE_CC_BACKUP_GAUSS = "live_cc_backup_gauss"
        private const val PREF_CONTOUR_GLOW = "contour_glow_enabled"
        private const val PREF_CONTOUR_GLOW_BACKUP = "contour_glow_backup"
        private const val SETTING_CONTOUR_GLOW = "system_material_stroke_enable"
        private const val PREF_WALLPAPER_BLUR = "wallpaper_blur_enabled"
        private const val SETTING_WALLPAPER_BLUR = "animationBlurrySwitch"
        private const val MIN_SMALLEST_WIDTH_DP = 300
        private const val MAX_SMALLEST_WIDTH_DP = 600
        private const val LIVE_CC_BACKUP_PREFIX = "live_cc_backup_"
        /** The control center blur flags live in System settings, not in props. */
        private val LIVE_CC_SETTINGS = listOf("system_material_blur_enable", "animationBlurrySwitch")
        private const val PREF_RESTART_PENDING = "sysui_restart_pending"
        private const val PREF_UPDATE_CHECKED_AT = "update_checked_at"
        private const val PREF_DISMISSED_UPDATE = "update_dismissed_version"
        private const val UPDATE_CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000
        private const val CC_BLUR_PROP = "debug.systemui.gaussblur_level"
        private const val LIVE_ALERT_PROP = "debug.systemui.anim_level"
    }
}
