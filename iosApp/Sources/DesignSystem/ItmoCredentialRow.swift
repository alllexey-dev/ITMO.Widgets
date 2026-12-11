import SwiftUI
import UniformTypeIdentifiers

/// A row of an `ItmoListGroup` that shows a value to read or copy (a login, a password): the label over the value,
/// with the value's buttons (`ItmoCredentialRowButton`) at the end. A hidden value (`String.itmoHiddenValue` instead of a
/// secret) is not read out.
struct ItmoCredentialRow<Buttons: View>: View {
    let label: String
    let value: String
    var hidden = false
    @ViewBuilder var buttons: () -> Buttons

    var body: some View {
        HStack(spacing: ItmoSpacing.compact) {
            VStack(alignment: .leading, spacing: 2) {
                Text(verbatim: label).font(.itmo(.bodyMedium)).foregroundStyle(.secondary)
                Text(verbatim: value)
                    .font(.itmo(.bodyLarge).monospacedDigit())
                    .textSelection(.enabled)
                    .accessibilityHidden(hidden)
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            buttons()
        }
        .padding(.horizontal, ItmoSpacing.screenMargin)
        .padding(.vertical, 10)
    }
}

extension ItmoCredentialRow where Buttons == EmptyView {
    init(label: String, value: String) {
        self.init(label: label, value: value, buttons: { EmptyView() })
    }
}

/// An icon button of an `ItmoCredentialRow` (show, hide, copy), named by `label` for VoiceOver.
struct ItmoCredentialRowButton: View {
    let symbol: AppSymbol
    let label: String
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            symbol.image.foregroundStyle(ItmoColor.primary).frame(width: 44, height: 44)
        }
        .buttonStyle(.plain)
        .accessibilityLabel(Text(verbatim: label))
    }
}

extension String {
    /// The same eight dots for every hidden value, so the row does not tell its length.
    static let itmoHiddenValue = "••••••••"
}

/// Copies of the values such rows show.
enum ItmoPasteboard {
    /// Puts `text` on the pasteboard; a secret stays on this device and leaves the pasteboard after two minutes.
    static func copy(_ text: String, secret: Bool) {
        let options: [UIPasteboard.OptionsKey: Any] = secret
            ? [.localOnly: true, .expirationDate: Date().addingTimeInterval(120)]
            : [:]
        UIPasteboard.general.setItems([[UTType.plainText.identifier: text]], options: options)
    }
}
