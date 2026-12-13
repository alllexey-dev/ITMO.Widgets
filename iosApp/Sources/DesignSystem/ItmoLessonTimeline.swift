import SwiftUI

/// One row of an `ItmoLessonTimeline`, computed by the shared presentation (`core/lesson/LessonTimelines`): a lesson
/// with the elapsed share of the rail under its dot (the lesson and the short break after it) and whether the rail
/// above it is reached, a lesson that is over folded into one quiet line on the passed rail (its start in minutes,
/// "Physics · 331", its type's dot, struck through when cancelled), a gap of an hour or more with its label ("a 2 h
/// 10 min window") and its elapsed share, or the last row, where the day's lessons end: the time in minutes, whether
/// the day got there, a label on today.
enum ItmoTimelineRow: Identifiable {
    case lesson(ItmoLesson, progress: CGFloat, reached: Bool)
    case brief(id: String, start: Int, text: String, type: ItmoLessonType, cancelled: Bool)
    case gap(id: String, label: String, progress: CGFloat)
    case end(time: Int, reached: Bool, label: String?)

    var id: String {
        switch self {
        case let .lesson(lesson, _, _): lesson.id
        case let .brief(id, _, _, _, _): id
        case let .gap(id, _, _): id
        case .end: "end"
        }
    }
}

/// A lesson row's own button under its lines (Today's way to the room, "join"): `title` with `symbol`,
/// filled when `prominent`, else tonal. It is a control beside the row's own, never inside it; VoiceOver has it as a
/// named action of the lesson.
struct ItmoTimelineAction {
    let title: String
    let symbol: AppSymbol
    var prominent = false
    let perform: () -> Void
}

/// The lessons of one day on a time rail, the app's only day list (a single lesson is an `ItmoLessonCard`): the time
/// column, a rail with a dot per lesson in its type colour and the lesson's details. Done lessons are dimmed and
/// adjacent current lessons share a tint with a divider and separate times left. An end row closes the rail with the
/// time the day ends, which the lesson above it leaves out. `showsNow` puts the now marker where
/// the elapsed part ends inside the current lesson or gap (today), another day shows none. With `onLesson` every
/// lesson is a button that reports its index in `rows` (the lesson sheet); `action` gives a lesson row its own button.
/// Brief rows are not targets: they are shorter than one, and the lesson's sheet is in the schedule.
struct ItmoLessonTimeline: View {
    let rows: [ItmoTimelineRow]
    var showsNow = false
    // Before `onLesson`, so a trailing closure stays the lesson's tap.
    var action: ((Int) -> ItmoTimelineAction?)?
    var onLesson: ((Int) -> Void)?

    var body: some View {
        let lessons = rows.indices.filter { if case .lesson = rows[$0] { true } else { false } }
        // The rail starts at the first dot, a brief one included.
        let firstDot = rows.indices.first {
            switch rows[$0] {
            case .lesson, .brief: true
            default: false
            }
        }
        let end: Int? = if case let .end(time, _, _) = rows.last { time } else { nil }
        VStack(alignment: .leading, spacing: 0) {
            ForEach(rows.indices, id: \.self) { index in
                switch rows[index] {
                case let .brief(_, start, text, type, cancelled):
                    TimelineBrief(
                        start: start, text: text, type: type, cancelled: cancelled,
                        first: index == firstDot, last: index == rows.count - 1
                    )
                case let .gap(_, label, progress):
                    TimelineGap(text: label, progress: progress, marker: showsNow)
                case let .end(time, reached, label):
                    TimelineEnd(time: time, reached: reached, label: label)
                case let .lesson(lesson, progress, reached):
                    let button = action?(index)
                    let row = TimelineLessonRow(
                        lesson: lesson, first: index == firstDot, last: index == lessons.last && end == nil,
                        // The mark right under the last lesson says this time.
                        showsEnd: !(index == lessons.last && lesson.end == end), reached: reached,
                        progress: progress, marker: showsNow,
                        joinsPrevious: lesson.phase == .now && isCurrentLesson(at: index - 1),
                        joinsNext: lesson.phase == .now && isCurrentLesson(at: index + 1),
                        action: button
                    )
                    if let onLesson, let button {
                        // The row's own button stays a control of its own: the row is a tap target around it.
                        row.contentShape(.rect)
                            .onTapGesture { onLesson(index) }
                            .accessibilityAddTraits(.isButton)
                            .accessibilityAction { onLesson(index) }
                            .accessibilityAction(named: Text(verbatim: button.title), button.perform)
                            .accessibilityIdentifier("timeline.lesson.\(lesson.id)")
                    } else if let onLesson {
                        Button { onLesson(index) } label: { row.contentShape(.rect) }
                            .buttonStyle(.plain)
                            .accessibilityIdentifier("timeline.lesson.\(lesson.id)")
                    } else if let button {
                        row.accessibilityAction(named: Text(verbatim: button.title), button.perform)
                    } else {
                        row
                    }
                }
            }
        }
    }

    private func isCurrentLesson(at index: Int) -> Bool {
        guard rows.indices.contains(index), case let .lesson(lesson, _, _) = rows[index] else { return false }
        return lesson.phase == .now
    }
}

private enum Rail {
    static let width: CGFloat = 24
    static let passed = ItmoColor.primary
    static let ahead = Color(.separator)
    /// The screen and the kit sheet, which the dots cut the rail with.
    static let under = Color(.systemGroupedBackground)

    /// A stretch from `top` to `bottom`: elapsed up to `progress`, the now marker at the split when `marker`.
    static func draw(
        _ context: GraphicsContext, _ size: CGSize, _ top: CGFloat, _ bottom: CGFloat, _ progress: CGFloat,
        marker: Bool, dashed: Bool = false, startDotRadius: CGFloat = 0
    ) {
        let x = size.width / 2
        let lineWidth: CGFloat = 2
        let radius: CGFloat = 5
        // Keep the entire marker inside the canvas and clear of the lesson dot as the rail advances into this row.
        let markerTop = top + startDotRadius + radius + lineWidth
        let markerBottom = bottom - radius
        let showMarker = marker && progress > 0 && progress < 1 && markerTop <= markerBottom
        let elapsed = top + (bottom - top) * progress
        let split = showMarker ? min(max(elapsed, markerTop), markerBottom) : elapsed
        let style = StrokeStyle(lineWidth: lineWidth, dash: dashed ? [3, 3] : [])
        func line(_ from: CGFloat, _ to: CGFloat, _ color: Color) {
            guard to > from else { return }
            var path = Path()
            path.move(to: CGPoint(x: x, y: from))
            path.addLine(to: CGPoint(x: x, y: to))
            context.stroke(path, with: .color(color), style: style)
        }
        line(top, split, passed)
        line(split, bottom, ahead)
        if showMarker {
            dot(context, CGPoint(x: x, y: split), radius, passed)
            dot(context, CGPoint(x: x, y: split), 2, under)
        }
    }

    static func dot(_ context: GraphicsContext, _ center: CGPoint, _ radius: CGFloat, _ color: Color) {
        let rect = CGRect(x: center.x - radius, y: center.y - radius, width: 2 * radius, height: 2 * radius)
        context.fill(Path(ellipseIn: rect), with: .color(color))
    }
}

private struct TimelineLessonRow: View {
    let lesson: ItmoLesson
    let first: Bool
    let last: Bool
    let showsEnd: Bool
    let reached: Bool
    let progress: CGFloat
    let marker: Bool
    let joinsPrevious: Bool
    let joinsNext: Bool
    var action: ItmoTimelineAction?

    @ScaledMetric(relativeTo: .subheadline) private var timeColumn = ItmoLessonTimes.column
    /// The dot sits on the first line of the start time.
    @ScaledMetric(relativeTo: .subheadline) private var dotY: CGFloat = 19

    var body: some View {
        let now = lesson.phase == .now
        let dotRing: CGFloat = now ? 9 : 7
        // A row joined to the one above starts its text lower (the divider's inset), so its dot and time follow it.
        let shift = joinsPrevious ? ItmoSpacing.content - ItmoSpacing.compact : 0
        let dotY = dotY + shift
        let done = lesson.phase == .done
        HStack(alignment: .top, spacing: 0) {
            ItmoLessonTimes(lesson: lesson, showsEnd: showsEnd)
                .frame(width: timeColumn, alignment: .leading)
                .padding(.top, 10 + shift)
                .opacity(done ? 0.6 : 1)
            Canvas { context, size in
                if !first { Rail.draw(context, size, 0, dotY, reached ? 1 : 0, marker: false) }
                Rail.draw(
                    context, size, dotY, last ? size.height - 6 : size.height, progress,
                    marker: marker, startDotRadius: dotRing
                )
                let center = CGPoint(x: size.width / 2, y: dotY)
                if lesson.cancelled {
                    let ring = CGRect(x: center.x - 5, y: center.y - 5, width: 10, height: 10)
                    context.stroke(Path(ellipseIn: ring), with: .color(lesson.type.color), lineWidth: 2)
                } else {
                    Rail.dot(context, center, dotRing, Rail.under)
                    Rail.dot(context, center, now ? 7 : 5, lesson.type.color.opacity(done ? 0.5 : 1))
                }
            }
            .frame(width: Rail.width)
            .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: ItmoSpacing.related) {
                ItmoLessonDetails(lesson: lesson)
                if let remaining = lesson.remaining {
                    HStack(spacing: ItmoSpacing.content) {
                        ProgressView(value: Double(lesson.elapsed ?? 0))
                            .tint(ItmoColor.primary)
                            .accessibilityHidden(true)
                        Text(verbatim: remaining)
                            .font(.itmo(.labelMedium, emphasized: true))
                            .foregroundStyle(ItmoColor.primary)
                            .monospacedDigit()
                    }
                }
                if !joinsPrevious, !joinsNext, let overlapNote = lesson.overlapNote {
                    Text(verbatim: overlapNote).font(.itmo(.labelMedium)).foregroundStyle(.secondary)
                }
                if let changeNote = lesson.changeNote {
                    HStack(spacing: 6) {
                        AppSymbol.history.image.foregroundStyle(ItmoTone.warn.color).accessibilityHidden(true)
                        Text(verbatim: changeNote).foregroundStyle(.secondary)
                    }
                    .font(.itmo(.labelMedium))
                }
                if let action {
                    TimelineActionButton(action: action)
                        // VoiceOver has it as the lesson's named action.
                        .accessibilityHidden(true)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, ItmoSpacing.content)
            .padding(.top, joinsPrevious ? ItmoSpacing.content : ItmoSpacing.compact)
            .padding(.bottom, joinsNext ? ItmoSpacing.content : ItmoSpacing.compact)
            .overlay(alignment: .bottom) {
                if joinsNext {
                    Rectangle()
                        .fill(ItmoColor.primary.opacity(0.2))
                        .frame(height: 1)
                        .padding(.horizontal, ItmoSpacing.content)
                        .accessibilityHidden(true)
                        .allowsHitTesting(false)
                }
            }
            .background { currentBackground }
            .opacity(done ? 0.6 : 1)
            .padding(.leading, ItmoSpacing.related)
            .padding(.bottom, joinsNext ? 0 : 6)
        }
        .fixedSize(horizontal: false, vertical: true)
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder
    private var currentBackground: some View {
        if lesson.phase == .now {
            let tint = ItmoColor.primary.opacity(0.14)
            let radius: CGFloat = 20
            if joinsPrevious || joinsNext {
                UnevenRoundedRectangle(
                    topLeadingRadius: joinsPrevious ? 0 : radius,
                    bottomLeadingRadius: joinsNext ? 0 : radius,
                    bottomTrailingRadius: joinsNext ? 0 : radius,
                    topTrailingRadius: joinsPrevious ? 0 : radius
                )
                .fill(tint)
            } else {
                RoundedRectangle(cornerRadius: radius).fill(tint)
            }
        }
    }
}

/// A row's own button: a 32 pt capsule to the eye inside a full touch target, one line, filled or tonal. Where the
/// line is too narrow (a large text size) the symbol goes first, then the title ends in an ellipsis.
private struct TimelineActionButton: View {
    let action: ItmoTimelineAction

    var body: some View {
        Button(action: action.perform) {
            ViewThatFits(in: .horizontal) {
                Label {
                    Text(verbatim: action.title).lineLimit(1).fixedSize()
                } icon: {
                    action.symbol.image
                }
                Text(verbatim: action.title).lineLimit(1)
            }
            .font(.itmo(.labelLarge, emphasized: true))
            .foregroundStyle(action.prominent ? ItmoColor.onPrimary : ItmoColor.primary)
            .padding(.horizontal, ItmoSpacing.content)
            .frame(minHeight: 32)
            .background(action.prominent ? ItmoColor.primary : ItmoColor.primary.opacity(0.15), in: .capsule)
            .frame(minHeight: ItmoMetrics.touchTarget)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

/// A lesson that is over in one quiet line: its start, the rail in the passed colour through a small dot in its type's
/// colour, "Physics · 331".
private struct TimelineBrief: View {
    let start: Int
    let text: String
    let type: ItmoLessonType
    let cancelled: Bool
    let first: Bool
    let last: Bool

    @ScaledMetric(relativeTo: .subheadline) private var timeColumn = ItmoLessonTimes.column

    var body: some View {
        HStack(spacing: 0) {
            Text(verbatim: itmoClockTime(start))
                .font(.itmo(.labelMedium))
                .foregroundStyle(.secondary)
                .monospacedDigit()
                .frame(width: timeColumn, alignment: .leading)
            Canvas { context, size in
                let center = CGPoint(x: size.width / 2, y: size.height / 2)
                Rail.draw(context, size, first ? center.y : 0, last ? center.y : size.height, 1, marker: false)
                Rail.dot(context, center, 6, Rail.under)
                Rail.dot(context, center, 4, type.color.opacity(0.5))
            }
            .frame(width: Rail.width)
            .accessibilityHidden(true)
            Text(verbatim: text)
                .font(.itmo(.bodyMedium))
                .foregroundStyle(.secondary)
                .strikethrough(cancelled)
                .lineLimit(1)
                .padding(.leading, ItmoSpacing.group)
            Spacer(minLength: 0)
        }
        .frame(minHeight: 32)
        .accessibilityElement(children: .combine)
    }
}

/// A line under an `ItmoLessonTimeline` that leads on ("Tomorrow 2 classes, from 10:00, 1404"): `symbol` in the
/// rail's column, the text where the lessons' lines start, a chevron; the whole line is the button.
struct ItmoTimelineLink: View {
    let text: String
    let symbol: AppSymbol
    let action: () -> Void

    @ScaledMetric(relativeTo: .subheadline) private var timeColumn = ItmoLessonTimes.column

    var body: some View {
        Button(action: action) {
            HStack(spacing: 0) {
                Spacer().frame(width: timeColumn)
                symbol.image
                    .font(.itmo(.bodyMedium))
                    .foregroundStyle(.secondary)
                    .frame(width: Rail.width)
                    .accessibilityHidden(true)
                Text(verbatim: text)
                    .font(.itmo(.bodyMedium, emphasized: true))
                    .multilineTextAlignment(.leading)
                    .padding(.leading, ItmoSpacing.group)
                Spacer(minLength: ItmoSpacing.compact)
                AppSymbol.chevronRight.image
                    .font(.itmo(.bodySmall, emphasized: true))
                    .foregroundStyle(.tertiary)
                    .accessibilityHidden(true)
            }
            .frame(minHeight: ItmoMetrics.touchTarget)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
    }
}

private struct TimelineGap: View {
    let text: String
    let progress: CGFloat
    let marker: Bool

    @ScaledMetric(relativeTo: .subheadline) private var timeColumn = ItmoLessonTimes.column

    var body: some View {
        HStack(spacing: 0) {
            Spacer().frame(width: timeColumn)
            Canvas { context, size in
                Rail.draw(context, size, 0, size.height, progress, marker: marker, dashed: true)
            }
            .frame(width: Rail.width)
            .accessibilityHidden(true)
            Text(verbatim: text)
                .font(.itmo(.labelMedium))
                .foregroundStyle(.secondary)
                .padding(.leading, ItmoSpacing.group)
            Spacer()
        }
        .frame(minHeight: 30)
    }
}

private struct TimelineEnd: View {
    let time: Int
    let reached: Bool
    let label: String?

    @ScaledMetric(relativeTo: .subheadline) private var timeColumn = ItmoLessonTimes.column

    var body: some View {
        HStack(spacing: 0) {
            Text(verbatim: itmoClockTime(time))
                .font(.itmo(.labelMedium))
                .foregroundStyle(.secondary)
                .monospacedDigit()
                .frame(width: timeColumn, alignment: .leading)
            Canvas { context, size in
                let color = reached ? Rail.passed : Rail.ahead
                let center = CGPoint(x: size.width / 2, y: size.height / 2)
                var path = Path()
                path.move(to: CGPoint(x: center.x, y: 0))
                path.addLine(to: CGPoint(x: center.x, y: center.y - 4))
                path.addEllipse(in: CGRect(x: center.x - 4, y: center.y - 4, width: 8, height: 8))
                context.stroke(path, with: .color(color), lineWidth: 2)
            }
            .frame(width: Rail.width)
            .accessibilityHidden(true)
            if let label {
                Text(verbatim: label)
                    .font(.itmo(.labelMedium))
                    .foregroundStyle(.secondary)
                    .padding(.leading, ItmoSpacing.group)
            }
            Spacer(minLength: 0)
        }
        .frame(minHeight: 28)
        .accessibilityElement(children: .combine)
    }
}
