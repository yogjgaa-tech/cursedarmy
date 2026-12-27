package com.cursedarmy.data

data class Distro(val id: String, val label: String, val url: String)
object Catalog {
    // ARM64 rootfs URLs are pinned to release snapshots where possible. Update these when upstream rotates images.
    val distros = listOf(
        Distro("ubuntu", "Ubuntu 24.04 ARM64", "https://cloud-images.ubuntu.com/minimal/releases/noble/release/ubuntu-24.04-minimal-cloudimg-arm64-root.tar.xz"),
        Distro("debian", "Debian ARM64", "https://github.com/termux/proot-distro/releases/download/v4.21.0/debian-bookworm-aarch64-pd-v4.21.0.tar.xz"),
        Distro("kali", "Kali ARM64", "https://kali.download/nethunter-images/current/rootfs/kalifs-arm64-full.tar.xz"),
        Distro("parrot", "Parrot ARM64", "https://deb.parrot.sh/parrot/pool/main/p/parrot-core/"),
        Distro("arch", "Arch Linux ARM64", "https://geo.mirror.pkgbuild.com/images/latest/ArchLinuxARM-aarch64-rootfs.tar.gz"),
        Distro("athena", "Athena OS (Arch base)", "https://geo.mirror.pkgbuild.com/images/latest/ArchLinuxARM-aarch64-rootfs.tar.gz"),
        Distro("alpine", "Alpine ARM64", "https://dl-cdn.alpinelinux.org/alpine/v3.20/releases/aarch64/alpine-minirootfs-3.20.0-aarch64.tar.gz")
    )
    val desktops = listOf("XFCE", "LXQt", "MATE", "KDE Plasma", "GNOME")
}
