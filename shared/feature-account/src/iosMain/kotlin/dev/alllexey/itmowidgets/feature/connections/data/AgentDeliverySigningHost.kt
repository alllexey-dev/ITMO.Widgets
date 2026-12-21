package dev.alllexey.itmowidgets.feature.connections.data

import platform.Foundation.NSData

/** Swift owns a single in-memory P-256 signing key for one pairing, not a platform-wide singleton. */
interface AgentDeliverySigningHost {
    fun deliveryPublicKeySpki(): NSData

    fun signDelivery(message: NSData): NSData?

    fun storeDeliverySigner(destination: AgentDeliveryKeySink)
}

/** Only Kotlin's local pin adapter can create or read this one-shot destination. Swift can only write to it. */
class AgentDeliveryKeySink internal constructor() {
    internal var stored: ByteArray? = null
        private set

    fun accept(record: NSData) {
        check(stored == null)
        stored = record.toByteArray()
    }
}

interface AgentDeliverySignersHost {
    fun createDeliverySigner(): AgentDeliverySigningHost

    fun restoreDeliverySigner(record: NSData): AgentDeliverySigningHost?
}

internal class IosAgentDeliverySigners(private val host: AgentDeliverySignersHost) : AgentDeliverySigners {
    override fun create() = IosAgentDeliverySigner(host.createDeliverySigner())

    override fun restore(encoded: ByteArray, expectedSpki: ByteArray): AgentDeliverySigner {
        val restored = IosAgentDeliverySigner(checkNotNull(host.restoreDeliverySigner(encoded.toNSData())))
        require(restored.publicKeySpki.contentEquals(expectedSpki))
        return restored
    }
}

internal class IosAgentDeliverySigner(private val host: AgentDeliverySigningHost) : StorableAgentDeliverySigner {
    override val publicKeySpki: ByteArray get() = host.deliveryPublicKeySpki().toByteArray()

    override fun forSecureStore(): ByteArray =
        checkNotNull(AgentDeliveryKeySink().also(host::storeDeliverySigner).stored)

    override fun sign(message: ByteArray): ByteArray =
        checkNotNull(host.signDelivery(message.toNSData())) { "Could not sign delivery" }.toByteArray()
}
