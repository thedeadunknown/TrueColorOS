package com.truecoloros.app.access

import android.content.Context
import android.util.Log
import com.flyfishxu.kadb.Kadb
import com.flyfishxu.kadb.cert.KadbCert
import com.flyfishxu.kadb.cert.OkioFilePrivateKeyStore
import com.flyfishxu.kadb.mdns.KadbMdnsAndroid
import com.flyfishxu.kadb.mdns.MdnsDiscoveryState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import java.io.File

private const val ADB_TAG = "AodAdb"

/** adbd listens on loopback too, so the app talks to its own device without a network round trip. */
private const val ADB_LOOPBACK = "127.0.0.1"

/**
 * Built-in ADB client.
 *
 * Wireless debugging pairs an RSA identity over the same protocol the platform `adb` tool uses,
 * which hands the app the shell uid (2000) without installing or running Shizuku.
 */
object AdbBridge {
    private val mutex = Mutex()
    private var identityReady = false
    private var session: Kadb? = null
    private var sessionHost = ADB_LOOPBACK
    private var sessionPort = 0

    fun prepare(context: Context) {
        val app = context.applicationContext
        if (identityReady) return
        synchronized(this) {
            if (identityReady) return
            val keyFile = File(app.filesDir, "adb_identity.pem")
            KadbCert.configure(store = OkioFilePrivateKeyStore(keyFile.absolutePath.toPath()))
            identityReady = true
        }
    }

    val isConnected: Boolean
        get() = runCatching { session?.connectionCheck() == true }.getOrDefault(false)

    val connectedPort: Int? get() = if (isConnected && sessionPort > 0) sessionPort else null

    /** Pair using the 6-digit code the device shows; no host computer involved. */
    suspend fun pair(context: Context, host: String?, port: Int, code: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            prepare(context)
            val trimmed = code.trim()
            if (trimmed.length < 6) {
                return@withContext Result.failure(IllegalArgumentException("Enter the 6-digit pairing code."))
            }
            runCatching {
                var lastError: Throwable? = null
                for (target in candidates(host)) {
                    val attempt = runCatching { Kadb.pair(target, port, trimmed) }
                    if (attempt.isSuccess) {
                        Log.i(ADB_TAG, "Paired with adbd on $target:$port")
                        return@runCatching
                    }
                    lastError = attempt.exceptionOrNull()
                }
                throw lastError ?: IllegalStateException("Pairing failed.")
            }
        }

    /** Opens a shell transport; the handshake is verified with `id -u` so a stale port fails loudly. */
    suspend fun connect(context: Context, host: String?, port: Int): Boolean {
        prepare(context)
        return mutex.withLock { withContext(Dispatchers.IO) { connectLocked(host, port) } }
    }

    /** adbd answers on loopback too, so a changing Wi-Fi address never breaks a saved pairing. */
    private fun candidates(host: String?): List<String> =
        listOfNotNull(host?.takeIf { it.isNotBlank() }, ADB_LOOPBACK).distinct()

    private fun connectLocked(host: String?, port: Int): Boolean {
        closeSession()
        for (target in candidates(host)) {
            if (connectTo(target, port)) return true
        }
        return false
    }

    private fun connectTo(target: String, port: Int): Boolean {
        return runCatching {
            val candidate = Kadb.create(target, port, connectTimeout = 8_000, socketTimeout = 30_000)
            val uid = candidate.shell("id -u").allOutput.trim()
            if (uid == "2000" || uid == "0") {
                session = candidate
                sessionHost = target
                sessionPort = port
                Log.i(ADB_TAG, "Connected to adbd on port $port as uid $uid")
                true
            } else {
                Log.w(ADB_TAG, "adbd on port $port answered with uid '$uid'")
                candidate.close()
                false
            }
        }.getOrElse { error ->
            Log.w(ADB_TAG, "Could not reach adbd on port $port", error)
            false
        }
    }

    suspend fun execute(command: String): ShellResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            val current = session
            if (current == null) {
                return@withContext ShellResult(-1, "Wireless ADB is not connected.")
            }
            runCatching {
                val response = current.shell(command)
                ShellResult(response.exitCode, response.allOutput.trim())
            }.getOrElse { error ->
                Log.w(ADB_TAG, "ADB shell failed, reconnecting", error)
                session = null
                val restored = if (sessionPort > 0) connectLocked(sessionHost, sessionPort) else false
                if (restored) {
                    ShellResult(-1, "Wireless ADB reconnected. Try again.")
                } else {
                    ShellResult(-1, "Wireless ADB connection lost. Re-pair with Wireless debugging.")
                }
            }
        }
    }

    fun disconnect() {
        closeSession()
    }

    private fun closeSession() {
        runCatching { session?.close() }
        session = null
    }
}

class AdbShellAccess : ShellAccess {
    override val label: String = "Wireless ADB"

    override suspend fun execute(command: String): ShellResult = AdbBridge.execute(command)
}

/** Thin wrapper so the UI can follow mDNS discovery of the pairing and connect endpoints. */
class AdbDiscovery(context: Context) {
    private val mdns = KadbMdnsAndroid(context.applicationContext)

    val state: StateFlow<MdnsDiscoveryState> get() = mdns.state

    fun start() {
        runCatching { mdns.start() }.onFailure { Log.w(ADB_TAG, "Could not start ADB discovery", it) }
    }

    fun stop() {
        runCatching { mdns.stop() }
    }

    fun close() {
        runCatching { mdns.close() }
    }
}
