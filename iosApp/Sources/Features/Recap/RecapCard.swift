import Shared
import SwiftUI

typealias RecapCardModel = ObservableViewModel<RecapCardViewModel, RecapCardUiState>

/// The card of the recap on Today over the shared `RecapCardViewModel`, which Today holds: it shows the card while
/// `state.shown`. While the card is on the screen the year is collected and the page's files are fetched.
struct RecapBanner: View {
    let model: RecapCardModel
    let open: () -> Void

    static func model() -> RecapCardModel {
        ObservableViewModel(RecapCardViewModel.self, state: \.uiState)
    }

    var body: some View {
        RecapCard(
            played: model.state.played,
            open: open,
            hide: { model.viewModel.hide() },
            onPlayed: { model.viewModel.onPlayed() }
        )
        .onAppear { model.viewModel.onShown() }
        .task(id: model.state.ahead) {
            guard let address = model.state.ahead else { return }
            // The first web view of a run starts on the main thread: not right after the animation.
            try? await Task.sleep(for: .seconds(1))
            guard !Task.isCancelled else { return }
            await RecapBrowser.fetchAhead(address)
            if !Task.isCancelled { model.viewModel.onAheadDone() }
        }
    }
}

/// "2026" gathers from lights once in a run of the app and then stands still, without a frame drawn; with Reduce Motion
/// on it stands still from the start. `seconds` freezes the animation for the snapshots.
struct RecapCard: View {
    var played = false
    var seconds: Double?
    var open: () -> Void = {}
    var hide: () -> Void = {}
    var onPlayed: () -> Void = {}

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var start = Date.distantFuture

    private static var length: Double { Double(RecapParticles.companion.SECONDS) }

    private var isStill: Bool { played || reduceMotion || seconds != nil }

    var body: some View {
        ZStack(alignment: .topTrailing) {
            Button(action: open) {
                UnderDigits {
                    Text(verbatim: AppStrings.string("recap_card_caption"))
                        .font(.itmo(.titleMedium))
                        .foregroundStyle(.white)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(ItmoSpacing.cardPadding)
                }
                .background {
                    // The start is captured here, while the body is read: read only in the timeline's closure, it would
                    // stay what it was before the task set it, and no frame of the animation would be drawn.
                    TimelineView(.animation(paused: isStill)) { [start] timeline in
                        RecapLights(seconds: now(timeline.date, since: start))
                    }
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("\(AppStrings.string("recap_title")), \(AppStrings.string("recap_card_caption"))")
            .accessibilityIdentifier("recap.card")
            Button(action: hide) {
                Image(systemName: "xmark")
                    .font(.system(size: 16, weight: .medium))
                    .foregroundStyle(.white.opacity(0.8))
                    .frame(width: ItmoMetrics.touchTarget, height: ItmoMetrics.touchTarget)
                    .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(AppStrings.string("recap_card_hide"))
            .accessibilityIdentifier("recap.card.hide")
            .padding(ItmoSpacing.related)
        }
        .background(Color(uiColor: .recapNight))
        .clipShape(.rect(cornerRadius: ItmoShapes.cardContent))
        .task {
            if !isStill {
                start = .now
                try? await Task.sleep(for: .seconds(Self.length))
                guard !Task.isCancelled else { return }
            }
            onPlayed()
        }
    }

    private func now(_ date: Date, since start: Date) -> Double {
        if let seconds { return seconds }
        return isStill ? Self.length : max(0, date.timeIntervalSince(start))
    }
}

/// The caption at the bottom of the card, which leaves the digits the height they take at its width.
private struct UnderDigits: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions().width
        let digits = RecapParticles.companion.TOP + RecapParticles.companion.wordHeight(width: Float(width))
        return CGSize(width: width, height: CGFloat(digits) + captionHeight(subviews, width))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let height = captionHeight(subviews, bounds.width)
        for caption in subviews {
            caption.place(
                at: CGPoint(x: bounds.minX, y: bounds.maxY - height),
                proposal: ProposedViewSize(width: bounds.width, height: height)
            )
        }
    }

    private func captionHeight(_ subviews: Subviews, _ width: CGFloat) -> CGFloat {
        subviews.first?.sizeThatFits(ProposedViewSize(width: width, height: nil)).height ?? 0
    }
}

/// The lights of `RecapParticles`, drawn as Android draws them.
private struct RecapLights: View {
    let seconds: Double
    @State private var picture = Picture()

    /// The Kotlin object and its array are made once for a card.
    private final class Picture {
        let particles = RecapParticles()
        lazy var places = KotlinFloatArray(size: particles.size)
    }

    var body: some View {
        Canvas { context, size in
            glow(&context, size)
            let particles = picture.particles
            let places = picture.places
            particles.place(
                seconds: Float(seconds), width: Float(size.width), height: Float(size.height), out: places
            )
            context.blendMode = .plusLighter
            let alpha = Double(particles.alpha(seconds: Float(seconds)))
            for layer in RecapParticles.companion.layers {
                let radius = CGFloat(layer.radius)
                for band in particles.bands {
                    var path = Path()
                    for light in band.first ..< band.first + band.count {
                        let x = CGFloat(places.get(index: light * 2)), y = CGFloat(places.get(index: light * 2 + 1))
                        path.addEllipse(in: CGRect(x: x - radius, y: y - radius, width: radius * 2, height: radius * 2))
                    }
                    let colour = Color(uiColor: UIColor(rgb: UInt32(band.rgb)))
                    context.fill(path, with: .color(colour.opacity(alpha * Double(layer.alpha * band.alpha))))
                }
            }
        }
        .accessibilityHidden(true)
    }

    /// The light of the page's horizon, from below.
    private func glow(_ context: inout GraphicsContext, _ size: CGSize) {
        let glow = Color(uiColor: UIColor(rgb: UInt32(RecapParticles.companion.GLOW)))
        context.fill(
            Path(CGRect(origin: .zero, size: size)),
            with: .radialGradient(
                Gradient(colors: [glow, glow.opacity(0)]),
                center: CGPoint(x: size.width * 0.3, y: size.height * 1.05),
                startRadius: 0,
                endRadius: size.width * 0.75
            )
        )
    }
}
