package dev.alllexey.itmowidgets.feature.connections.data

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec

/** One sender for one pairing. Only the local SecureStore record carries PKCS#8. */
internal class JcaAgentDeliverySigner private constructor(private val key: KeyPair) : StorableAgentDeliverySigner {
    constructor() : this(
        KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair(),
    )

    override val publicKeySpki: ByteArray get() = key.public.encoded

    override fun forSecureStore(): ByteArray = key.private.encoded

    override fun sign(message: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
        initSign(key.private)
        update(message)
        sign()
    }

    companion object : AgentDeliverySigners {
        override fun create() = JcaAgentDeliverySigner()

        override fun restore(encoded: ByteArray, expectedSpki: ByteArray): AgentDeliverySigner {
            val factory = KeyFactory.getInstance("EC")
            val public = factory.generatePublic(X509EncodedKeySpec(expectedSpki))
            val signer = JcaAgentDeliverySigner(KeyPair(public, factory.generatePrivate(PKCS8EncodedKeySpec(encoded))))
            // JCA imports the halves separately. Check they belong to the same pair before using the signer.
            val check = "itmo-widgets local sender check v1".encodeToByteArray()
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(public)
            verifier.update(check)
            require(verifier.verify(signer.sign(check)))
            return signer
        }
    }
}
