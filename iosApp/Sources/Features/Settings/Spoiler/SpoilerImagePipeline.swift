import CoreGraphics
import CoreTransferable
import Foundation
import ImageIO
import UIKit
import UniformTypeIdentifiers

/// A picked photo, decoded at a reduced size straight from the file `PhotosPicker` hands over: ImageIO reads JPEG,
/// HEIC, PNG, GIF, TIFF, WebP, AVIF and RAW, applies the EXIF orientation, and never decodes a 48 MP photo at full
/// size (`SpoilerDownsampling`). No copy of the photo is kept: the system deletes its file after the import.
struct SpoilerSourceImage: Transferable {
    let image: CGImage

    static var transferRepresentation: some TransferRepresentation {
        FileRepresentation(importedContentType: .image) { received in
            guard let image = SpoilerDownsampling.image(at: received.file) else { throw SpoilerImageError.unreadable }
            return SpoilerSourceImage(image: image)
        }
    }
}

enum SpoilerImageError: Error {
    case unreadable
}

/// How large a picked photo is decoded: its shorter side about three times the saved image's, so the crop can zoom in
/// without blurring, and the longer side never above `maxPixels` (a 4096 x 4096 bitmap is 64 MB at most, a 4:3 photo
/// about 9 MB). Smaller photos are decoded as they are.
enum SpoilerDownsampling {
    static let shortSide = 3 * QrSpoilerImage.side
    static let maxPixels = 4096

    /// The image in the file at `url`, or nil when ImageIO cannot read it.
    static func image(at url: URL) -> CGImage? {
        guard let source = CGImageSourceCreateWithURL(url as CFURL, [kCGImageSourceShouldCache: false] as CFDictionary)
        else { return nil }
        return image(from: source)
    }

    /// The image in `data`, or nil when ImageIO cannot read it.
    static func image(from data: Data) -> CGImage? {
        guard let source = CGImageSourceCreateWithData(data as CFData, [kCGImageSourceShouldCache: false] as CFDictionary)
        else { return nil }
        return image(from: source)
    }

    private static func image(from source: CGImageSource) -> CGImage? {
        guard CGImageSourceGetCount(source) > 0,
              let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
              let width = properties[kCGImagePropertyPixelWidth] as? Int,
              let height = properties[kCGImagePropertyPixelHeight] as? Int,
              width > 0, height > 0
        else { return nil }
        let options: [CFString: Any] = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceShouldCacheImmediately: true,
            kCGImageSourceThumbnailMaxPixelSize: maxPixelSize(width: width, height: height),
        ]
        return CGImageSourceCreateThumbnailAtIndex(source, 0, options as CFDictionary)
    }

    /// The longer side to decode a `width` x `height` photo at.
    static func maxPixelSize(width: Int, height: Int) -> Int {
        let long = max(width, height)
        let short = max(min(width, height), 1)
        let wanted = Int((Double(long) * Double(shortSide) / Double(short)).rounded(.up))
        return min(long, maxPixels, max(wanted, 1))
    }
}

/// The crop sheet's square over the image after `quarterTurns` clockwise turns: `zoom` 1 fits the image's shorter side
/// to the square, and `offset` moves the image's centre from the square's centre in parts of the square's side. Kept
/// independent of the screen, so the geometry is tested without a view; `clamped(to:)` keeps the square inside the
/// image.
struct SpoilerCrop: Equatable {
    var quarterTurns = 0
    var zoom: CGFloat = 1
    var offset: CGSize = .zero

    /// The most a crop zooms in: five times, but never below about a quarter of the saved image's pixels.
    static func maxZoom(for size: CGSize) -> CGFloat {
        let short = min(size.width, size.height)
        return max(1, min(5, short / CGFloat(QrSpoilerImage.side / 4)))
    }

    /// The orientation that draws the source turned `quarterTurns` times clockwise.
    var orientation: UIImage.Orientation {
        switch ((quarterTurns % 4) + 4) % 4 {
        case 1: .right
        case 2: .down
        case 3: .left
        default: .up
        }
    }

    /// The source's `width` x `height` after the turns.
    func turnedSize(of source: CGSize) -> CGSize {
        quarterTurns % 2 == 0 ? source : CGSize(width: source.height, height: source.width)
    }

    /// One more clockwise turn; the zoom and the position start again.
    func turned() -> SpoilerCrop {
        SpoilerCrop(quarterTurns: (quarterTurns + 1) % 4)
    }

    /// The zoom within `1...maxZoom` and the offset that keeps the square covered, for an image of `size` (turned).
    func clamped(to size: CGSize) -> SpoilerCrop {
        guard size.width > 0, size.height > 0 else { return SpoilerCrop(quarterTurns: quarterTurns) }
        let zoom = min(max(zoom, 1), Self.maxZoom(for: size))
        let short = min(size.width, size.height)
        // The image's sides in parts of the square's side.
        let width = size.width / short * zoom
        let height = size.height / short * zoom
        let x = min(max(offset.width, -(width - 1) / 2), (width - 1) / 2)
        let y = min(max(offset.height, -(height - 1) / 2), (height - 1) / 2)
        return SpoilerCrop(quarterTurns: quarterTurns, zoom: zoom, offset: CGSize(width: x, height: y))
    }

    /// The square in the turned image's pixels, for an image of `size` (turned); clamped first.
    func rect(in size: CGSize) -> CGRect {
        let crop = clamped(to: size)
        let side = min(size.width, size.height) / crop.zoom
        let centre = CGPoint(
            x: size.width / 2 - crop.offset.width * side,
            y: size.height / 2 - crop.offset.height * side
        )
        return CGRect(x: centre.x - side / 2, y: centre.y - side / 2, width: side, height: side)
    }
}

/// The saved spoiler: the crop of the image drawn into `QrSpoilerImage.side` square pixels with rounded corners (6 %
/// of the side, Android's `CustomSpoilerManager`), transparent outside them, as an 8-bit sRGB PNG.
enum SpoilerImageRenderer {
    static let cornerRatio: CGFloat = 0.06

    /// The PNG of `image` cropped by `crop`, or nil when it cannot be encoded.
    static func png(of image: CGImage, crop: SpoilerCrop) -> Data? {
        let turned = UIImage(cgImage: image, scale: 1, orientation: crop.orientation)
        let rect = crop.rect(in: turned.size)
        guard rect.width > 0 else { return nil }
        let side = CGFloat(QrSpoilerImage.side)
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = false
        format.preferredRange = .standard
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: side, height: side), format: format)
        let data = renderer.pngData { context in
            UIBezierPath(
                roundedRect: CGRect(x: 0, y: 0, width: side, height: side), cornerRadius: side * cornerRatio
            ).addClip()
            context.cgContext.interpolationQuality = .high
            let scale = side / rect.width
            turned.draw(in: CGRect(
                x: -rect.minX * scale, y: -rect.minY * scale,
                width: turned.size.width * scale, height: turned.size.height * scale
            ))
        }
        return data.isEmpty ? nil : data
    }
}
