import Foundation

/// The app's light/dark choice is device-wide and independent of the per-widget palettes and session snapshots.
enum WidgetThemeMode: String, Codable {
    case system, light, dark

    private static let version = 1
    // Hidden so AppGroupSessionDataCleaner preserves this device preference when the account changes.
    private static let file = AppGroupSnapshot.fileName(".widget-theme", version: version)

    static func read(fromContainer container: URL?) -> Self {
        AppGroupSnapshot.read(Self.self, file: file, maxVersion: version, in: container) ?? .system
    }

    /// Returns true only after a changed preference is visible to the extension.
    func writeIfChanged(in container: URL) throws -> Bool {
        guard self != Self.read(fromContainer: container) else { return false }
        try AppGroupSnapshot.write(self, file: Self.file, version: Self.version, in: container)
        return true
    }
}
