package app.presto

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Installs Presto so that Android Auto takes it.
 *
 * Android Auto only shows Car App Library apps installed by the Play Store, and Presto comes from GitHub's
 * releases. The system's package installer, though, records whatever installer it is told: given
 * [Intent.EXTRA_INSTALLER_PACKAGE_NAME] = the Play Store, the app counts as installed by it. (The same trick
 * as KingInstaller's "classic method"; it works where the phone's installer honours that extra, as Google's
 * and Samsung's do.)
 *
 * So Presto reinstalls its own APK that way once ("Activate"), and installs its updates the same way, which
 * keeps the Play Store as installer. Android asks once to allow installs from Presto, then confirms each one.
 */
object Installer {
    private const val TAG = "Presto/Installer"
    private const val PLAY_STORE = "com.android.vending"
    private const val APK = "application/vnd.android.package-archive"

    private val _fromPlayStore = MutableStateFlow(true)
    /** Whether Android Auto will take Presto; true until first checked, so nothing flashes. */
    val fromPlayStore: StateFlow<Boolean> = _fromPlayStore.asStateFlow()

    private val _download = MutableStateFlow<Float?>(null)
    /** An update being downloaded, 0..1; null when there is none. */
    val download: StateFlow<Float?> = _download.asStateFlow()

    /** What to do once installs from Presto are allowed, if it had to ask for that first. */
    private var waiting: (suspend (Context) -> Boolean)? = null

    /** Checks the installer again: on every return to the app, since an install happens outside it. */
    fun refresh(context: Context) {
        _fromPlayStore.value = installer(context) == PLAY_STORE
    }

    private fun installer(context: Context): String? = runCatching {
        val pm = context.packageManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            pm.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            pm.getInstallerPackageName(context.packageName)
        }
    }.getOrNull()

    /** Reinstalls the APK Presto runs from, with the Play Store as installer. */
    suspend fun activate(context: Context): Boolean = whenAllowed(context) { ctx ->
        val apk = withContext(Dispatchers.IO) {
            runCatching {
                File(ctx.applicationInfo.sourceDir).copyTo(target(ctx, "presto.apk"), overwrite = true)
            }.onFailure { Log.w(TAG, "copy", it) }.getOrNull()
        }
        apk != null && install(ctx, apk)
    }

    /** Downloads a release's APK and installs it, with the Play Store as installer. */
    suspend fun update(context: Context, url: String): Boolean = whenAllowed(context) { ctx ->
        val apk = downloadApk(ctx, url)
        apk != null && install(ctx, apk)
    }

    /** After a return to the app: goes on with what waited for the permission, if it is there now. */
    suspend fun resume(context: Context) {
        val next = waiting ?: return
        if (!context.packageManager.canRequestPackageInstalls()) return
        waiting = null
        next(context)
    }

    private suspend fun whenAllowed(context: Context, action: suspend (Context) -> Boolean): Boolean {
        if (context.packageManager.canRequestPackageInstalls()) return action(context)
        waiting = action
        return runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }.onFailure { Log.w(TAG, "permission", it); waiting = null }.isSuccess
    }

    private fun target(context: Context, name: String): File =
        File(context.cacheDir, "install").apply { mkdirs() }.resolve(name)

    private suspend fun downloadApk(context: Context, url: String): File? = withContext(Dispatchers.IO) {
        _download.value = 0f
        try {
            val file = target(context, "update.apk")
            val connection = URL(url).openConnection() as HttpURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            try {
                if (connection.responseCode != 200) error("HTTP ${connection.responseCode}")
                val total = connection.contentLengthLong
                connection.inputStream.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) _download.value = (done.toFloat() / total).coerceIn(0f, 1f)
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            // Only Presto itself: the system then checks it is signed with the same key.
            val pm = context.packageManager
            val name = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(file.path, 0)
            }?.packageName
            if (name != context.packageName) error("not Presto: $name")
            file
        } catch (e: Exception) {
            Log.w(TAG, "download", e)
            null
        } finally {
            _download.value = null
        }
    }

    private fun install(context: Context, apk: File): Boolean = runCatching {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", apk)
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_INSTALL_PACKAGE)
            .setDataAndType(uri, APK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true)
            .putExtra(Intent.EXTRA_INSTALLER_PACKAGE_NAME, PLAY_STORE)
        context.startActivity(intent)
    }.onFailure { Log.w(TAG, "install", it) }.isSuccess
}
