import SwiftUI

/// Rows that carry their own actions (docs/design.md, "The M3 Expressive kit", `RowIconButton`): small round symbol
/// buttons, or one small button, at the end of a row of a group. Each action is a control of its own beside the
/// row's.
enum ItmoRowActions {
    /// The circle of a symbol button to the eye.
    static let circle: CGFloat = 36
    /// How far a symbol button's target reaches beyond its circle on each side.
    static let inset: CGFloat = (ItmoMetrics.touchTarget - circle) / 2
}

/// A round symbol button for the end of a row (`ItmoActionsRow`): a 36 pt circle to the eye inside a full touch
/// target, so three of them never share a target. `label` names it for VoiceOver. `accent` tints the symbol with the
/// primary colour (a service's mark); otherwise it is as quiet as the row's other glyphs.
struct ItmoRowIconButton: View {
    let symbol: AppSymbol
    let label: String
    var accent = false
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            symbol.image
                .font(.system(size: ItmoRowActions.circle * 0.48, weight: .semibold))
                .foregroundStyle(accent ? ItmoColor.primary : Color.secondary)
                .frame(width: ItmoRowActions.circle, height: ItmoRowActions.circle)
                .background(Color(.tertiarySystemFill), in: .circle)
                .frame(width: ItmoMetrics.touchTarget, height: ItmoMetrics.touchTarget)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(verbatim: label))
    }
}

/// A row of a group that carries its own `actions` at the end: an icon tile, the title over an optional subtitle,
/// the actions (`ItmoRowIconButton`s or one small button) and a chevron. With an `action` the row itself is a button,
/// named `identifier` for UI tests; the actions stay controls of their own beside it, never inside it.
///
/// The actions stand beside the title while it fits on one line there (a subtitle may wrap beside them, in a column
/// no narrower than `subtitleColumn`). Otherwise (a narrow screen, a large text size) they move to a line of their
/// own under the text, so neither the title is cut nor an action. `actionsInset` is how far the actions' targets
/// reach beyond what they draw (`ItmoRowActions.inset` for symbol buttons): the drawn edge, not the target's, lines
/// up with the row's text and its end.
struct ItmoActionsRow<Actions: View>: View {
    let title: String
    var subtitle: String?
    var symbol: AppSymbol?
    var tone: ItmoTone? = .neutral
    var chevron = false
    var actionsInset: CGFloat = 0
    var identifier = ""
    var action: (() -> Void)?
    @ViewBuilder var actions: Actions

    /// The least width a subtitle gets beside the actions; it grows with the text size.
    @ScaledMetric(relativeTo: .body) private var subtitleColumn: CGFloat = 140

    var body: some View {
        ViewThatFits(in: .horizontal) {
            beside
            under
        }
        .padding(.trailing, ItmoKit.padding)
    }

    /// One line: the row's own part up to the actions, the actions, the chevron.
    private var beside: some View {
        HStack(spacing: 0) {
            own(beside: true)
            HStack(spacing: 0) { actions }
                .padding(.leading, ItmoSpacing.compact - actionsInset)
                .padding(.trailing, chevron ? 0 : -actionsInset)
            arrow
        }
    }

    /// The actions on a line of their own under the text, from the text's leading edge.
    private var under: some View {
        HStack(spacing: 0) {
            VStack(alignment: .leading, spacing: 0) {
                own(beside: false)
                HStack(spacing: 0) { actions }
                    .padding(.leading, ItmoKit.padding + (symbol == nil ? 0 : Self.icon + ItmoSpacing.content) - actionsInset)
                    .padding(.top, -ItmoSpacing.compact)
                    .padding(.bottom, ItmoSpacing.related)
            }
            arrow
        }
    }

    /// The row's own part: the tile and the texts, as wide as the row lets it be. A button with an `action`, plain
    /// content without one. `beside` keeps the title on one line and counts a subtitle as `subtitleColumn` wide when
    /// the row is measured, so a long one wraps instead of pushing the actions under the text.
    @ViewBuilder
    private func own(beside: Bool) -> some View {
        let label = HStack(spacing: ItmoSpacing.content) {
            if let symbol { ItmoRowIcon(symbol: symbol, tone: tone) }
            VStack(alignment: .leading, spacing: 1) {
                Text(verbatim: title)
                    .font(.itmo(.bodyLarge))
                    .foregroundStyle(.primary)
                    .lineLimit(beside ? 1 : nil)
                    .fixedSize(horizontal: beside, vertical: true)
                if let subtitle {
                    Text(verbatim: subtitle)
                        .font(.itmo(.bodyMedium))
                        .foregroundStyle(.secondary)
                        .fixedSize(horizontal: false, vertical: true)
                        .frame(idealWidth: beside ? subtitleColumn : nil, alignment: .leading)
                }
            }
            .multilineTextAlignment(.leading)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.leading, ItmoKit.padding)
        .padding(.vertical, 11)
        .frame(minHeight: Self.minHeight)
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
        if let action {
            Button(action: action) { label }
                .buttonStyle(.plain)
                .accessibilityIdentifier(identifier)
        } else {
            label.accessibilityIdentifier(identifier)
        }
    }

    /// The chevron repeats the row's action for a finger; VoiceOver has the row's own part for it.
    @ViewBuilder private var arrow: some View {
        if chevron {
            let image = AppSymbol.chevronRight.image
                .font(.itmo(.bodySmall, emphasized: true))
                .foregroundStyle(.tertiary)
                .padding(.leading, max(ItmoSpacing.compact - actionsInset, 0))
                .frame(minHeight: Self.minHeight)
                .contentShape(.rect)
            if let action {
                Button(action: action) { image }
                    .buttonStyle(.plain)
                    .accessibilityHidden(true)
            } else {
                image.accessibilityHidden(true)
            }
        }
    }

    /// The tile of `ItmoRowIcon`.
    private static var icon: CGFloat { 30 }
    /// As an `ItmoRow` is.
    private static var minHeight: CGFloat { 52 }
}

/// A row of a group with its state at the end (`ItmoRow`'s `trailing`) while the title and the state fit on one line
/// beside each other; otherwise the state is a line under the title, so neither is broken mid-word at a large text
/// size. The whole row is one button, named `identifier` for UI tests.
struct ItmoStatusRow: View {
    let title: String
    var status: String?
    var symbol: AppSymbol?
    var tone: ItmoTone? = .neutral
    var chevron = false
    var identifier = ""
    var action: (() -> Void)?

    var body: some View {
        if let status {
            ViewThatFits(in: .horizontal) {
                row(trailing: status, subtitle: nil)
                row(trailing: nil, subtitle: status)
            }
        } else {
            row(trailing: nil, subtitle: nil)
        }
    }

    private func row(trailing: String?, subtitle: String?) -> some View {
        ItmoRow(
            title: title, subtitle: subtitle, symbol: symbol, tone: tone, trailing: trailing, chevron: chevron,
            action: action
        )
        .accessibilityIdentifier(identifier)
    }
}

/// A small tonal button for the end of an `ItmoActionsRow` (`me_gate_fix` on a row that needs the server): a 32 pt
/// capsule to the eye inside a full touch target, one line.
struct ItmoRowButton: View {
    let title: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            Text(verbatim: title)
                .font(.itmo(.labelLarge, emphasized: true))
                .foregroundStyle(ItmoColor.primary)
                .lineLimit(1)
                .padding(.horizontal, ItmoSpacing.content)
                .frame(minHeight: 32)
                .background(ItmoColor.primary.opacity(0.15), in: .capsule)
                .frame(minHeight: ItmoMetrics.touchTarget)
                .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}
