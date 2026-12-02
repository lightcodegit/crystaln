package com.crystaln.vpn.desktop.net

import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.attribute.PosixFilePermission

/**
 * Writes files that may contain credentials with restrictive permissions.
 * On POSIX systems the file is created as 0600; on other systems we fall back
 * to best-effort flags and rely on OS ACLs.
 *
 * Writes a sibling temp file, applies permissions *before* rename, then moves
 * atomically when possible. No non-atomic fallback `writeText` on target.
 */
internal object SecureFiles {
    fun writeText(file: File, text: String) {
        val parent = file.parentFile ?: File(".")
        parent.mkdirs()
        val tmp = File.createTempFile(file.name, ".tmp", parent)
        try {
            tmp.writeText(text)
            applyOwnerOnly(tmp)
            try {
                Files.move(
                    tmp.toPath(),
                    file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE,
                )
            } catch (_: Throwable) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            applyOwnerOnly(file)
        } finally {
            tmp.delete()
        }
    }

    private fun applyOwnerOnly(file: File) {
        try {
            Files.setPosixFilePermissions(
                file.toPath(),
                setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
            )
        } catch (_: Throwable) {
            // Windows / non-POSIX FS: best effort.
            file.setReadable(false, false)
            file.setWritable(false, false)
            file.setReadable(true, true) // restore owner read (prior bug left owner unable to read)
            file.setWritable(true, true)
        }
    }
}
