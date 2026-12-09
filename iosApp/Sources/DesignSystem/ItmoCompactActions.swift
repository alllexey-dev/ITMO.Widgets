import SwiftUI

/// The dense row of a contact card (docs/design.md, the person card): compact buttons and icon-only links. Denser
/// than the platform's large buttons on purpose; every target still is `ItmoMetrics.touchTarget`.
enum ItmoCompact {
    /// The height of a compact button to the eye.
    static let buttonHeight: CGFloat = 36
    /// The tile of an icon link.
    static let tile: CGFloat = 40
}

/// A button that is 36 pt to the eye inside a full touch target: a tinted glass capsule for the one strong action
/// (`prominent`), a clear one otherwise. The label is one line of `labelLarge`, with an optional small symbol
/// before it.
struct ItmoCompactButtonStyle: ButtonStyle {
    var prominent = true

    @Environment(\.isEnabled) private var enabled

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.itmo(.labelLarge, emphasized: true))
            .foregroundStyle(prominent ? ItmoColor.onPrimary : ItmoColor.primary)
            .padding(.horizontal, ItmoSpacing.content)
            .padding(.vertical, ItmoSpacing.related)
            .frame(maxWidth: .infinity, minHeight: ItmoCompact.buttonHeight)
            .glassEffect(glass.interactive(enabled), in: .capsule)
            .opacity(enabled ? 1 : 0.5)
            .frame(minHeight: ItmoMetrics.touchTarget)
            .contentShape(.rect)
    }

    private var glass: Glass {
        prominent ? .regular.tint(ItmoColor.primary) : .regular
    }
}

/// One or two compact buttons across the full width: two share it in equal halves, and stack at full width when a
/// label does not fit its half (a narrow screen, a large text size), so no label is cut. The choice depends on the
/// width and the labels alone.
struct ItmoCompactButtonRow: Layout {
    var spacing: CGFloat = ItmoSpacing.compact

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let ideal = subviews.map { $0.sizeThatFits(.unspecified) }
        let gaps = spacing * CGFloat(max(subviews.count - 1, 0))
        let width = proposal.width ?? ideal.map(\.width).reduce(gaps, +)
        if stacks(ideal, width: width) {
            let heights = subviews.map { $0.sizeThatFits(ProposedViewSize(width: width, height: nil)).height }
            return CGSize(width: width, height: heights.reduce(0, +))
        }
        let share = share(of: width, count: subviews.count)
        let heights = subviews.map { $0.sizeThatFits(ProposedViewSize(width: share, height: nil)).height }
        return CGSize(width: width, height: heights.max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        let ideal = subviews.map { $0.sizeThatFits(.unspecified) }
        if stacks(ideal, width: bounds.width) {
            var y = bounds.minY
            for subview in subviews {
                let size = subview.sizeThatFits(ProposedViewSize(width: bounds.width, height: nil))
                subview.place(at: CGPoint(x: bounds.minX, y: y), proposal: ProposedViewSize(width: bounds.width, height: size.height))
                y += size.height
            }
            return
        }
        let share = share(of: bounds.width, count: subviews.count)
        var x = bounds.minX
        for subview in subviews {
            subview.place(
                at: CGPoint(x: x, y: bounds.midY),
                anchor: .leading,
                proposal: ProposedViewSize(width: share, height: bounds.height)
            )
            x += share + spacing
        }
    }

    private func share(of width: CGFloat, count: Int) -> CGFloat {
        guard count > 0 else { return width }
        return (width - spacing * CGFloat(count - 1)) / CGFloat(count)
    }

    private func stacks(_ ideal: [CGSize], width: CGFloat) -> Bool {
        guard ideal.count > 1, width.isFinite else { return false }
        let share = share(of: width, count: ideal.count)
        return ideal.contains { $0.width > share }
    }
}

/// A symbol in a quiet tile as a button, for a row of links that need no caption: a 40 pt tile inside a full touch
/// target. `label` names it for VoiceOver.
struct ItmoIconTileButton: View {
    let symbol: AppSymbol
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            symbol.image
                .font(.system(size: ItmoCompact.tile * 0.48, weight: .semibold))
                .foregroundStyle(.primary)
                .frame(width: ItmoCompact.tile, height: ItmoCompact.tile)
                .background(Color(.tertiarySystemFill), in: .rect(cornerRadius: ItmoCompact.tile * 0.26))
                .frame(width: ItmoMetrics.touchTarget, height: ItmoMetrics.touchTarget)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(verbatim: label))
    }
}
