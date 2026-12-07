package com.truecoloros.app.access

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.InputStream
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit

private const val DEFAULT_TIMEOUT_MS = 20_000L

data class ShellResult(
    val exitCode: Int,
    val output: String,
    val timedOut: Boolean = false,
) {
    val isSuccess: Boolean get() = exitCode == 0 && !timedOut
}

enum class RootStatus {
    UNKNOWN,
    GRANTED,
    DENIED,
    NOT_AVAILABLE,
}

interface ShellAccess {
    val label: String
    suspend fun execute(command: String): ShellResult
}

private object PipeDrain {
    private val pool = Executors.newCachedThreadPool()
    fun start(stream: InputStream): Future<String> = pool.submit<String> {
        stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }
}

private fun waitForExit(process: Process, timeoutMs: Long): Boolean {
    val aliveMethod = runCatching { process.javaClass.getMethod("alive") }.getOrNull()
    if (aliveMethod != null) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val alive = runCatching { aliveMethod.invoke(process) as? Boolean }.getOrNull()
            if (alive == false) return true
            if (alive == null) break
            try {
                Thread.sleep(25L)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            }
        }
        return runCatching { aliveMethod.invoke(process) as? Boolean }.getOrNull() == false
    }
    return runCatching { process.waitFor(timeoutMs, TimeUnit.MILLISECONDS) }.getOrDefault(false)
}

internal fun runProcess(process: Process, timeoutMs: Long = DEFAULT_TIMEOUT_MS): ShellResult {
    val stdout = PipeDrain.start(process.inputStream)
    val stderr = runCatching { PipeDrain.start(process.errorStream) }.getOrNull()
    runCatching { process.outputStream.close() }

    val finished = waitForExit(process, timeoutMs)
    if (!finished) {
        runCatching { process.destroy() }
        runCatching { process.destroyForcibly() }
    }
    val exitCode = if (finished) runCatching { process.exitValue() }.getOrDefault(-1) else -1
    val outText = runCatching { stdout.get(3, TimeUnit.SECONDS) }.getOrDefault("").trim()
    val errText = stderr?.let { runCatching { it.get(3, TimeUnit.SECONDS) }.getOrDefault("") }?.trim().orEmpty()
    val combined = buildString {
        if (outText.isNotBlank()) append(outText)
        if (errText.isNotBlank()) {
            if (isNotEmpty()) append('\n')
            append(errText)
        }
    }
    val reason = if (finished) {
        combined
    } else {
        val t = "Command timed out after ${timeoutMs / 1000} seconds."
        if (combined.isBlank()) t else "$combined\n$t"
    }
    return ShellResult(exitCode, reason, !finished)
}

object RootBridge {
    suspend fun probe(): RootStatus = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("su", "-c", "id").redirectErrorStream(true).start()
            val result = runCatching { runProcess(process, 30_000L) }.getOrNull() ?: return@withContext RootStatus.DENIED
            if (result.exitCode == 0 && result.output.contains("uid=0")) {
                RootStatus.GRANTED
            } else {
                RootStatus.DENIED
            }
        } catch (_: Throwable) {
            RootStatus.NOT_AVAILABLE
        }
    }
}

class RootShellAccess : ShellAccess {
    override val label: String = "Root"

    override suspend fun execute(command: String): ShellResult = withContext(Dispatchers.IO) {
        try {
            val process = ProcessBuilder("su", "-c", command).redirectErrorStream(true).start()
            runCatching { runProcess(process, 60_000L) }.getOrElse { err ->
                Log.e("AodShell", "Root command failed", err)
                ShellResult(-1, err.message ?: "Root command failed.")
            }
        } catch (t: Throwable) {
            Log.e("AodShell", "Could not start su", t)
            ShellResult(-1, "su is not available: ${t.message ?: "unknown error"}")
        }
    }
}

object ShizukuBridge {
    private val managers = listOf("moe.shizuku.manager", "com.sui.manager")

    fun isInstalled(context: Context): Boolean = managerPackage(context) != null

    fun managerPackage(context: Context): String? = managers.firstOrNull { pkg ->
        runCatching {
            context.packageManager.getPackageInfo(pkg, 0)
            true
        }.getOrDefault(false)
    }

    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isAuthorized(): Boolean = runCatching {
        isRunning() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestPermission(requestCode: Int): Boolean = runCatching {
        Shizuku.requestPermission(requestCode)
        true
    }.getOrDefault(false)

    fun uidLabel(): String? = runCatching {
        if (isAuthorized()) "shell · uid ${Shizuku.getUid()}" else null
    }.getOrNull()
}

class ShizukuShellAccess : ShellAccess {
    override val label: String = "Shizuku"

    override suspend fun execute(command: String): ShellResult = withContext(Dispatchers.IO) {
        if (!ShizukuBridge.isRunning()) {
            return@withContext ShellResult(-1, "Shizuku service is not running.")
        }
        val started = System.currentTimeMillis()
        try {
            val method = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            )
            method.isAccessible = true
            val process = method.invoke(null, arrayOf("sh", "-c", command), null, null) as Process
            val result = runCatching { runProcess(process, DEFAULT_TIMEOUT_MS) }.getOrElse { err ->
                Log.e("AodShell", "Shizuku command failed", err)
                ShellResult(-1, err.message ?: "Shizuku command failed.")
            }
            Log.i("AodShell", "shizuku exit=${result.exitCode} ms=${System.currentTimeMillis() - started}")
            result
        } catch (t: Throwable) {
            Log.e("AodShell", "Could not start the Shizuku process", t)
            val msg = t.cause?.message ?: t.message ?: "unknown error"
            ShellResult(-1, "Could not start the Shizuku shell: $msg")
        }
    }
}

object PropReader {
    suspend fun getprop(key: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val process = ProcessBuilder("getprop", key).redirectErrorStream(true).start()
            if (process.waitFor(2, TimeUnit.SECONDS)) {
                process.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }.trim()
            } else {
                process.destroy()
                ""
            }
        }.getOrDefault("")
    }
}
