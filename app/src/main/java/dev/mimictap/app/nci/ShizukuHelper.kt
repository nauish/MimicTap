package dev.mimictap.app.nci

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import dev.mimictap.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class ShizukuStatus {
    NOT_RUNNING,
    NEEDS_PERMISSION,
    READY,
}

/**
 * Optional on-device WRITE_SECURE_SETTINGS grant via Shizuku (100% offline IPC).
 */
object ShizukuHelper {

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    const val REQUEST_CODE = 1001

    fun getStatus(): ShizukuStatus {
        return try {
            if (!Shizuku.pingBinder()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.isPreV11()) {
                ShizukuStatus.NOT_RUNNING
            } else if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuStatus.READY
            } else {
                ShizukuStatus.NEEDS_PERMISSION
            }
        } catch (_: Throwable) {
            ShizukuStatus.NOT_RUNNING
        }
    }

    fun requestPermission() {
        runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        }
    }

    fun openShizukuApp(context: Context): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        return true
    }

    /**
     * Grants WRITE_SECURE_SETTINGS to MimicTap using Shizuku's privileged shell process.
     */
    suspend fun grantWriteSecureSettings(): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            check(getStatus() == ShizukuStatus.READY) {
                "Shizuku is not running or permission has not been granted."
            }
            val cmd = arrayOf(
                "pm",
                "grant",
                BuildConfig.APPLICATION_ID,
                "android.permission.WRITE_SECURE_SETTINGS",
            )
            // Use Shizuku.newProcess via reflection for compatibility across Shizuku API versions
            val newProcessMethod = Shizuku::class.java.getDeclaredMethod(
                "newProcess",
                Array<String>::class.java,
                Array<String>::class.java,
                String::class.java,
            ).apply { isAccessible = true }

            val process = newProcessMethod.invoke(null, cmd, null, null) as Process
            val errOutput = process.errorStream.bufferedReader().use { it.readText() }.trim()
            val exitCode = process.waitFor()
            if (exitCode != 0) {
                error("pm grant failed (exit $exitCode): $errOutput")
            }
            "WRITE_SECURE_SETTINGS granted via Shizuku"
        }
    }
}
