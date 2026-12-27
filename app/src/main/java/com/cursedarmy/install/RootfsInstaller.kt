package com.cursedarmy.install

import android.content.Context
import android.os.StatFs
import com.cursedarmy.data.DesktopCatalog
import com.cursedarmy.data.DistroCatalog
import com.cursedarmy.data.Family
import com.cursedarmy.data.VmProfile
import com.cursedarmy.proot.ProotSession
import com.cursedarmy.util.LogBus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import org.apache.commons.compress.compressors.zstandard.ZstdCompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPInputStream

class RootfsInstaller(private val context: Context) {
    private val markerName = ".cursedarmy-rootfs-complete"

    suspend fun install(profile: VmProfile, onProgress: suspend (Int, String) -> Unit) =
        withContext(Dispatchers.IO) {
            val distro = DistroCatalog.byId(profile.distroId)
            val desktop = DesktopCatalog.byId(profile.desktopId)
            val base = File(profile.rootfsPath).apply { mkdirs() }
            val archive = File(base, distro.archiveName)
            val completedRoot = File(base, "fs")
            val staging = File(base, "fs.extracting")
            val log: (String) -> Unit = { LogBus.emit(profile.id, it) }

            if (File(completedRoot, markerName).isFile) {
                onProgress(100, "Rootfs already extracted")
            } else {
                val expectedSize = contentLength(distro.rootfsUrl)
                val required = if (expectedSize > 0L) expectedSize * 3L else 3L * 1024L * 1024L * 1024L
                val stat = StatFs(base.absolutePath)
                if (stat.availableBytes < required) {
                    throw IOException("Insufficient storage: need at least ${required / (1024 * 1024)} MB free.")
                }

                onProgress(0, "Downloading ${distro.displayName}")
                downloadResumable(distro.rootfsUrl, archive) { percent ->
                    onProgress((percent * 40) / 100, "Downloading $percent%")
                }
                onProgress(40, "Extracting rootfs")
                if (staging.exists()) staging.deleteRecursively()
                staging.mkdirs()
                try {
                    extractArchive(archive, staging, log)
                    File(staging, markerName).writeText("complete\n")
                    if (completedRoot.exists()) completedRoot.deleteRecursively()
                    if (!staging.renameTo(completedRoot)) {
                        completedRoot.mkdirs()
                        staging.copyRecursively(completedRoot, overwrite = true)
                        staging.deleteRecursively()
                    }
                } catch (t: Throwable) {
                    staging.deleteRecursively()
                    throw IOException("Rootfs extraction failed: ${t.message}", t)
                }
                archive.delete()
            }

            onProgress(65, "Installing ${desktop.displayName} and TigerVNC")
            val session = ProotSession(context, profile.id, completedRoot)
            val desktopPackages = distro.desktopPackages[desktop.id]
                ?: throw IOException("Desktop ${desktop.id} is unsupported on ${distro.displayName}")
            val packageCommand = when (distro.family) {
                Family.DEBIAN ->
                    "export DEBIAN_FRONTEND=noninteractive; ${distro.updateCommand} && apt-get install -y ${ (desktopPackages + distro.vncPackages).joinToString(" ") }"
                Family.ARCH ->
                    "pacman -Sy --noconfirm archlinux-keyring && pacman -Syu --noconfirm ${ (desktopPackages + distro.vncPackages).joinToString(" ") }"
                Family.ALPINE ->
                    "apk update && apk add ${ (desktopPackages + distro.vncPackages).joinToString(" ") }"
            }
            val installResult = session.runOnce(listOf("/bin/sh", "-lc", packageCommand), log)
            if (installResult.exitCode != 0) {
                throw IOException("Package installation failed (${installResult.exitCode}): ${installResult.stderr.takeLast(700)}")
            }

            onProgress(90, "Configuring VNC")
            val startup = File(completedRoot, "root/.vnc/xstartup")
            startup.parentFile?.mkdirs()
            startup.writeText(
                "#!/bin/sh\n" +
                    "unset SESSION_MANAGER\n" +
                    "unset DBUS_SESSION_BUS_ADDRESS\n" +
                    "export XDG_RUNTIME_DIR=/tmp/runtime-root\n" +
                    "mkdir -p \"$XDG_RUNTIME_DIR\"\n" +
                    "chmod 700 \"$XDG_RUNTIME_DIR\"\n" +
                    "exec ${desktop.startCommand}\n"
            )
            startup.setExecutable(true, true)
            onProgress(100, "Ready")
        }

    private fun contentLength(url: String): Long {
        val connection = (URL(url).openConnection() as HttpURLConnection)
        return try {
            connection.requestMethod = "HEAD"
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            connection.instanceFollowRedirects = true
            connection.connect()
            if (connection.responseCode in 200..399) connection.contentLengthLong else -1L
        } catch (_: Exception) { -1L }
        finally { connection.disconnect() }
    }

    private fun downloadResumable(url: String, destination: File, progress: (Int) -> Unit) {
        val partial = File(destination.parentFile, destination.name + ".part")
        var offset = if (partial.exists()) partial.length() else 0L
        var connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 20_000
            connection.readTimeout = 60_000
            connection.instanceFollowRedirects = true
            if (offset > 0) connection.setRequestProperty("Range", "bytes=$offset-")
            connection.connect()
            if (offset > 0 && connection.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                connection.disconnect()
                partial.delete()
                offset = 0
                connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 20_000
                connection.readTimeout = 60_000
                connection.instanceFollowRedirects = true
                connection.connect()
            }
            if (connection.responseCode !in 200..299) {
                throw IOException("Download HTTP ${connection.responseCode}")
            }
            val append = offset > 0 && connection.responseCode == HttpURLConnection.HTTP_PARTIAL
            val total = if (connection.contentLengthLong > 0) connection.contentLengthLong + if (append) offset else 0L else -1L
            var received = if (append) offset else 0L
            connection.inputStream.use { input ->
                FileOutputStream(partial, append).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        received += count
                        if (total > 0) progress(((received * 100) / total).toInt().coerceIn(0, 100))
                    }
                    output.fd.sync()
                }
            }
            if (partial.length() == 0L) throw IOException("Downloaded rootfs archive is empty.")
            if (destination.exists()) destination.delete()
            if (!partial.renameTo(destination)) partial.copyTo(destination, overwrite = true)
            partial.delete()
        } finally {
            connection.disconnect()
        }
    }

    private fun extractArchive(archive: File, destination: File, log: (String) -> Unit) {
        val input = BufferedInputStream(FileInputStream(archive))
        val decompressed = when {
            archive.name.endsWith(".xz", true) -> XZCompressorInputStream(input)
            archive.name.endsWith(".zst", true) -> ZstdCompressorInputStream(input)
            archive.name.endsWith(".gz", true) -> GZIPInputStream(input)
            else -> input
        }
        val links = mutableListOf<TarArchiveEntry>()
        TarArchiveInputStream(decompressed).use { tar ->
            while (true) {
                val entry = tar.nextTarEntry ?: break
                val output = safeTarget(destination, entry.name) ?: throw IOException("Unsafe tar path: ${entry.name}")
                when {
                    entry.isDirectory -> output.mkdirs()
                    entry.isSymbolicLink || entry.isLink -> links += entry
                    entry.isFile -> {
                        output.parentFile?.mkdirs()
                        FileOutputStream(output).use { out ->
                            var remaining = entry.size
                            val buffer = ByteArray(64 * 1024)
                            while (remaining > 0) {
                                val count = tar.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                                if (count < 0) throw IOException("Unexpected end of tar entry: ${entry.name}")
                                out.write(buffer, 0, count)
                                remaining -= count
                            }
                        }
                        val mode = entry.mode
                        output.setReadable((mode and 0b100100100) != 0, false)
                        output.setWritable((mode and 0b010010010) != 0, false)
                        output.setExecutable((mode and 0b001001001) != 0, false)
                    }
                }
                if (entry.name.count { it == '/' } % 80 == 0) log("Extracting ${entry.name}")
            }
        }
        // Create links only after regular files, preventing an archive symlink from redirecting extraction.
        links.filter { it.isSymbolicLink }.forEach { entry ->
            val target = safeTarget(destination, entry.name) ?: return@forEach
            target.parentFile?.mkdirs()
            try { android.system.Os.symlink(entry.linkName, target.absolutePath) }
            catch (_: Exception) { target.writeText(entry.linkName) }
        }
        links.filter { it.isLink }.forEach { entry ->
            val target = safeTarget(destination, entry.name) ?: return@forEach
            val source = safeTarget(destination, entry.linkName) ?: return@forEach
            target.parentFile?.mkdirs()
            if (source.isFile) source.copyTo(target, overwrite = true)
        }
    }

    private fun safeTarget(root: File, archivePath: String): File? {
        val normalized = archivePath.replace('\\', '/').removePrefix("/")
        if (normalized.split('/').any { it == ".." }) return null
        val target = File(root, normalized).canonicalFile
        val base = root.canonicalFile
        return if (target.path == base.path || target.path.startsWith(base.path + File.separator)) target else null
    }
}
