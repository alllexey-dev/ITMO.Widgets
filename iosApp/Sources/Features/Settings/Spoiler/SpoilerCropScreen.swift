import SwiftUI
import UIKit

/// The square crop of a picked photo for the QR spoiler, Android's crop screen (`SpoilerCropActivity`): the photo under
/// a square with the saved image's rounded corners, dimmed outside it; a drag moves it, a pinch (or VoiceOver's zoom
/// action) zooms it, and it always covers the square. Cancel keeps the old image; rotate turns the photo by 90 degrees
/// clockwise and starts the crop again; done hands the saved PNG (`SpoilerImageRenderer`) to `onDone`, or calls
/// `onFailed` when it cannot be made. Dark, as the system's photo editors are.
struct SpoilerCropScreen: View {
    let source: CGImage
    let onCancel: () -> Void
    let onDone: (Data) -> Void
    let onFailed: () -> Void

    @State private var crop: SpoilerCrop
    @GestureState private var drag: CGSize = .zero
    @GestureState private var pinch: CGFloat = 1

    /// `initialCrop` is where the sheet starts: the whole shorter side by default, a turned or zoomed crop in tests.
    init(
        source: CGImage, initialCrop: SpoilerCrop = SpoilerCrop(),
        onCancel: @escaping () -> Void, onDone: @escaping (Data) -> Void, onFailed: @escaping () -> Void
    ) {
        self.source = source
        self.onCancel = onCancel
        self.onDone = onDone
        self.onFailed = onFailed
        _crop = State(initialValue: initialCrop)
    }

    var body: some View {
        NavigationStack {
            GeometryReader { geometry in
                let side = Self.squareSide(in: geometry.size)
                canvas(side: side)
                    .frame(width: geometry.size.width, height: geometry.size.height)
            }
            .background(Color.black)
            .navigationTitle(Text(verbatim: AppStrings.string("spoiler_crop_title")))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(role: .cancel, action: onCancel) {
                        Text(verbatim: AppStrings.string("common_cancel"))
                    }
                    .accessibilityIdentifier("spoiler.crop.cancel")
                }
                ToolbarItem(placement: .confirmationAction) {
                    Button(role: .confirm, action: done) {
                        Text(verbatim: AppStrings.string("spoiler_crop_done"))
                    }
                    .accessibilityIdentifier("spoiler.crop.done")
                }
                ToolbarItem(placement: .bottomBar) {
                    Button {
                        crop = crop.turned()
                    } label: {
                        Label {
                            Text(verbatim: AppStrings.string("spoiler_crop_rotate"))
                        } icon: {
                            // No row of docs/design/icons.tsv turns an image; Android's crop library draws its own.
                            Image(systemName: "rotate.right")
                        }
                    }
                    .accessibilityIdentifier("spoiler.crop.rotate")
                }
            }
        }
        .preferredColorScheme(.dark)
    }

    /// The photo at the crop's zoom and offset, the live gesture on top, under the dimmed frame.
    private func canvas(side: CGFloat) -> some View {
        let shown = live(side: side).clamped(to: turnedSize)
        let scale = side / min(turnedSize.width, turnedSize.height) * shown.zoom
        return ZStack {
            Image(uiImage: turnedImage)
                .resizable()
                .interpolation(.high)
                .frame(width: turnedSize.width * scale, height: turnedSize.height * scale)
                .offset(x: shown.offset.width * side, y: shown.offset.height * side)
                .accessibilityHidden(true)
            SpoilerCropFrame(side: side)
                .accessibilityHidden(true)
        }
        .contentShape(Rectangle())
        .gesture(gesture(side: side))
        .accessibilityElement()
        .accessibilityLabel(Text(verbatim: AppStrings.string("spoiler_crop_title")))
        .accessibilityAddTraits(.isImage)
        .accessibilityZoomAction { action in
            var zoomed = crop
            zoomed.zoom *= action.direction == .zoomIn ? 1.25 : 0.8
            crop = zoomed.clamped(to: turnedSize)
        }
        .accessibilityIdentifier("spoiler.crop.canvas")
    }

    private func gesture(side: CGFloat) -> some Gesture {
        SimultaneousGesture(
            DragGesture(minimumDistance: 0)
                .updating($drag) { value, state, _ in state = value.translation }
                .onEnded { value in commit(translation: value.translation, magnification: 1, side: side) },
            MagnifyGesture()
                .updating($pinch) { value, state, _ in state = value.magnification }
                .onEnded { value in commit(translation: .zero, magnification: value.magnification, side: side) }
        )
    }

    /// The crop with the gesture in flight; `canvas` clamps it, so the photo never leaves the square.
    private func live(side: CGFloat) -> SpoilerCrop {
        var moved = crop
        moved.zoom *= pinch
        if side > 0 {
            moved.offset.width += drag.width / side
            moved.offset.height += drag.height / side
        }
        return moved
    }

    private func commit(translation: CGSize, magnification: CGFloat, side: CGFloat) {
        guard side > 0 else { return }
        var moved = crop
        moved.zoom *= magnification
        moved.offset.width += translation.width / side
        moved.offset.height += translation.height / side
        crop = moved.clamped(to: turnedSize)
    }

    private func done() {
        if let png = SpoilerImageRenderer.png(of: source, crop: crop) {
            onDone(png)
        } else {
            onFailed()
        }
    }

    /// The square's side on screen: the shorter side of the area less a margin, never wider than a phone in portrait.
    static func squareSide(in size: CGSize) -> CGFloat {
        max(0, min(min(size.width, size.height) - 2 * ItmoKit.margin, 480))
    }

    private var turnedImage: UIImage {
        UIImage(cgImage: source, scale: 1, orientation: crop.orientation)
    }

    private var turnedSize: CGSize {
        crop.turnedSize(of: CGSize(width: source.width, height: source.height))
    }
}

/// The dimmed area around the crop square, the square with the saved image's rounded corners, and its outline.
private struct SpoilerCropFrame: View {
    let side: CGFloat

    var body: some View {
        GeometryReader { geometry in
            let square = CGRect(
                x: (geometry.size.width - side) / 2, y: (geometry.size.height - side) / 2, width: side, height: side
            )
            let corner = side * SpoilerImageRenderer.cornerRatio
            ZStack {
                Path { path in
                    path.addRect(CGRect(origin: .zero, size: geometry.size))
                    path.addRoundedRect(in: square, cornerSize: CGSize(width: corner, height: corner))
                }
                .fill(Color.black.opacity(0.6), style: FillStyle(eoFill: true))
                Path { path in
                    path.addRoundedRect(in: square, cornerSize: CGSize(width: corner, height: corner))
                }
                .stroke(Color.white.opacity(0.9), lineWidth: 1)
            }
        }
        .allowsHitTesting(false)
    }
}
