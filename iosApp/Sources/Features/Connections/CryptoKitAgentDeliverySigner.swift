import CryptoKit
import Foundation
import Shared

final class CryptoKitAgentDeliverySigners: NSObject, AgentDeliverySignersHost {
    func createDeliverySigner() -> any AgentDeliverySigningHost {
        CryptoKitAgentDeliverySigner()
    }

    func restoreDeliverySigner(record: Data) -> (any AgentDeliverySigningHost)? {
        guard let key = try? P256.Signing.PrivateKey(rawRepresentation: record) else { return nil }
        return CryptoKitAgentDeliverySigner(key: key)
    }
}

/// One sender per pairing. Only the local pin store receives the private representation.
final class CryptoKitAgentDeliverySigner: NSObject, AgentDeliverySigningHost {
    private let key: P256.Signing.PrivateKey

    fileprivate init(key: P256.Signing.PrivateKey = P256.Signing.PrivateKey()) {
        self.key = key
    }

    func deliveryPublicKeySpki() -> Data {
        key.publicKey.derRepresentation
    }

    func signDelivery(message: Data) -> Data? {
        try? key.signature(for: message).derRepresentation
    }

    func storeDeliverySigner(destination: AgentDeliveryKeySink) {
        destination.accept(record: key.rawRepresentation)
    }
}
