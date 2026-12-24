package com.example.fitnessgo.gateway

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class GatewayBasicsTest {

    @Test
    fun `sha256 matches known test vectors`() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Hashing.sha256("abc".toByteArray(Charsets.UTF_8))
        )
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            Hashing.sha256(ByteArray(0))
        )
    }

    @Test
    fun `sha256 of a file matches sha256 of its bytes`() {
        val file = File.createTempFile("fitnessgo-hash", ".bin")
        try {
            val bytes = ByteArray(200_000) { (it * 31).toByte() }
            file.writeBytes(bytes)
            assertEquals(Hashing.sha256(bytes), Hashing.sha256(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun `repository names are normalized and unsafe input is rejected`() {
        assertEquals("yuhonas/free-exercise-db", GatewayConfig.normalizeRepo(" yuhonas/free-exercise-db/ "))
        assertNotNull(GatewayConfig.normalizeRepo("owner/repo.name_1-x"))
        assertNull(GatewayConfig.normalizeRepo("only-owner"))
        assertNull(GatewayConfig.normalizeRepo("owner/.."))
        assertNull(GatewayConfig.normalizeRepo("owner/name/extra"))
        assertNull(GatewayConfig.normalizeRepo("owner/name?x=y"))
        assertNull(GatewayConfig.normalizeRepo("https://github.com/owner/name"))
        assertNull(GatewayConfig.normalizeRepo("own er/name"))
    }
}
