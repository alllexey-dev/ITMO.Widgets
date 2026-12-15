import PhotosUI
import SwiftUI

/// The custom spoiler image's picking, for the pass sheet of the widgets gallery (`SettingsEvent.chooseCustomSpoiler`):
/// the system's `PhotosPicker`, which needs no photo library permission, then `SpoilerCropScreen`. Cancelling either
/// keeps the old image. The cropped PNG goes to a temporary file that `save` hands to the shared
/// `CustomSpoilerViewModel`, whose iOS repository moves it into the App Group and deletes it; a photo that cannot be
/// read, or a PNG that cannot be written, calls `fail`. The photo never leaves the device and is never logged.
@MainActor
@Observable
final class CustomSpoilerPicker {
    /// The system picker is on screen.
    var picking = false
    /// The picker's answer, loaded once it arrives.
    var item: PhotosPickerItem?
    /// The decoded photo the crop sheet shows.
    var crop: SpoilerCropRequest?
    /// A picked photo is being read.
    private(set) var loading = false

    @ObservationIgnored var save: (URL) -> Void = { _ in }
    @ObservationIgnored var fail: () -> Void = {}

    /// Opens the picker, unless a photo is still being read or cropped.
    func start() {
        guard !loading, crop == nil else { return }
        picking = true
    }

    /// Reads the picked `item` at a reduced size and opens the crop sheet; a photo ImageIO cannot read fails.
    func load(_ item: PhotosPickerItem) async {
        loading = true
        defer { loading = false }
        do {
            guard let picked = try await item.loadTransferable(type: SpoilerSourceImage.self) else {
                fail()
                return
            }
            crop = SpoilerCropRequest(image: picked.image)
        } catch {
            fail()
        }
    }

    func cancel() {
        crop = nil
    }

    /// The cropped `png` into a temporary file of its own, then to `save`; `fail` when it cannot be written.
    func finish(png: Data) {
        crop = nil
        let file = FileManager.default.temporaryDirectory
            .appendingPathComponent("qr-spoiler-\(UUID().uuidString)")
            .appendingPathExtension("png")
        do {
            try png.write(to: file, options: [.atomic, .completeFileProtection])
            save(file)
        } catch {
            try? FileManager.default.removeItem(at: file)
            fail()
        }
    }

    func failCrop() {
        crop = nil
        fail()
    }
}

/// One photo on the crop sheet.
struct SpoilerCropRequest: Identifiable {
    let id = UUID()
    let image: CGImage
}

extension View {
    /// Presents `picker`'s system picker and crop sheet from this view, which must be the one on top: the gallery's
    /// format sheet, where the image rows are. Nil presents nothing.
    @ViewBuilder
    func customSpoilerPicker(_ picker: CustomSpoilerPicker?) -> some View {
        if let picker {
            modifier(CustomSpoilerPickerModifier(picker: picker))
        } else {
            self
        }
    }
}

private struct CustomSpoilerPickerModifier: ViewModifier {
    @Bindable var picker: CustomSpoilerPicker

    func body(content: Content) -> some View {
        content
            .photosPicker(
                isPresented: $picker.picking, selection: $picker.item, matching: .images,
                preferredItemEncoding: .current
            )
            .onChange(of: picker.item) { _, item in
                guard let item else { return }
                picker.item = nil
                Task { await picker.load(item) }
            }
            // A large photo takes a moment to read; the sheet shows it is busy until the crop opens.
            .overlay {
                if picker.loading {
                    ProgressView()
                        .controlSize(.large)
                        .padding(ItmoSpacing.section)
                        .background(.regularMaterial, in: .rect(cornerRadius: ItmoKit.cardCorner))
                }
            }
            .fullScreenCover(item: $picker.crop) { request in
                SpoilerCropScreen(
                    source: request.image,
                    onCancel: picker.cancel,
                    onDone: picker.finish(png:),
                    onFailed: picker.failCrop
                )
            }
    }
}
