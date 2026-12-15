import Foundation
import ImageIO
import UIKit

/// The QR widget's custom spoiler image: the 420 x 420 rounded PNG the app's crop sheet makes, as Android's
/// `CustomSpoilerManager` does, which the app's `IosCustomSpoilerRepository` (Kotlin) keeps in the App Group
/// container. That file is the only copy: the widget extension cannot read the app's own container.
///
/// The name starts with a dot, so the sign-out cleaner (`AppGroupSessionDataCleaner`) keeps it, as Android keeps the
/// image on sign-out: it is a setting of the device, not of the account.
///
/// Reading never throws: a missing, oversized or undecodable file is no image, and the widget draws its noise.
struct QrSpoilerImage: Equatable {
    /// `IosCustomSpoilerRepository.FILE_NAME` (`SpoilerImageTests` pins both).
    static let fileName = ".qr-spoiler-v1.png"
    /// The saved image's side in pixels.
    static let side = 420
    /// Larger files are not ours; the reader never decodes them (the widget extension has about 30 MB).
    static let maxBytes = 2 * 1024 * 1024
    /// The largest side the reader decodes, a margin above `side`.
    static let maxPixels = 1024

    /// The file's bytes: two images are equal when their files are.
    let data: Data
    let image: UIImage

    /// The image in `data`, or nil when it is too large or not an image.
    init?(data: Data) {
        guard !data.isEmpty, data.count <= Self.maxBytes,
              let source = CGImageSourceCreateWithData(data as CFData, [kCGImageSourceShouldCache: false] as CFDictionary),
              let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
              let width = properties[kCGImagePropertyPixelWidth] as? Int,
              let height = properties[kCGImagePropertyPixelHeight] as? Int,
              (1...Self.maxPixels).contains(width), (1...Self.maxPixels).contains(height),
              let cgImage = CGImageSourceCreateImageAtIndex(source, 0, nil)
        else { return nil }
        self.data = data
        image = UIImage(cgImage: cgImage)
    }

    /// The image in `container`, or nil without a container, a file or a readable image.
    static func read(fromContainer container: URL?) -> QrSpoilerImage? {
        guard let container,
              let data = try? Data(contentsOf: container.appendingPathComponent(fileName), options: .mappedIfSafe)
        else { return nil }
        return QrSpoilerImage(data: data)
    }

    static func == (lhs: QrSpoilerImage, rhs: QrSpoilerImage) -> Bool {
        lhs.data == rhs.data
    }
}
