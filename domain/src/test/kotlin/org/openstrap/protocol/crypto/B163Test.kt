package org.openstrap.protocol.crypto

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger

class B163Test {
    @Test
    fun generatorIsOnCurveAndHasOrderN() {
        assertTrue(B163.isOnCurve(B163.G))
        assertTrue(B163.multiply(B163.N, B163.G).isInfinity)
    }

    @Test
    fun fieldInverse() {
        val a = BigInteger("123456789abcdef0123456789abcdef01234567", 16)
        assertEquals(BigInteger.ONE, B163.mul(a, B163.inv(a)))
    }

    @Test
    fun ecdhIsSymmetricAndUsesLittleEndian() {
        val a = B163.generateKeyPair()
        val b = B163.generateKeyPair()
        assertEquals(48, a.publicKey.size)
        val s1 = B163.sharedSecret(a.privateKey, b.publicKey)
        val s2 = B163.sharedSecret(b.privateKey, a.publicKey)
        assertArrayEquals(s1, s2)
        assertEquals(24, s1.size)

        // Generator encoded little-endian: Gx's lowest byte (0x36) comes first.
        val g = B163.encodePoint(B163.G)
        assertEquals(0x36.toByte(), g[0])
        assertEquals(0x00.toByte(), g[23])
    }

    @Test
    fun aPeerPointOutsideTheOrderNSubgroupIsRejected() {
        // (0, sqrt(b)) has order 2: on the curve, but an odd private key would turn it into a shared X of zero.
        val orderTwo = B163.Point(BigInteger.ZERO, BigInteger("2c25b85badf8927593d21c366da89c03969f34da5", 16))
        assertTrue(B163.isOnCurve(orderTwo))
        assertThrows(IllegalArgumentException::class.java) { B163.decodePoint(B163.encodePoint(orderTwo)) }
        assertThrows(IllegalArgumentException::class.java) { B163.sharedSecret(BigInteger.ONE, B163.encodePoint(orderTwo)) }
    }
}
