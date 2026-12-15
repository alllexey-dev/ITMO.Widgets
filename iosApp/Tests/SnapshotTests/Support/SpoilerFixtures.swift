import SwiftUI
import UIKit
@testable import ITMOWidgets

/// A synthetic picture for the custom spoiler image, drawn in code (never a photo): a 600 x 400 landscape of a sky
/// gradient, a sun, two hills and a stripe, distinct enough that a crop, a turn and the rounded corners show.
enum SpoilerFixtures {
    static let size = CGSize(width: 600, height: 400)

    static func landscape() -> CGImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = 1
        format.opaque = true
        let image = UIGraphicsImageRenderer(size: size, format: format).image { context in
            let cg = context.cgContext
            let colours = [UIColor(red: 0.26, green: 0.55, blue: 0.93, alpha: 1), UIColor(red: 0.98, green: 0.7, blue: 0.45, alpha: 1)]
            let gradient = CGGradient(
                colorsSpace: CGColorSpaceCreateDeviceRGB(), colors: colours.map(\.cgColor) as CFArray, locations: [0, 1]
            )!
            cg.drawLinearGradient(gradient, start: .zero, end: CGPoint(x: 0, y: size.height), options: [])
            UIColor(red: 1, green: 0.85, blue: 0.2, alpha: 1).setFill()
            cg.fillEllipse(in: CGRect(x: 380, y: 60, width: 110, height: 110))
            UIColor(red: 0.2, green: 0.55, blue: 0.25, alpha: 1).setFill()
            cg.fillEllipse(in: CGRect(x: -120, y: 250, width: 520, height: 300))
            UIColor(red: 0.12, green: 0.4, blue: 0.18, alpha: 1).setFill()
            cg.fillEllipse(in: CGRect(x: 250, y: 280, width: 480, height: 260))
            UIColor(red: 0.55, green: 0.1, blue: 0.45, alpha: 1).setFill()
            cg.fill(CGRect(x: 0, y: 0, width: 40, height: size.height))
        }
        return image.cgImage!
    }

    /// The landscape as the crop sheet saves it by default: the centred square, rounded, 420 x 420.
    static func spoilerImage(crop: SpoilerCrop = SpoilerCrop()) -> QrSpoilerImage {
        QrSpoilerImage(data: SpoilerImageRenderer.png(of: landscape(), crop: crop)!)!
    }
}
