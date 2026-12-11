import SwiftUI

// Filters and pickers of a list (docs/design.md, SwiftUI screens): the search field, filter chips, the week strip,
// a switch row of a group and the places taken. Texts reach the kit resolved.

/// One filter chip: the label, an optional quiet count, selected with a check.
struct ItmoChip: Hashable {
    let label: String
    var selected = false
    var count: Int?
}

/// Filter chips: a row that scrolls sideways, or lines that wrap (a filter set in a sheet). `tap` gets the index.
struct ItmoChips: View {
    let chips: [ItmoChip]
    var wrap = false
    let tap: (Int) -> Void

    var body: some View {
        if wrap {
            ItmoFlow(spacing: ItmoSpacing.compact) { buttons }
        } else {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: ItmoSpacing.compact) { buttons }
                    .padding(.horizontal, ItmoKit.margin)
            }
            .padding(.horizontal, -ItmoKit.margin)
        }
    }

    private var buttons: some View {
        ForEach(chips.indices, id: \.self) { index in
            let chip = chips[index]
            Button { tap(index) } label: {
                HStack(spacing: ItmoSpacing.related) {
                    if chip.selected { AppSymbol.check.image.font(.itmo(.labelSmall, emphasized: true)) }
                    Text(verbatim: chip.label)
                    if let count = chip.count {
                        Text(verbatim: "\(count)").foregroundStyle(.secondary).monospacedDigit()
                    }
                }
                .font(.itmo(.labelLarge))
                .padding(.horizontal, ItmoSpacing.content)
                .padding(.vertical, ItmoSpacing.compact)
                .foregroundStyle(chip.selected ? ItmoColor.primary : Color.primary)
                .background(chip.selected ? ItmoColor.primary.opacity(0.14) : Color(.tertiarySystemFill), in: .capsule)
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(chip.selected ? .isSelected : [])
        }
    }
}

/// The search of a list in its content: the magnifier, the field, a clear button while there is a query and an
/// optional trailing action (more filters) with a badge of what it narrows.
struct ItmoSearchField: View {
    let placeholder: String
    @Binding var query: String
    var clearLabel: String
    var action: (symbol: AppSymbol, label: String, badge: Int, run: () -> Void)?

    var body: some View {
        HStack(spacing: ItmoSpacing.compact) {
            AppSymbol.search.image.foregroundStyle(.secondary).accessibilityHidden(true)
            TextField(text: $query, prompt: Text(verbatim: placeholder)) { Text(verbatim: placeholder) }
                .textFieldStyle(.plain)
                .submitLabel(.search)
            if !query.isEmpty {
                Button { query = "" } label: { AppSymbol.close.image.foregroundStyle(.secondary) }
                    .buttonStyle(.borderless)
                    .accessibilityLabel(Text(verbatim: clearLabel))
            }
            if let action {
                Button(action: action.run) {
                    action.symbol.image
                        .overlay(alignment: .topTrailing) {
                            if action.badge > 0 {
                                Text(verbatim: "\(action.badge)")
                                    .font(.itmo(.labelSmall, emphasized: true))
                                    .foregroundStyle(.white)
                                    .padding(.horizontal, 4)
                                    .frame(minWidth: 16, minHeight: 16)
                                    .background(ItmoColor.error, in: .capsule)
                                    .offset(x: 9, y: -7)
                            }
                        }
                        .frame(minWidth: 44, minHeight: 44)
                }
                .buttonStyle(.borderless)
                .itmoTint()
                .accessibilityLabel(Text(verbatim: action.label))
                .accessibilityValue(Text(verbatim: action.badge > 0 ? "\(action.badge)" : ""))
            }
        }
        .font(.itmo(.bodyLarge))
        .padding(.leading, ItmoSpacing.content)
        .padding(.trailing, action == nil ? ItmoSpacing.content : ItmoSpacing.related)
        .frame(minHeight: 44)
        .background(Color(.tertiarySystemFill), in: .capsule)
    }
}

struct ItmoWeekDot: Hashable {
    let type: ItmoLessonType?
    let changed: Bool
}

/// Up to five dots in order, or plain dots for a count-only strip.
struct ItmoWeekDay: Hashable {
    let id: String
    let weekday: String
    let number: String
    var lessons = 0
    var changed = false
    var today = false
    var past = false
    var selected = false
    /// What VoiceOver reads for the day.
    var label: String
    var dots: [ItmoWeekDot] = []
}

/// One week as seven equal targets; the selected day sits on the tint. Weeks page sideways in a paging scroll view.
/// The tint slides to a newly selected day on a spring (M3's default spatial one) and the colours crossfade; a week
/// that gains or loses the selection fades it in place. Reduce Motion turns the motion off.
struct ItmoWeekStrip: View {
    let days: [ItmoWeekDay]
    let tap: (Int) -> Void

    @Namespace private var indicator
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        HStack(spacing: ItmoSpacing.related) {
            ForEach(days.indices, id: \.self) { index in
                let day = days[index]
                Button { tap(index) } label: {
                    VStack(spacing: 2) {
                        Text(verbatim: day.weekday).font(.itmo(.labelMedium))
                        Text(verbatim: day.number)
                            .font(.itmo(.titleLarge, emphasized: day.today || day.selected))
                            .monospacedDigit()
                        HStack(spacing: 2) {
                            let lessonCount = day.dots.isEmpty ? day.lessons : day.dots.count
                            let dots = max(min(lessonCount, 5), day.changed ? 1 : 0)
                            ForEach(0..<dots, id: \.self) { index in
                                let lesson = day.dots.indices.contains(index) ? day.dots[index] : nil
                                let type = lesson?.type
                                let warn = lesson?.changed ?? (day.changed && index == dots - 1)
                                Circle()
                                    .fill(dotColor(day, type: type, warn: warn))
                                    .overlay {
                                        if warn && type != nil {
                                            Circle().strokeBorder(ItmoTone.warn.color, lineWidth: 0.75)
                                        }
                                    }
                                    .frame(width: 4, height: 4)
                            }
                        }
                        .frame(height: 5)
                    }
                    .lineLimit(1)
                    .minimumScaleFactor(0.7)
                    .foregroundStyle(color(day))
                    .frame(maxWidth: .infinity, minHeight: 44)
                    .padding(.vertical, ItmoSpacing.compact)
                    .background {
                        if day.selected {
                            RoundedRectangle(cornerRadius: 16)
                                .fill(ItmoColor.primary)
                                .matchedGeometryEffect(id: "selection", in: indicator)
                        }
                    }
                    .contentShape(.rect)
                }
                .buttonStyle(.plain)
                .accessibilityLabel(Text(verbatim: day.label))
                .accessibilityAddTraits(day.selected ? .isSelected : [])
                .accessibilityIdentifier("kit.weekDay.\(day.id)")
            }
        }
        // Stiffness 380 and damping 0.8 of M3's default spatial spring: response 2 pi / sqrt(380).
        .animation(reduceMotion ? nil : .spring(response: 0.32, dampingFraction: 0.8), value: days.firstIndex(where: \.selected))
    }

    private func dotColor(_ day: ItmoWeekDay, type: ItmoLessonType?, warn: Bool) -> Color {
        if let type {
            if day.selected { return type.color.mix(with: ItmoColor.onPrimary, by: 0.45) }
            return day.past ? type.color.opacity(0.65) : type.color
        }
        if warn { return ItmoTone.warn.color }
        return day.selected ? ItmoColor.onPrimary : ItmoColor.primary.opacity(day.past ? 0.4 : 0.8)
    }

    private func color(_ day: ItmoWeekDay) -> Color {
        if day.selected { return ItmoColor.onPrimary }
        if day.today { return ItmoColor.primary }
        return day.past ? Color.primary.opacity(0.65) : .primary
    }
}

/// A row of a group with a trailing switch; the whole row toggles. The symbol sits in a tile of `tone`, or bare in the
/// primary colour without one, as in `ItmoRow`.
struct ItmoSwitchRow: View {
    let title: String
    var subtitle: String?
    var symbol: AppSymbol?
    var tone: ItmoTone?
    var enabled = true
    @Binding var isOn: Bool

    var body: some View {
        Toggle(isOn: $isOn) {
            HStack(spacing: ItmoSpacing.content) {
                if let symbol {
                    ItmoRowIcon(symbol: symbol, tone: tone)
                }
                VStack(alignment: .leading, spacing: 1) {
                    Text(verbatim: title).font(.itmo(.bodyLarge))
                    if let subtitle {
                        Text(verbatim: subtitle).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
                    }
                }
            }
        }
        .disabled(!enabled)
        .itmoTint()
        .padding(.horizontal, ItmoKit.padding)
        .padding(.vertical, 11)
        .frame(minHeight: 52)
    }
}

/// Places taken: a bar and "22 of 24", both in the tone. The text keeps its width; the bar takes up to 88 pt of what
/// is left, down to 44 pt in a tight row.
struct ItmoOccupancy: View {
    let text: String
    let share: Double
    let tone: ItmoTone

    @Environment(\.itmoTrack) private var track

    var body: some View {
        HStack(spacing: 6) {
            Capsule()
                .fill(track)
                .frame(minWidth: 44, maxWidth: 88)
                .frame(height: 6)
                .overlay(alignment: .leading) {
                    GeometryReader { bar in
                        Capsule().fill(tone.color).frame(width: bar.size.width * min(max(share, 0), 1))
                    }
                }
                .accessibilityHidden(true)
            Text(verbatim: text).font(.itmo(.labelMedium, emphasized: true)).foregroundStyle(tone.color).monospacedDigit()
                .fixedSize()
        }
    }
}
