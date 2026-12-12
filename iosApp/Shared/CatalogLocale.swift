import Foundation

enum CatalogLocale {
    static func language(in bundle: Bundle = .main) -> String {
        if bundle.bundleURL.pathExtension == "lproj" {
            return bundle.bundleURL.deletingPathExtension().lastPathComponent
        }
        return bundle.preferredLocalizations.first(where: { $0 != "Base" }) ?? bundle.developmentLocalization ?? "ru"
    }

    static func locale(in bundle: Bundle = .main) -> Locale {
        Locale(identifier: language(in: bundle))
    }
}
