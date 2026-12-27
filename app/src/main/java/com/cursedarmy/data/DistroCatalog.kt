package com.cursedarmy.data

enum class Family { DEBIAN, ARCH, ALPINE }

data class DistroSpec(
    val id: String,
    val displayName: String,
    val family: Family,
    val rootfsUrl: String,
    val archiveName: String,
    val updateCommand: String,
    val desktopPackages: Map<String, List<String>>,
    val vncPackages: List<String>
)

object DistroCatalog {
    private const val PD = "https://github.com/termux/proot-distro/releases/download/v4.21.0"
    val all = listOf(
        DistroSpec(
            "ubuntu", "Ubuntu 24.04 ARM64", Family.DEBIAN,
            "$PD/ubuntu-24.04-aarch64.tar.xz", "rootfs.tar.xz", "apt-get update",
            mapOf(
                "xfce" to listOf("xfce4", "xfce4-goodies"),
                "lxqt" to listOf("lxqt"),
                "mate" to listOf("mate-desktop-environment"),
                "kde" to listOf("kde-plasma-desktop"),
                "gnome" to listOf("gnome-session", "gnome-terminal")
            ), listOf("tigervnc-standalone-server", "dbus-x11")
        ),
        DistroSpec(
            "debian", "Debian 12 ARM64", Family.DEBIAN,
            "$PD/debian-bookworm-aarch64.tar.xz", "rootfs.tar.xz", "apt-get update",
            mapOf(
                "xfce" to listOf("xfce4", "xfce4-goodies"),
                "lxqt" to listOf("lxqt"),
                "mate" to listOf("mate-desktop-environment"),
                "kde" to listOf("kde-plasma-desktop"),
                "gnome" to listOf("gnome-core")
            ), listOf("tigervnc-standalone-server", "dbus-x11")
        ),
        DistroSpec(
            "kali", "Kali Linux ARM64", Family.DEBIAN,
            "$PD/kali-rolling-aarch64.tar.xz", "rootfs.tar.xz", "apt-get update",
            mapOf(
                "xfce" to listOf("kali-desktop-xfce"),
                "lxqt" to listOf("lxqt"),
                "mate" to listOf("mate-desktop-environment"),
                "kde" to listOf("kde-plasma-desktop"),
                "gnome" to listOf("gnome-core")
            ), listOf("tigervnc-standalone-server", "dbus-x11")
        ),
        // Parrot's ARM64 rootfs availability varies by release. This is a Debian ARM64 base,
        // not an official Parrot image; it deliberately does not add third-party repositories.
        DistroSpec(
            "parrot", "Parrot-compatible Debian ARM64 base", Family.DEBIAN,
            "$PD/debian-bookworm-aarch64.tar.xz", "rootfs.tar.xz", "apt-get update",
            mapOf(
                "xfce" to listOf("xfce4", "xfce4-goodies"),
                "lxqt" to listOf("lxqt"),
                "mate" to listOf("mate-desktop-environment"),
                "kde" to listOf("kde-plasma-desktop"),
                "gnome" to listOf("gnome-core")
            ), listOf("tigervnc-standalone-server", "dbus-x11")
        ),
        DistroSpec(
            "arch", "Arch Linux ARM64", Family.ARCH,
            "https://os.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz",
            "rootfs.tar.gz", "pacman -Sy --noconfirm",
            mapOf(
                "xfce" to listOf("xfce4", "xfce4-goodies"),
                "lxqt" to listOf("lxqt"),
                "mate" to listOf("mate"),
                "kde" to listOf("plasma", "konsole"),
                "gnome" to listOf("gnome")
            ), listOf("tigervnc", "dbus")
        ),
        // Athena OS does not publish a stable official ARM64 rootfs; use a clean Arch ARM base.
        DistroSpec(
            "athena", "Athena-style Arch ARM64 base", Family.ARCH,
            "https://os.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz",
            "rootfs.tar.gz", "pacman -Sy --noconfirm",
            mapOf(
                "xfce" to listOf("xfce4", "xfce4-goodies"),
                "lxqt" to listOf("lxqt"),
                "mate" to listOf("mate"),
                "kde" to listOf("plasma", "konsole"),
                "gnome" to listOf("gnome")
            ), listOf("tigervnc", "dbus")
        ),
        DistroSpec(
            "alpine", "Alpine Linux ARM64", Family.ALPINE,
            "https://dl-cdn.alpinelinux.org/alpine/latest-stable/releases/aarch64/alpine-minirootfs-latest-aarch64.tar.gz",
            "rootfs.tar.gz", "apk update",
            mapOf(
                "xfce" to listOf("xfce4", "xfce4-terminal"),
                "lxqt" to listOf("lxqt"),
                "mate" to listOf("mate-desktop"),
                "kde" to listOf("plasma-desktop"),
                "gnome" to listOf("gnome")
            ), listOf("tigervnc", "dbus")
        )
    )

    fun byId(id: String): DistroSpec =
        all.firstOrNull { it.id == id } ?: error("Unknown distribution: $id")
}

data class DesktopSpec(val id: String, val displayName: String, val startCommand: String)

object DesktopCatalog {
    val all = listOf(
        DesktopSpec("xfce", "XFCE", "xfce4-session"),
        DesktopSpec("lxqt", "LXQt", "startlxqt"),
        DesktopSpec("mate", "MATE", "mate-session"),
        DesktopSpec("kde", "KDE Plasma", "startplasma-x11"),
        DesktopSpec("gnome", "GNOME", "gnome-session")
    )
    fun byId(id: String) = all.firstOrNull { it.id == id.lowercase() }
        ?: error("Unknown desktop: $id")
}
