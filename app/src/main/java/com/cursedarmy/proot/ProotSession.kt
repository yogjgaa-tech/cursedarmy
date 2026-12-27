package com.cursedarmy.proot

import android.content.Context
import android.os.Build
import com.cursedarmy.util.ShellUtil
import java.io.File
import java.io.IOException

/**
 * App-private proot launcher. CI places the Android/Termux aarch64 executable at
 * assets/proot/aarch64/proot and its Termux shared libraries at assets/proot/aarch64/lib/.
 * The executable is copied to filesDir on first use because Android assets are read-only.
 */
class ProotSession(
    private val context: Context,
    private val vmId: String,
    val rootfsDir: File
) {
    private val runtimeDir = File(context.filesDir, "proot-runtime").apply { mkdirs() }
    private val prootFile = File(context.filesDir, "proot")
    private val libraryDir = File(runtimeDir, "lib")
    @Volatile private var process: Process? = null

    init {
        ensureRuntime()
    }

    private fun ensureRuntime() {
        if (Build.SUPPORTED_ABIS.none { it == "arm64-v8a" || it == "aarch64" }) {
            throw IOException("CursedArmy currently requires an ARM64 Android device.")
        }
        if (!prootFile.exists() || prootFile.length() == 0L) {
            val packaged = File(context.applicationInfo.nativeLibraryDir, "libproot.so")
            if (packaged.isFile && packaged.length() > 0L) {
                packaged.inputStream().use { input ->
                    prootFile.outputStream().use { output -> input.copyTo(output) }
                }
            } else {
                context.assets.open("proot/aarch64/proot").use { input ->
                    prootFile.outputStream().use { output -> input.copyTo(output) }
                }
            }
        }
        if (!prootFile.setExecutable(true, true) && !prootFile.canExecute()) {
            throw IOException("Could not mark app-private proot binary executable.")
        }
        if (!libraryDir.exists()) libraryDir.mkdirs()
        try {
            val names = context.assets.list("proot/aarch64/lib").orEmpty()
            for (name in names) {
                val destination = File(libraryDir, name)
                if (!destination.exists()) {
                    context.assets.open("proot/aarch64/lib/$name").use { input ->
                        destination.outputStream().use { output -> input.copyTo(output) }
                    }
                    destination.setReadable(true, true)
                }
            }
        } catch (_: Exception) {
            // Some builds may use a self-contained/static proot executable.
        }
    }

    private fun baseArgs(): List<String> {
        if (!rootfsDir.isDirectory) throw IOException("Rootfs not found: ${rootfsDir.absolutePath}")
        val tmp = File(context.cacheDir, "proot-$vmId").apply { mkdirs() }
        return listOf(
            prootFile.absolutePath,
            "--link2symlink",
            "-0",
            "-r", rootfsDir.absolutePath,
            "-b", "/dev:/dev",
            "-b", "/proc:/proc",
            "-b", "/sys:/sys",
            "-b", "${tmp.absolutePath}:/tmp",
            "-b", "${context.filesDir.absolutePath}:/host-files",
            "-w", "/root"
        )
    }

    fun runOnce(command: List<String>, onLine: (String) -> Unit = {}): ShellUtil.Result {
        val builder = ProcessBuilder(baseArgs() + command).redirectErrorStream(false)
        builder.environment()["HOME"] = "/root"
        builder.environment()["TMPDIR"] = "/tmp"
        builder.environment()["LD_LIBRARY_PATH"] =
            libraryDir.absolutePath + ":" + (builder.environment()["LD_LIBRARY_PATH"] ?: "")
        return ShellUtil.run(builder, onLine)
    }

    @Synchronized
    fun startInteractive(command: List<String>): Process {
        process?.let { if (it.isAlive) return it }
        val builder = ProcessBuilder(baseArgs() + command).redirectErrorStream(true)
        builder.environment()["HOME"] = "/root"
        builder.environment()["TMPDIR"] = "/tmp"
        builder.environment()["LD_LIBRARY_PATH"] =
            libraryDir.absolutePath + ":" + (builder.environment()["LD_LIBRARY_PATH"] ?: "")
        val started = builder.start()
        process = started
        Thread {
            started.inputStream.bufferedReader().useLines { lines ->
                lines.forEach { com.cursedarmy.util.LogBus.emit(vmId, it) }
            }
        }.apply { isDaemon = true; start() }
        return started
    }

    @Synchronized
    fun kill() {
        process?.destroy()
        if (process?.isAlive == true) process?.destroyForcibly()
        process = null
    }
}
