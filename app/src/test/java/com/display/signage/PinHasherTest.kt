package com.display.signage

import com.display.signage.domain.PinHasher
import com.display.signage.domain.SessionTokenStore
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {

    @Test
    fun hashesPinWithUniqueSaltAndVerifiesCorrectly() {
        val first = PinHasher.hashPin("1234")
        val second = PinHasher.hashPin("1234")

        assertNotEquals(first.salt, second.salt)
        assertNotEquals(first.hash, second.hash)
        assertTrue(PinHasher.verifyPin("1234", first.salt, first.hash))
        assertFalse(PinHasher.verifyPin("1235", first.salt, first.hash))
        assertFalse(PinHasher.verifyPin("", first.salt, first.hash))
    }

    @Test
    fun validatesPinFormatBounds() {
        assertFalse(PinHasher.isValidPinFormat("123"))
        assertTrue(PinHasher.isValidPinFormat("1234"))
        assertTrue(PinHasher.isValidPinFormat("12345678"))
        assertFalse(PinHasher.isValidPinFormat("123456789"))
        assertFalse(PinHasher.isValidPinFormat("12ab"))
    }

    @Test
    fun sessionTokensExpireAndRevokeCleanly() {
        var clock = 1_000L
        val store = SessionTokenStore(ttlMs = 500L, nowProvider = { clock })

        val token = store.issueToken()
        assertTrue(store.isValid(token))

        clock = 1_600L
        assertFalse(store.isValid(token))

        val fresh = store.issueToken()
        assertTrue(store.isValid(fresh))
        store.revokeAll()
        assertFalse(store.isValid(fresh))
    }
}
