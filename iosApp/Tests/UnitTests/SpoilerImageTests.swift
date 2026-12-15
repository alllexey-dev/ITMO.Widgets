@testable import ITMOWidgets
import ImageIO
import Shared
import UIKit
import UniformTypeIdentifiers
import XCTest

/// The custom spoiler image's pipeline on synthetic pictures drawn in code (never a photo): decoding a picked file at
/// a reduced size with its orientation, the crop's geometry, the saved 420 x 420 rounded PNG, the App Group reader the
/// widget uses, and the entries and previews that carry it.
final class SpoilerImageTests: XCTestCase {
    private var directory: URL!

    override func setUpWithError() throws {
        directory = FileManager.default.temporaryDirectory.appendingPathComponent("spoiler-tests-\(UUID().uuidString)")
        try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
    }

    override func tearDownWithError() throws {
        try? FileManager.default.removeItem(at: directory)
    }

    // MARK: The file

    /// Swift reads the file the Kotlin repository writes.
    func testTheFileNameIsTheRepositorysAndHiddenFromTheSignOutCleaner() {
        XCTAssertEqual(QrSpoilerImage.fileName, IosCustomSpoilerRepository.companion.FILE_NAME)
        XCTAssertEqual(Int32(QrSpoilerImage.side), IosCustomSpoilerRepository.companion.SIDE)
        XCTAssertTrue(QrSpoilerImage.fileName.hasPrefix("."))
    }

    func testTheReaderTakesTheSavedImageFromTheContainer() throws {
        let png = try XCTUnwrap(SpoilerImageRenderer.png(of: picture(width: 600, height: 400), crop: SpoilerCrop()))
        try png.write(to: directory.appendingPathComponent(QrSpoilerImage.fileName))

        let image = try XCTUnwrap(QrSpoilerImage.read(fromContainer: directory))

        XCTAssertEqual(image.data, png)
        XCTAssertEqual(image.image.size, CGSize(width: 420, height: 420))
        XCTAssertNil(QrSpoilerImage.read(fromContainer: nil))
        XCTAssertNil(QrSpoilerImage.read(fromContainer: directory.appendingPathComponent("missing")))
    }

    func testTheReaderRefusesWhatIsNotASmallImage() throws {
        XCTAssertNil(QrSpoilerImage(data: Data()))
        XCTAssertNil(QrSpoilerImage(data: Data("not an image".utf8)))
        XCTAssertNil(QrSpoilerImage(data: Data(count: QrSpoilerImage.maxBytes + 1)))
        // Wider than the reader decodes: never ours, and the widget extension has little memory.
        XCTAssertNil(QrSpoilerImage(data: try encode(picture(width: 1100, height: 10), as: .png)))
    }

    // MARK: Decoding a picked photo

    /// A 48 MP photo is never decoded whole: its shorter side becomes about three times the saved image's.
    func testALargePhotoIsDecodedAtAReducedSize() {
        XCTAssertEqual(SpoilerDownsampling.maxPixelSize(width: 8064, height: 6048), 1680)
        XCTAssertEqual(SpoilerDownsampling.maxPixelSize(width: 6048, height: 8064), 1680)
        XCTAssertEqual(SpoilerDownsampling.maxPixelSize(width: 5000, height: 5000), 1260)
        // A panorama keeps enough height to crop, but never more than 4096 pixels across.
        XCTAssertEqual(SpoilerDownsampling.maxPixelSize(width: 12000, height: 1000), 4096)
        // A small picture stays as it is.
        XCTAssertEqual(SpoilerDownsampling.maxPixelSize(width: 300, height: 200), 300)
    }

    func testAJpegIsDecodedSmallerWithItsOrientation() throws {
        let file = directory.appendingPathComponent("photo.jpg")
        // EXIF orientation 6: the camera held upright, so the 3000 x 2000 pixels show as a 2000 x 3000 portrait.
        try encode(picture(width: 3000, height: 2000), as: .jpeg, orientation: 6).write(to: file)

        let image = try XCTUnwrap(SpoilerDownsampling.image(at: file))

        XCTAssertEqual(image.width, 1260)
        XCTAssertEqual(image.height, 1890)
    }

    func testOtherFormatsDecodeToo() throws {
        let types: [UTType] = [.png, .heic, .tiff, .gif]
        let encodable = Set((CGImageDestinationCopyTypeIdentifiers() as? [String]) ?? [])
        for type in types where encodable.contains(type.identifier) {
            let image = try XCTUnwrap(
                SpoilerDownsampling.image(from: try encode(picture(width: 800, height: 600), as: type)), type.identifier
            )
            XCTAssertEqual(image.width, 800, type.identifier)
        }
    }

    func testAFileThatIsNoImageFails() throws {
        let file = directory.appendingPathComponent("broken.heic")
        try Data("not a photo".utf8).write(to: file)

        XCTAssertNil(SpoilerDownsampling.image(at: file))
        XCTAssertNil(SpoilerDownsampling.image(at: directory.appendingPathComponent("missing.jpg")))
    }

    // MARK: The crop

    func testTheFirstCropIsTheCentredSquareOfTheShorterSide() {
        let rect = SpoilerCrop().rect(in: CGSize(width: 600, height: 400))
        XCTAssertEqual(rect, CGRect(x: 100, y: 0, width: 400, height: 400))
    }

    func testTheSquareNeverLeavesThePhoto() {
        let size = CGSize(width: 600, height: 400)
        let far = SpoilerCrop(zoom: 1, offset: CGSize(width: 3, height: 3)).clamped(to: size)
        XCTAssertEqual(far.offset, CGSize(width: 0.25, height: 0))
        XCTAssertEqual(far.rect(in: size), CGRect(x: 0, y: 0, width: 400, height: 400))

        let zoomed = SpoilerCrop(zoom: 2, offset: CGSize(width: -10, height: -10))
        XCTAssertEqual(zoomed.rect(in: size), CGRect(x: 400, y: 200, width: 200, height: 200))
    }

    func testTheZoomStaysBetweenTheWholeSideAndAQuarterOfTheSavedPixels() {
        let size = CGSize(width: 600, height: 400)
        XCTAssertEqual(SpoilerCrop(zoom: 0.2).clamped(to: size).zoom, 1)
        XCTAssertEqual(SpoilerCrop(zoom: 50).clamped(to: size).zoom, 400 / 105, accuracy: 0.0001)
        XCTAssertEqual(SpoilerCrop(zoom: 50).clamped(to: CGSize(width: 4000, height: 3000)).zoom, 5)
        // A picture smaller than the saved image does not zoom at all.
        XCTAssertEqual(SpoilerCrop(zoom: 3).clamped(to: CGSize(width: 90, height: 60)).zoom, 1)
    }

    func testATurnSwapsTheSidesAndStartsTheCropAgain() {
        let turned = SpoilerCrop(quarterTurns: 0, zoom: 2, offset: CGSize(width: 0.1, height: 0)).turned()
        XCTAssertEqual(turned, SpoilerCrop(quarterTurns: 1))
        XCTAssertEqual(turned.turnedSize(of: CGSize(width: 600, height: 400)), CGSize(width: 400, height: 600))
        XCTAssertEqual(turned.orientation, .right)
        XCTAssertEqual(turned.turned().turned().turned(), SpoilerCrop(quarterTurns: 0))
    }

    // MARK: The saved image

    func testTheSavedImageIsA420PngWithRoundedCorners() throws {
        let png = try XCTUnwrap(SpoilerImageRenderer.png(of: halves(), crop: SpoilerCrop()))
        let image = try XCTUnwrap(SpoilerDownsampling.image(from: png))

        XCTAssertEqual(png.prefix(8), Data([0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A]))
        XCTAssertEqual(image.width, 420)
        XCTAssertEqual(image.height, 420)
        XCTAssertEqual(try pixel(image, x: 0, y: 0).alpha, 0)
        XCTAssertEqual(try pixel(image, x: 419, y: 419).alpha, 0)
        // The left half of the picture is red, the right blue; the centred square keeps both.
        XCTAssertEqual(try pixel(image, x: 100, y: 210), RGBA(red: 255, green: 0, blue: 0, alpha: 255))
        XCTAssertEqual(try pixel(image, x: 320, y: 210), RGBA(red: 0, green: 0, blue: 255, alpha: 255))
    }

    func testTheSavedImageFollowsTheTurnAndTheMove() throws {
        // A turn clockwise brings the red left half to the top.
        let turned = try XCTUnwrap(SpoilerImageRenderer.png(of: halves(), crop: SpoilerCrop(quarterTurns: 1)))
        let image = try XCTUnwrap(SpoilerDownsampling.image(from: turned))
        XCTAssertEqual(try pixel(image, x: 210, y: 100).red, 255)
        XCTAssertEqual(try pixel(image, x: 210, y: 320).blue, 255)

        // Zoomed to the half's height and moved all the way right, the square shows only the red left half.
        let moved = try XCTUnwrap(
            SpoilerImageRenderer.png(of: halves(), crop: SpoilerCrop(zoom: 4 / 3, offset: CGSize(width: 1, height: 0)))
        )
        let left = try XCTUnwrap(SpoilerDownsampling.image(from: moved))
        XCTAssertEqual(try pixel(left, x: 20, y: 210), RGBA(red: 255, green: 0, blue: 0, alpha: 255))
        XCTAssertEqual(try pixel(left, x: 400, y: 210), RGBA(red: 255, green: 0, blue: 0, alpha: 255))
    }

    // MARK: Entries and previews

    func testSpoilerEntriesCarryTheImageOnlyWhileTheSpoilerIsOn() throws {
        let image = try XCTUnwrap(QrSpoilerImage(data: try XCTUnwrap(SpoilerImageRenderer.png(of: halves(), crop: SpoilerCrop()))))
        let session = SessionFile(isu: 123_456, demo: false, alertsAllowed: false)
        let now = Date(timeIntervalSince1970: 1_788_250_000)
        let on = QrPassSnapshot(generatedAt: now, expiresAt: now.addingTimeInterval(3600), demo: false, matrix: [[true]])

        let entries = QrWidgetTimeline.entries(now: now, session: session, pass: on, reveal: nil, spoilerImage: image)
        XCTAssertEqual(entries, [QrWidgetEntry(date: now, content: .spoiler, spoilerImage: image)])

        var off = on
        off.appearance.spoiler = false
        let plain = QrWidgetTimeline.entries(now: now, session: session, pass: off, reveal: nil, spoilerImage: image)
        XCTAssertNil(plain.first?.spoilerImage)
    }

    // MARK: Pictures

    private struct RGBA: Equatable {
        let red: UInt8, green: UInt8, blue: UInt8, alpha: UInt8
    }

    /// A `width` x `height` picture with a gradient, so a decoder has something to keep.
    private func picture(width: Int, height: Int) -> CGImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        return UIGraphicsImageRenderer(size: CGSize(width: width, height: height), format: format).image { context in
            UIColor.systemTeal.setFill()
            context.fill(CGRect(x: 0, y: 0, width: width, height: height))
            UIColor.systemOrange.setFill()
            context.fill(CGRect(x: 0, y: 0, width: width / 2, height: height / 2))
        }.cgImage!
    }

    /// 600 x 400: the left half pure red, the right half pure blue.
    private func halves() -> CGImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        format.preferredRange = .standard
        return UIGraphicsImageRenderer(size: CGSize(width: 600, height: 400), format: format).image { context in
            UIColor(red: 1, green: 0, blue: 0, alpha: 1).setFill()
            context.fill(CGRect(x: 0, y: 0, width: 300, height: 400))
            UIColor(red: 0, green: 0, blue: 1, alpha: 1).setFill()
            context.fill(CGRect(x: 300, y: 0, width: 300, height: 400))
        }.cgImage!
    }

    private func encode(_ image: CGImage, as type: UTType, orientation: Int? = nil) throws -> Data {
        let data = NSMutableData()
        let destination = try XCTUnwrap(CGImageDestinationCreateWithData(data, type.identifier as CFString, 1, nil))
        let properties = orientation.map { [kCGImagePropertyOrientation: $0] as CFDictionary }
        CGImageDestinationAddImage(destination, image, properties)
        XCTAssertTrue(CGImageDestinationFinalize(destination))
        return data as Data
    }

    /// The pixel at `x`, `y` from the top left, in 8-bit sRGB.
    private func pixel(_ image: CGImage, x: Int, y: Int) throws -> RGBA {
        var bytes = [UInt8](repeating: 0, count: 4)
        let context = try XCTUnwrap(CGContext(
            data: &bytes, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
            space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ))
        context.draw(image, in: CGRect(x: -x, y: -(image.height - 1 - y), width: image.width, height: image.height))
        return RGBA(red: bytes[0], green: bytes[1], blue: bytes[2], alpha: bytes[3])
    }
}
