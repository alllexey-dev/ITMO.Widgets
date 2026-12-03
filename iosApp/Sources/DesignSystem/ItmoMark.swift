import SwiftUI

/// The app mark, drawn on whatever is behind it: a dot, two arcs and a circle on a 2 x 2 grid in a 108 x 108 box,
/// the geometry of the app icon (docs/design.md, System surfaces). The colours are the mark's own, lighter in the
/// dark appearance so the blue stays apart from the surface.
struct ItmoMark: View {
    var body: some View {
        GeometryReader { proxy in
            let unit = min(proxy.size.width, proxy.size.height) / Self.box
            ZStack {
                disc(Color(light: 0xEE215B, dark: 0xFF4F7F), at: 36, unit: unit)
                MarkArc(center: CGPoint(x: 63, y: 45), start: .degrees(-90))
                    .stroke(Color(light: 0xF7B500, dark: 0xF7B500), style: Self.stroke(unit))
                MarkArc(center: CGPoint(x: 45, y: 63), start: .degrees(90))
                    .stroke(Color(light: 0x22B217, dark: 0x3CCB31), style: Self.stroke(unit))
                disc(Color(light: 0x1846C7, dark: 0x4C78F0), at: 72, unit: unit)
            }
            .frame(width: Self.box * unit, height: Self.box * unit)
            .position(x: proxy.size.width / 2, y: proxy.size.height / 2)
        }
        .aspectRatio(1, contentMode: .fit)
    }

    private func disc(_ color: Color, at centre: CGFloat, unit: CGFloat) -> some View {
        Circle()
            .fill(color)
            .frame(width: 2 * Self.discRadius * unit, height: 2 * Self.discRadius * unit)
            .position(x: centre * unit, y: centre * unit)
    }

    private static func stroke(_ unit: CGFloat) -> StrokeStyle {
        StrokeStyle(lineWidth: arcWidth * unit, lineCap: .round)
    }

    fileprivate static let box: CGFloat = 108
    fileprivate static let arcRadius: CGFloat = 18
    private static let discRadius: CGFloat = 14
    private static let arcWidth: CGFloat = 12
}

/// A quarter of a ring around `center` of the mark's box, clockwise on screen from `start`.
private struct MarkArc: Shape {
    let center: CGPoint
    let start: Angle

    func path(in rect: CGRect) -> Path {
        let unit = min(rect.width, rect.height) / ItmoMark.box
        var path = Path()
        path.addArc(
            center: CGPoint(x: center.x * unit, y: center.y * unit),
            radius: ItmoMark.arcRadius * unit,
            startAngle: start,
            endAngle: start + .degrees(90),
            clockwise: false
        )
        return path
    }
}
