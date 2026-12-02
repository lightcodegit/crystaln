package com.crystaln.vpn.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProfileStoreCryptoTest {

    @Test
    fun plaintextIsNotEncrypted() {
        assertFalse(ProfileStoreCrypto.isEncrypted("""{"profiles":[]}"""))
    }

    @Test
    fun corruptPlaintextIsNotEncrypted() {
        assertFalse(ProfileStoreCrypto.isEncrypted("not a json object"))
    }

    @Test
    fun shortBase64IsNotEncrypted() {
        assertFalse(ProfileStoreCrypto.isEncrypted("QUJD"))
    }

    @Test
    fun base64BlobIsEncrypted() {
        val blob = android.util.Base64.encodeToString(ByteArray(32), android.util.Base64.NO_WRAP)
        assertTrue(ProfileStoreCrypto.isEncrypted(blob))
    }
}
