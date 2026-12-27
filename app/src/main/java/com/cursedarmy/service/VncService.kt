package com.cursedarmy.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.cursedarmy.CursedArmyApp
import com.cursedarmy.R
import com.cursedarmy.data.VmProfile
import com.cursedarmy.proot.ProotSession
import com.cursedarmy.vnc.NoVncServer
import fi.iki.elonen.NanoHTTPD
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

class VncService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var session: ProotSession? = null
    private var server: NoVncServer? = null
    private var activeVmId: String? = null
    private var activeDisplay: Int? = null
    private var activeTcpPort: Int? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                scope.launch { stopVm(); stopSelf(startId) }
                return START_NOT_STICKY
            }
            else -> {
                val vmId = intent?.getStringExtra(EXTRA_VM_ID) ?: return START_NOT_STICKY
                startForeground(NOTIFICATION_ID, notification(vmId))
                scope.launch { startVm(vmId) }
                return START_STICKY
            }
        }
    }

    private suspend fun startVm(vmId: String) {
        try {
            if (activeVmId == vmId && session != null) return
            stopVm()
            val db = (applicationContext as CursedArmyApp).database
            val profile = db.vmDao().get(vmId) ?: error("VM profile not found")
            if (profile.status != "READY" && profile.status != "RUNNING") {
                error("Install this Linux profile before starting it.")
            }
            val root = File(profile.rootfsPath, "fs")
            if (!File(root, ".cursedarmy-rootfs-complete").isFile) error("Rootfs is incomplete.")
            val display = allocateDisplay()
            val tcpPort = 5900 + display
            writeXstartup(root, profile.desktopId)
            val proot = ProotSession(this, vmId, root)
            session = proot
            activeVmId = vmId
            activeDisplay = display
            activeTcpPort = tcpPort
            val shell = "vncserver :$display -geometry 1920x1080 -depth 24 -localhost yes -SecurityTypes None; exec tail -f /dev/null"
            proot.startInteractive(listOf("/bin/sh", "-lc", shell))
            if (!waitForPort(tcpPort, 25_000)) {
                proot.runOnce(listOf("/bin/sh", "-lc", "vncserver -kill :$display || true"))
                proot.kill()
                error("TigerVNC did not open TCP port $tcpPort.")
            }
            val web = NoVncServer(this, tcpPort, 6080)
            web.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false)
            server = web
            db.vmDao().update(profile.copy(status = "RUNNING", vncPort = tcpPort))
        } catch (t: Throwable) {
            android.util.Log.e("CursedArmy", "VM start failed", t)
            stopVm()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun writeXstartup(root: File, desktopId: String) {
        val command = when (desktopId.lowercase()) {
            "xfce" -> "xfce4-session"
            "lxqt" -> "startlxqt"
            "mate" -> "mate-session"
            "kde" -> "startplasma-x11"
            "gnome" -> "gnome-session"
            else -> error("Unsupported desktop: $desktopId")
        }
        val file = File(root, "root/.vnc/xstartup")
        file.parentFile?.mkdirs()
        file.writeText(
            "#!/bin/sh\n" +
                "unset SESSION_MANAGER\n" +
                "unset DBUS_SESSION_BUS_ADDRESS\n" +
                "export XDG_RUNTIME_DIR=/tmp/runtime-root\n" +
                "mkdir -p \"$XDG_RUNTIME_DIR\"\n" +
                "chmod 700 \"$XDG_RUNTIME_DIR\"\n" +
                "exec $command\n"
        )
        file.setExecutable(true, true)
    }

    private fun allocateDisplay(): Int {
        for (display in 1..10) {
            val port = 5900 + display
            val free = try {
                ServerSocket().use { socket ->
                    socket.reuseAddress = false
                    socket.bind(InetSocketAddress("127.0.0.1", port))
                    true
                }
            } catch (_: Exception) { false }
            if (free) return display
        }
        error("No free VNC port in range 5901-5910.")
    }

    private suspend fun waitForPort(port: Int, timeoutMs: Long): Boolean = withContext(Dispatchers.IO) {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            try {
                Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 400); return@withContext true }
            } catch (_: Exception) { Thread.sleep(300) }
        }
        false
    }

    private suspend fun stopVm() {
        val vmId = activeVmId
        val display = activeDisplay
        val proot = session
        if (proot != null && display != null) {
            try {
                proot.runOnce(listOf("/bin/sh", "-lc", "vncserver -kill :$display || true"))
            } catch (_: Exception) {}
        }
        try { server?.stop() } catch (_: Exception) {}
        server = null
        proot?.kill()
        session = null
        activeDisplay = null
        activeTcpPort = null
        activeVmId = null
        if (vmId != null) {
            try {
                val db = (applicationContext as CursedArmyApp).database
                db.vmDao().get(vmId)?.let { db.vmDao().update(it.copy(status = "READY")) }
            } catch (_: Exception) {}
        }
    }

    private fun notification(vmId: String): Notification {
        val channel = "cursedarmy_vnc"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && manager.getNotificationChannel(channel) == null) {
            manager.createNotificationChannel(NotificationChannel(channel, "Linux desktop", NotificationManager.IMPORTANCE_LOW))
        }
        return NotificationCompat.Builder(this, channel)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle("CursedArmy")
            .setContentText("Linux desktop running: $vmId")
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        kotlinx.coroutines.runBlocking(Dispatchers.IO) { stopVm() }
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_START = "com.cursedarmy.action.START_VM"
        const val ACTION_STOP = "com.cursedarmy.action.STOP_VM"
        const val EXTRA_VM_ID = "vmId"
        private const val NOTIFICATION_ID = 12
    }
}
