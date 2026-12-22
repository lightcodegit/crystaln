package com.crystaln.vpn.desktop.net

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Integrity pinning for downloaded cores relies on this digest being right. */
class BinariesShaTest {

    @Test
    fun sha256MatchesKnownVectors() {
        val abc = File.createTempFile("crystaln-sha", ".bin").apply { writeBytes("abc".toByteArray()) }
        val empty = File.createTempFile("crystaln-sha-empty", ".bin")
        try {
            assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                Binaries.sha256Hex(abc),
            )
            assertEquals(
                "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
                Binaries.sha256Hex(empty),
            )
        } finally {
            abc.delete()
            empty.delete()
        }
    }
}
