import CryptoKit
import Foundation
@testable import ITMOWidgets
import Shared
import XCTest

final class AgentDeliverySignerTests: XCTestCase {
    func testOneSenderPerPairingAndDerAcrossTheHostBoundary() throws {
        let factory = CryptoKitAgentDeliverySigners()
        let host = factory.createDeliverySigner()
        let message = Data((0...255).map { UInt8($0) })
        let sender = try P256.Signing.PublicKey(derRepresentation: host.deliveryPublicKeySpki())
        let bytes = try XCTUnwrap(host.signDelivery(message: message))
        let signature = try P256.Signing.ECDSASignature(derRepresentation: bytes)

        XCTAssertTrue(sender.isValidSignature(signature, for: message))
        XCTAssertFalse(sender.isValidSignature(signature, for: message + Data([0])))
        let other = factory.createDeliverySigner()
        let otherSender = try P256.Signing.PublicKey(derRepresentation: other.deliveryPublicKeySpki())
        XCTAssertFalse(otherSender.isValidSignature(signature, for: message))
    }

    func testRestoredSenderMatchesTheOriginalPairing() throws {
        let original = P256.Signing.PrivateKey()
        let factory = CryptoKitAgentDeliverySigners()
        let restored = try XCTUnwrap(factory.restoreDeliverySigner(record: original.rawRepresentation))
        let message = Data("synthetic offer".utf8)
        let bytes = try XCTUnwrap(restored.signDelivery(message: message))
        let signature = try P256.Signing.ECDSASignature(derRepresentation: bytes)

        XCTAssertTrue(restored.deliveryPublicKeySpki() == original.publicKey.derRepresentation)
        XCTAssertTrue(original.publicKey.isValidSignature(signature, for: message))
        XCTAssertNil(factory.restoreDeliverySigner(record: Data()))
    }
}
