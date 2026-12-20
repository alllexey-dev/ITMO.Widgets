package dev.alllexey.itmowidgets.feature.connections.data

import com.google.crypto.tink.HybridDecrypt
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.hybrid.HpkePublicKey
import dev.alllexey.itmowidgets.core.testing.InMemorySecureStore
import dev.alllexey.itmowidgets.feature.connections.domain.ClientItmoSession
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.uuid.Uuid
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class JcaAgentDeliverySignerTest {
    @Test
    fun aRestoredSenderStillSignsForThePublicKeyFromTheQr() {
        val store = InMemorySecureStore()
        val encoding = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val original = JcaAgentDeliverySigner.create()
        val public = original.publicKeySpki
        store.write("synthetic", encoding.encode(original.forSecureStore()))
        val bytes = encoding.decode(checkNotNull(InMemorySecureStore(store.values).read("synthetic")))
        val restored = JcaAgentDeliverySigner.restore(bytes, public)
        val message = Uuid.random().toByteArray()
        val signature = restored.sign(message)
        assertTrue(Signature.getInstance("SHA256withECDSA").run {
            initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(public)))
            update(message)
            verify(signature)
        })
        assertFailsWith<IllegalArgumentException> {
            JcaAgentDeliverySigner.restore(bytes, JcaAgentDeliverySigner().publicKeySpki)
        }
        assertFailsWith<GeneralSecurityException> { JcaAgentDeliverySigner.restore(ByteArray(0), public) }
    }

    @Test
    fun theRecipientOpensTheOfferAndVerifiesItWithOnlyThePairedPublicKey() {
        val sealer = AgentDeliverySealer(TinkHpkeSender(), JcaAgentDeliverySigner())
        val recipient = KeysetHandle.generateNew(TinkHpkeSender.PARAMETERS, RegistryConfiguration.get())
        val public = recipient.publicKeysetHandle.primary.key as HpkePublicKey
        val connection = Uuid.random()
        val pairing = Uuid.random()
        val now = Instant.parse("2026-10-12T10:00:00Z")
        val offer = sealer.seal(
            connection, pairing, public.publicKeyBytes.toByteArray(), Uuid.random(), 0, now, 100001, now,
            "phone", "active", ClientItmoSession(100001, "fresh", now + 30.days, "synthetic", now + 20.days),
        )

        val encoding = Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT)
        val info = "itmo-widgets agent delivery v1\u0000$connection\u0000$pairing".encodeToByteArray()
        val opened = recipient.getPrimitive(RegistryConfiguration.get(), HybridDecrypt::class.java)
            .decrypt(encoding.decode(offer.sealedBlob), info)
        val envelope = Json.parseToJsonElement(opened.decodeToString()).jsonObject
        val payload = encoding.decode(envelope.getValue("payload").jsonPrimitive.content)
        val signature = encoding.decode(envelope.getValue("signature").jsonPrimitive.content)
        val message = info + byteArrayOf(0) + payload
        fun verifies(spki: ByteArray, bytes: ByteArray): Boolean = Signature.getInstance("SHA256withECDSA").run {
            initVerify(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki)))
            update(bytes)
            verify(signature)
        }

        val sender = encoding.decode(sealer.deliverySender)
        assertTrue(verifies(sender, message))
        assertFalse(verifies(sender, payload))
        assertFalse(verifies(JcaAgentDeliverySigner().publicKeySpki, message))
    }
}
