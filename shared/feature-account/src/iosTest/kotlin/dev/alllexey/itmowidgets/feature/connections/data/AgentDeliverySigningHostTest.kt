package dev.alllexey.itmowidgets.feature.connections.data

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import platform.Foundation.NSData

class AgentDeliverySigningHostTest {
    @Test
    fun bytesCrossTheSwiftBoundaryUnchangedAndARefusalStopsSigning() {
        val spki = ByteArray(91) { it.toByte() }
        val input = ByteArray(511) { it.toByte() }
        val output = ByteArray(71) { (255 - it).toByte() }
        val host = object : AgentDeliverySigningHost {
            override fun deliveryPublicKeySpki(): NSData = spki.toNSData()

            override fun signDelivery(message: NSData): NSData? =
                if (message.toByteArray().contentEquals(input)) output.toNSData() else null

            override fun storeDeliverySigner(destination: AgentDeliveryKeySink) = destination.accept(input.toNSData())
        }
        val factory = IosAgentDeliverySigners(object : AgentDeliverySignersHost {
            override fun createDeliverySigner() = host

            override fun restoreDeliverySigner(record: NSData) = host.takeIf { record.toByteArray().contentEquals(input) }
        })
        val record = factory.create().forSecureStore()
        val signer = factory.restore(record, spki)
        assertTrue(spki.contentEquals(signer.publicKeySpki))
        assertTrue(output.contentEquals(signer.sign(input)))
        assertFailsWith<IllegalStateException> { signer.sign(ByteArray(0)) }
        assertFailsWith<IllegalStateException> { factory.restore(ByteArray(0), spki) }
        assertFailsWith<IllegalArgumentException> { factory.restore(record, ByteArray(91)) }
    }
}
