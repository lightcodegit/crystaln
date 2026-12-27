package com.crystaln.vpn.desktop.net

import com.crystaln.vpn.desktop.AppDirs
import java.io.File
import java.net.URL
import java.util.zip.ZipFile

/**
 * External binaries needed by the desktop app: the official Xray-core build,
 * tun2socks (TUN mode on top of the local socks proxy), the userspace
 * AmneziaWG daemon with its `awg` configuration utility, and the geosite
 * database for ad blocking. Everything is downloaded once into
 * ~/.local/share/crystaln/bin; connect() refuses to run without them.
 *
 * amneziawg-go is built from upstream by the `awg.yml` GitHub workflow in the
 * public `lightcodegit/crystaln-binaries` repository (this private repository's
 * release assets cannot be downloaded without a GitHub token).
 */
object Binaries {

    const val XRAY = "xray"
    const val TUN2SOCKS = "tun2socks"
    const val AWG_GO = "amneziawg-go"
    const val AWG = "awg"

    /** Официальный клиент sing-box (TUIC / AnyTLS / Hysteria v1). */
    const val SINGBOX = "sing-box"

    /** Официальный клиент Hysteria2 (child-процесс с локальным SOCKS5). */
    const val HYSTERIA = "hysteria"

    /** Windows: amneziawg.exe — менеджер туннель-сервисов AmneziaWG. */
    const val AWG_SERVICE = "amneziawg"

    // Xray-core и tun2socks запинены по версии и sha256 релизного ассета:
    // плавающая latest-загрузка без хеша исполняла бы любой новый релиз.
    private const val XRAY_VERSION = "v26.11.9"
    private val XRAY_ZIP_SHA256 = mapOf(
        "linux-64" to "b651f7e1d9966ee2c1b1ee1bf8b52c72771824d3065dce96bbc8bcc19ed95f82",
        "linux-arm64-v8a" to "64ed6858982a7f5eb85d88b811089063bd4f17561f4c8f44e0f1dc8e6f6430be",
        "windows-64" to "1262522266337b824f07beb8e1375786b437683b3890105469088f8e17e0a69d",
        "windows-arm64-v8a" to "9fdd48ff890e54ffdc37f92df9037c940fe4d4f914755b70cc644b97e9678a83",
    )
    private const val GEOSITE_VERSION = "20261221094014"
    private const val GEOSITE_SHA256 = "618b981e18d85caeeadc52c2d85b1bfc52af34698859807c122baa38719db520"
    private const val TUN2SOCKS_VERSION = "v2.7.0"
    private val TUN2SOCKS_ZIP_SHA256 = mapOf(
        "linux-amd64" to "a612baa287a3b6de6221f74fd02b442a50888508227ecf51e1288a5ccbb77381",
        "linux-arm64" to "3931476c9cfa8fa236d23aeaf36767df0eb27cc11ecaab699faba57744450f49",
        "windows-amd64" to "c5d46e9452f6c9cc7c15ab9158d6d6a0169ceecd6bca019ce476b49337d2be43",
        "windows-arm64" to "74497771068da13f42921adfc540f2abb9ac822404582c8cbe34d30e8c0ea1f5",
    )

    // Hysteria2 app/v2.14.0 raw binaries, pinned by release digest.
    private val HYSTERIA_SHA256 = mapOf(
        "linux-amd64" to "fc25edff9948708cb00a4ff01f3bcc677660aca0505336980362d2",
        "linux-arm64" to "e7c52241299fe85aba11e9d36e85d8d88ddbb5799ac0e33d272219d20e313bab",
        "windows-amd64" to "6ee18e99f826670a249ad20400c536900cb6fb5369237fdf9032ac92d80",
        "windows-arm64" to "04d0e6cdde5cd6dc41f023e5f645ce76212f2f31d1f08d69a6f0cdba4c0b9c75",
    )

    // sing-box v1.14.4 release archives, pinned by release digest.
    private const val SINGBOX_VERSION = "1.14.4"
    private val SINGBOX_SHA256 = mapOf(
        "linux-amd64" to "699a1b510aa4396b2176d32d1181920399ebf1e267835da6f3b598d0f7c24968",
        "linux-arm64" to "436441f76ee2f7fe21b5b2d426d3cb261a480455a704865789ad533e4273ec26",
        "windows-amd64" to "99185d75d314a07dbba4a130c8ad986cbeb629a07927975636b341ca61f991df",
        "windows-arm64" to "8cd0a4d0cd8cd480be5731ac31f17038969a42d12add9feb6e031fd43d85bbae",
    )

    /** Hard cap for any downloaded binary/archive; real assets are far below it. */
    private const val MAX_DOWNLOAD_BYTES = 256L * 1024 * 1024

    private const val AWG_GO_RELEASE =
        "https://github.com/lightcodegit/crystaln-binaries/releases/download/awg-go-bin"
    private const val AWG_TOOLS_ZIP =
        "https://github.com/amnezia-vpn/amneziawg-tools/releases/download/" +
            "v3.1.20260812/ubuntu-22.04-amneziawg-tools.zip"

    // Windows: AmneziaWG и OpenVPN распространяются MSI-установщиками, но их
    // можно распаковать БЕЗ установки (`msiexec /a`) и использовать портативно.
    private const val AWG_WIN_RELEASE =
        "https://github.com/amnezia-vpn/amneziawg-windows-client/releases/download/3.1.0"
    private const val OPENVPN_MSI_URL =
        "https://swupdate.openvpn.org/community/releases/OpenVPN-2.7.9-I002-%s.msi"

    // AmneziaWG artifacts pinned by release digest (custom go binaries,
    // linux tools zip, and the Windows MSI).
    private val AWG_GO_SHA256 = mapOf(
        "amd64" to "231fd71d83a93c4d973211b39a916d244fe282bfa7078cab088bb4d8e899b21d",
        "arm64" to "61cdb68880385c92aaf19c8d6c516607dfc457aa84da912604cd65782076893b",
    )
    private const val AWG_TOOLS_ZIP_SHA256 =
        "919e9d0a367c7c72f9c16b7d0a9f3a943628353b2210a33cb4b582785ba56"
    private val AWG_WIN_MSI_SHA256 = mapOf(
        "amd64" to "a1b48ea8699cd347832a3691d832004574ef8ad65bcf887611ac8acb99b7de8b",
        "arm64" to "3aec023884944890fac151f9cd4be3e92d39f9987c49da248837529c006ea2aa",
    )

    // OpenVPN 2.7.9-I002 MSI from swupdate.openvpn.org, pinned by SHA-256.
    private val OPENVPN_MSI_SHA256 = mapOf(
        "amd64" to "d050efadc6cabc4e304eb810dd7fedfc54b859d34730ab9cdcb22d61eb86ab7a",
        "arm64" to "8bd057b45358161477438936a0160a17ad596d0069c96b3ede66f5004b0fb7d2",
    )

    data class Status(
        val xrayReady: Boolean,
        val tun2socksReady: Boolean,
        val geositeReady: Boolean,
        val awgReady: Boolean,
        val hysteriaReady: Boolean,
        val singboxReady: Boolean,
        /** Windows: wintun.dll лежит рядом с tun2socks/openvpn (иначе TUN нем). */
        val wintunReady: Boolean = true,
        /** Windows: портативный openvpn извлечён в bin/openvpn (на Linux системный). */
        val openVpnReady: Boolean = false,
    ) {
        val proxyModeReady: Boolean get() = xrayReady
        val tunModeReady: Boolean get() = xrayReady && tun2socksReady && wintunReady
    }

    private val p = com.crystaln.vpn.desktop.Platform

    /** Extracts binaries bundled in the app resources (MSI installer) on first run. */
    fun ensureBundled() {
        val bin = AppDirs.binDir()
        try { bin.mkdirs() } catch (_: Throwable) { }
        val loader = Binaries::class.java.classLoader
        val manifest = loader.getResourceAsStream("crystaln/bin/manifest.txt") ?: return
        val binCanonical = bin.canonicalPath
        manifest.bufferedReader().use { reader ->
            reader.readLines().forEach { rel ->
                val name = rel.trim()
                if (name.isEmpty()) return@forEach
                val target = File(bin, name)
                // Manifest names must stay inside bin/: reject absolute paths
                // and ../ traversal instead of trusting the bundled list.
                if (!target.canonicalPath.startsWith(binCanonical + File.separator)) return@forEach
                if (target.exists()) return@forEach
                val stream = loader.getResourceAsStream("crystaln/bin/$name") ?: return@forEach
                var tmp: File? = null
                try {
                    target.parentFile?.mkdirs()
                    // Extract beside the target and rename, so an interrupted
                    // copy never leaves a partial binary that later runs
                    // would mistake for a ready one.
                    tmp = File(target.parentFile, target.name + ".part-" + System.nanoTime())
                    stream.use { input ->
                        tmp.outputStream().use { out -> input.copyTo(out) }
                    }
                    var renamed = tmp.renameTo(target)
                    if (!renamed) {
                        target.delete()
                        renamed = tmp.renameTo(target)
                    }
                    if (!renamed) return@forEach
                    if (name.endsWith(".exe") || name == "xray" || name == "awg" || name.endsWith("tun2socks")) {
                        target.setExecutable(true)
                    }
                } catch (_: Throwable) {
                    tmp?.delete()
                }
            }
        }
    }

    fun status(): Status {
        ensureBundled()
        val bin = AppDirs.binDir()
        // На Windows файлы называются xray.exe и т.д. — через Platform.binName.
        return Status(
            xrayReady = executable(File(bin, p.binName(XRAY))),
            tun2socksReady = executable(File(bin, p.binName(TUN2SOCKS))),
            geositeReady = File(bin, "geosite.dat").exists(),
            hysteriaReady = executable(File(bin, p.binName(HYSTERIA))),
            singboxReady = executable(File(bin, p.binName(SINGBOX))),
            awgReady = if (p.isWindows) {
                executable(File(bin, p.binName(AWG_SERVICE))) &&
                    executable(File(bin, p.binName(AWG)))
            } else {
                executable(File(bin, p.binName(AWG_GO))) &&
                    executable(File(bin, p.binName(AWG)))
            },
            wintunReady = !p.isWindows || File(bin, "wintun.dll").exists(),
            openVpnReady = p.isWindows && openVpnExecutable().exists(),
        )
    }

    /** Портативный openvpn.exe, извлечённый из MSI (только Windows). */
    fun openVpnExecutable(): File =
        File(AppDirs.binDir(), "openvpn/bin/openvpn${p.exeSuffix}")

    /** wintun.dll — общий драйвер TUN для tun2socks/openvpn/amneziawg. */
    fun wintunFile(): File = File(AppDirs.binDir(), "wintun.dll")

    private fun executable(file: File) = file.exists() && file.canExecute()

    private fun archSuffix(): String {
        val a = System.getProperty("os.arch") ?: "amd64"
        return when {
            a.contains("aarch64") || a.contains("arm64") -> "arm64-v8a"
            a.contains("x86_64") || a.contains("amd64") -> "64"
            else -> throw IllegalStateException("Unsupported CPU: $a")
        }
    }

    /** Короткое имя архитектуры для апстримов (amd64/arm64). */
    private fun upstreamArch(): String =
        if (archSuffix() == "arm64-v8a") "arm64" else "amd64"

    /**
     * Downloads and unpacks the missing pieces. Called from a background
     * dispatcher; [progress] receives human-readable steps.
     */
    fun downloadAll(
        needXray: Boolean = true,
        needTun2socks: Boolean = true,
        needGeosite: Boolean = false,
        needAwg: Boolean = true,
        needOpenVpn: Boolean = true,
        needHysteria: Boolean = true,
        needSingbox: Boolean = true,
        progress: (String) -> Unit = {},
    ) {
        val bin = AppDirs.binDir()
        bin.mkdirs()
        val arch = archSuffix()
        val isWin = p.isWindows
        if (needHysteria && !status().hysteriaReady) {
            progress("Загрузка Hysteria2…")
            // Ассеты — сырые бинарники: hysteria-windows-amd64.exe (без zip),
            // hysteria-linux-amd64. Windows-версию нельзя качать сразу в целевой
            // файл: downloadTo пишет через .tmp, поэтому качаем и переименовываем.
            val assetArch = upstreamArch()
            val asset = if (isWin) {
                "hysteria-windows-$assetArch.exe"
            } else {
                "hysteria-linux-$assetArch"
            }
            val tmp = downloadTo(
                "https://github.com/HyNetworks/hysteria/releases/download/app/v2.14.0/$asset",
                File(bin, "hysteria.tmp"),
                sha256 = HYSTERIA_SHA256["${if (isWin) "windows" else "linux"}-$assetArch"],
            )
            val out = File(bin, p.binName(HYSTERIA))
            if (!tmp.renameTo(out)) out.writeBytes(tmp.readBytes())
            out.setExecutable(true)
        }
        if (needSingbox && !status().singboxReady) {
            progress("Загрузка sing-box…")
            val assetArch = upstreamArch()
            val asset = if (isWin) {
                "sing-box-$SINGBOX_VERSION-windows-$assetArch.zip"
            } else {
                "sing-box-$SINGBOX_VERSION-linux-$assetArch.tar.gz"
            }
            val tmp = File(bin, "singbox.tmp")
            val downloaded = downloadTo(
                "https://github.com/SagerNet/sing-box/releases/download/v$SINGBOX_VERSION/${asset}",
                tmp,
                sha256 = SINGBOX_SHA256["${if (isWin) "windows" else "linux"}-$assetArch"],
            )
            progress("Распаковка sing-box…")
            val out = File(bin, p.binName(SINGBOX))
            if (isWin) {
                ZipFile(downloaded).use { zf ->
                    zf.entries().asSequence().firstOrNull { it.name.endsWith("sing-box.exe") }?.let { e ->
                        zf.getInputStream(e).use { input -> out.outputStream().use { input.copyTo(it) } }
                    }
                }
            } else {
                // tar.gz
                val tar = File(bin, "singbox.tar.gz")
                downloaded.renameTo(tar)
                // use tar command
                val extractDir = File(bin, "singbox-extract")
                extractDir.mkdirs()

                // Zip-slip protection: list tar entries first and reject any
                // that escape the extraction directory (.. or absolute paths).
                val listProc = ProcessBuilder("tar", "-tzf", tar.absolutePath)
                    .directory(extractDir)
                    .start()
                val entries = listProc.inputStream.bufferedReader().readLines()
                listProc.waitFor()
                if (listProc.exitValue() != 0 ||
                    entries.any { it.contains("..") || it.startsWith("/") || it.startsWith("\\") }) {
                    extractDir.deleteRecursively()
                    tar.delete()
                    throw RuntimeException("sing-box tarball содержит небезопасные пути")
                }

                ProcessBuilder("tar", "-xzf", tar.absolutePath, "-C", extractDir.absolutePath).start().waitFor()
                val found = extractDir.walkTopDown().firstOrNull { it.name == "sing-box" && it.isFile && it.canonicalPath.startsWith(extractDir.canonicalPath) }
                if (found != null) {
                    out.writeBytes(found.readBytes())
                    out.setExecutable(true)
                }
                extractDir.deleteRecursively()
                tar.delete()
            }
            downloaded.delete()
            out.setExecutable(true)
        }
        if (needXray && !status().xrayReady) {
            progress("Загрузка Xray-core…")
            // Windows-сборка называется Xray-windows-64.zip и содержит xray.exe.
            val zipName = if (isWin) "Xray-windows-$arch.zip" else "Xray-linux-$arch.zip"
            val entryName = if (isWin) "xray.exe" else "xray"
            val zip = downloadTo(
                "https://github.com/XTLS/Xray-core/releases/download/$XRAY_VERSION/$zipName",
                File(bin, "xray.zip"),
                sha256 = XRAY_ZIP_SHA256[zipName.removePrefix("Xray-").removeSuffix(".zip")],
            )
            progress("Распаковка Xray…")
            ZipFile(zip).use { zf ->
                zf.getEntry(entryName)?.let { entry ->
                    zf.getInputStream(entry).use { input ->
                        val out = File(bin, p.binName(XRAY))
                        val tmp = File(bin, "${p.binName(XRAY)}.tmp")
                        tmp.outputStream().use { input.copyTo(it) }
                        if (!tmp.renameTo(out)) out.writeBytes(tmp.readBytes())
                        out.setExecutable(true)
                    }
                }
            }
            zip.delete()
        }
        if (needTun2socks && !status().tun2socksReady && p.supportsTun) {
            progress("Загрузка tun2socks…")
            // xjasonlyu/tun2socks ships a zip with the binary inside
            // (the old .gz asset is gone since v2.6+ — downloading it 404s).
            val t2sArch = if (arch == "64") "amd64" else "arm64"
            if (isWin) {
                val entry = "tun2socks-windows-$t2sArch.exe"
                val zip = downloadTo(
                    "https://github.com/xjasonlyu/tun2socks/releases/download/$TUN2SOCKS_VERSION/" +
                        "tun2socks-windows-$t2sArch.zip",
                    File(bin, "tun2socks.zip"),
                    sha256 = TUN2SOCKS_ZIP_SHA256["windows-$t2sArch"],
                )
                progress("Распаковка tun2socks…")
                var extracted = false
                ZipFile(zip).use { zf ->
                    zf.getEntry(entry)?.let { entry2 ->
                        zf.getInputStream(entry2).use { input ->
                            val out = File(bin, p.binName(TUN2SOCKS))
                            val tmp = File(bin, "${p.binName(TUN2SOCKS)}.tmp")
                            tmp.outputStream().use { input.copyTo(it) }
                            if (!tmp.renameTo(out)) out.writeBytes(tmp.readBytes())
                            out.setExecutable(true)
                            extracted = true
                        }
                    }
                }
                zip.delete()
                if (!extracted) {
                    throw RuntimeException("В архиве tun2socks нет бинарника $entry")
                }
                // wintun.dll нужен tun2socks в той же папке; он входит в MSI
                // AmneziaWG (ниже/уже распакован). Если dll ещё нет — качаем MSI.
                if (!wintunFile().exists()) {
                    progress("Распаковка wintun.dll (из MSI AmneziaWG)…")
                    extractAmneziaWgMsi(bin)
                }
            } else {
                val zip = downloadTo(
                    "https://github.com/xjasonlyu/tun2socks/releases/download/$TUN2SOCKS_VERSION/tun2socks-linux-$t2sArch.zip",
                    File(bin, "tun2socks.zip"),
                    sha256 = TUN2SOCKS_ZIP_SHA256["linux-$t2sArch"],
                )
                progress("Распаковка tun2socks…")
                var extracted = false
                ZipFile(zip).use { zf ->
                    zf.getEntry("tun2socks-linux-$t2sArch")?.let { entry ->
                        zf.getInputStream(entry).use { input ->
                            val out = File(bin, TUN2SOCKS)
                            val tmp = File(bin, "$TUN2SOCKS.tmp")
                            tmp.outputStream().use { input.copyTo(it) }
                            if (!tmp.renameTo(out)) out.writeBytes(tmp.readBytes())
                            out.setExecutable(true)
                            extracted = true
                        }
                    }
                }
                if (!extracted) {
                    throw RuntimeException("В архиве tun2socks нет бинарника tun2socks-linux-$t2sArch")
                }
                zip.delete()
            }
        }
        if (isWin) {
            // Windows: WireGuard/AWG — через amneziawg.exe (tunnel service),
            // wintun.dll — общий для всех движков, OpenVPN — портативный из MSI.
            if ((needAwg && !status().awgReady) || !wintunFile().exists()) {
                progress("Распаковка AmneziaWG (WireGuard/AmneziaWG + wintun)…")
                extractAmneziaWgMsi(bin)
            }
            if (needOpenVpn && !status().openVpnReady) {
                progress("Распаковка OpenVPN…")
                extractOpenVpnMsi(bin)
            }
        }
        if (!isWin && needAwg && !executable(File(bin, AWG_GO)) && p.supportsDaemons) {
            progress("Загрузка amneziawg-go…")
            val goArch = if (arch == "64") "amd64" else "arm64"
            val dst = File(bin, AWG_GO)
            val tmp = File(bin, "$AWG_GO.tmp")
            downloadTo(
                "$AWG_GO_RELEASE/amneziawg-go-linux-$goArch", tmp,
                sha256 = AWG_GO_SHA256[goArch],
            )
            if (!tmp.renameTo(dst)) dst.writeBytes(tmp.readBytes())
            dst.setExecutable(true)
        }
        if (!isWin && needAwg && !executable(File(bin, AWG))) {
            progress("Загрузка утилиты awg…")
            val zip = downloadTo(
                AWG_TOOLS_ZIP, File(bin, "amneziawg-tools.zip"),
                sha256 = AWG_TOOLS_ZIP_SHA256,
            )
            var extracted = false
            ZipFile(zip).use { zf ->
                zf.getEntry("ubuntu-22.04-amneziawg-tools/awg")?.let { entry ->
                    zf.getInputStream(entry).use { input ->
                        val dst = File(bin, AWG)
                        val tmp = File(bin, "$AWG.tmp")
                        tmp.outputStream().use { input.copyTo(it) }
                        if (!tmp.renameTo(dst)) dst.writeBytes(tmp.readBytes())
                        dst.setExecutable(true)
                        extracted = true
                    }
                }
            }
            zip.delete()
            if (!extracted) throw RuntimeException("В архиве amneziawg-tools нет утилиты awg")
        }
        if (needGeosite && !status().geositeReady) {
            progress("Загрузка базы рекламных доменов…")
            val dst = File(bin, "geosite.dat")
            val tmp = File(bin, "geosite.dat.tmp")
            downloadTo(
                "https://github.com/v2fly/domain-list-community/releases/download/$GEOSITE_VERSION/dlc.dat",
                tmp,
                sha256 = GEOSITE_SHA256,
            )
            if (!tmp.renameTo(dst)) dst.writeBytes(tmp.readBytes())
        }
        progress("Готово")
    }

    /**
     * `msiexec /a <msi> /qn TARGETDIR=<dir>` — administrative install point:
     * распаковывает MSI в каталог без установки. Так достаются портативные
     * amneziawg.exe/awg.exe/wintun.dll и openvpn.exe с его DLL.
     */
    private fun extractMsi(msi: File, target: File) {
        target.mkdirs()
        val proc = ProcessBuilder(
            "msiexec", "/a", msi.absolutePath, "/qn", "TARGETDIR=${target.absolutePath}",
        ).apply { redirectErrorStream(true) }.start()
        val out = proc.inputStream.readBytes().toString(Charsets.UTF_8).trim()
        val code = proc.waitFor()
        if (code != 0) {
            throw RuntimeException(
                "Не удалось распаковать ${msi.name} (msiexec /a exit $code): ${out.take(200)}",
            )
        }
    }

    /** Скачивает и распаковывает MSI AmneziaWG → amneziawg.exe, awg.exe, wintun.dll. */
    private fun extractAmneziaWgMsi(bin: File) {
        val arch = upstreamArch()
        val msi = downloadTo(
            "$AWG_WIN_RELEASE/amneziawg-$arch-3.1.0.msi",
            File(bin, "amneziawg.msi"),
            sha256 = AWG_WIN_MSI_SHA256[arch],
        )
        val extract = File(bin, ".msi-awg")
        extract.deleteRecursively()
        try {
            extractMsi(msi, extract)
            val src = File(extract, "AmneziaWG")
            val awgExe = File(src, "${AWG_SERVICE}.exe")
            val awgUtil = File(src, "${AWG}.exe")
            val wintun = File(src, "wintun.dll")
            if (!awgExe.exists() || !awgUtil.exists() || !wintun.exists()) {
                throw RuntimeException("В MSI AmneziaWG нет ожидаемых файлов (amneziawg/awg/wintun)")
            }
            listOf(awgExe to File(bin, "${AWG_SERVICE}.exe"), awgUtil to File(bin, "${AWG}.exe"))
                .forEach { (from, to) ->
                    from.copyTo(to, overwrite = true)
                    to.setExecutable(true)
                }
            wintun.copyTo(wintunFile(), overwrite = true)
        } finally {
            msi.delete()
            extract.deleteRecursively()
        }
    }

    /** Скачивает и распаковывает MSI OpenVPN → bin/openvpn (портативный). */
    private fun extractOpenVpnMsi(bin: File) {
        val arch = upstreamArch()
        val msi = downloadTo(
            OPENVPN_MSI_URL.format(arch),
            File(bin, "openvpn.msi"),
            sha256 = OPENVPN_MSI_SHA256[arch],
        )
        val extract = File(bin, ".msi-openvpn")
        extract.deleteRecursively()
        try {
            extractMsi(msi, extract)
            val src = File(extract, "OpenVPN")
            val exe = File(src, "bin/openvpn${p.exeSuffix}")
            if (!exe.exists()) {
                throw RuntimeException("В MSI OpenVPN нет bin/openvpn.exe")
            }
            val dst = File(bin, "openvpn")
            dst.deleteRecursively()
            // bin/ (openvpn.exe + OpenSSL DLL) и ssl/modules (legacy.dll) —
            // всё необходимое; easy-rsa и gui не нужны.
            listOf("bin", "ssl").forEach { sub ->
                val from = File(src, sub)
                if (from.exists()) from.copyRecursively(File(dst, sub), overwrite = true)
            }
            exe.setExecutable(true)
        } finally {
            msi.delete()
            extract.deleteRecursively()
        }
    }

    private fun downloadTo(url: String, dst: File, sha256: String? = null): File {
        // Executables are fetched over the network: HTTPS only, a size cap,
        // and a temp file that replaces the destination atomically after the
        // size/checksum checks pass — a partial download must never look
        // like a ready binary.
        require(url.startsWith("https://", ignoreCase = true)) {
            "Refusing non-HTTPS download: $url"
        }
        dst.parentFile?.mkdirs()
        val tmp = File(dst.parentFile, "${dst.name}.part-${System.nanoTime()}")
        val conn = (URL(url).openConnection() as java.net.HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 60_000
            instanceFollowRedirects = true
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw RuntimeException("Не удалось скачать $url: HTTP $code")
            }
            if (!conn.url.protocol.equals("https", ignoreCase = true)) {
                throw RuntimeException("Redirect downgraded download to ${conn.url.protocol}: $url")
            }
            if (conn.contentLengthLong > MAX_DOWNLOAD_BYTES) {
                throw RuntimeException("Загрузка слишком велика: $url")
            }
            var total = 0L
            conn.inputStream.use { input ->
                tmp.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        total += n
                        if (total > MAX_DOWNLOAD_BYTES) {
                            throw RuntimeException("Загрузка слишком велика: $url")
                        }
                        output.write(buf, 0, n)
                    }
                }
            }
            if (total == 0L) throw RuntimeException("Пустой файл загрузки: $url")
            if (sha256 != null && !sha256Hex(tmp).equals(sha256, ignoreCase = true)) {
                throw RuntimeException("Контрольная сумма загрузки не совпала: $url")
            }
            try {
                java.nio.file.Files.move(
                    tmp.toPath(), dst.toPath(),
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
                java.nio.file.Files.move(
                    tmp.toPath(), dst.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                )
            }
            return dst
        } catch (e: RuntimeException) {
            tmp.delete()
            throw e
        } catch (t: Throwable) {
            tmp.delete()
            throw RuntimeException("Не удалось скачать $url: ${t.message}", t)
        } finally {
            conn.disconnect()
        }
    }

    /** SHA-256 hex of [file] (internal for tests). */
    internal fun sha256Hex(file: File): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
