@testable import ITMOWidgets
import Shared
import XCTest

/// Connected clients, the university websites and the update offer on the app's graph: the ViewModels resolve with
/// their Koin parameters, the browser keeps only official pages inside, and the offer never checks without an App
/// Store ID.
@MainActor
final class AccountTests: XCTestCase {
    // MARK: Connected clients

    func testPairingViewModelResolvesWithAnEmptyField() {
        let store = ScreenViewModelStore()
        defer { store.clear() }
        let model = store.resolve(type: PairingViewModel.self, parameters: ConnectionsIosParameters.shared.pairing())

        let state = (model as? PairingViewModel)?.uiState.value
        XCTAssertEqual((state as? PairingUiStateInput)?.text, "")
    }

    func testConnectionViewModelResolvesWithItsId() {
        let store = ScreenViewModelStore()
        defer { store.clear() }
        let parameters = ConnectionsIosParameters.shared.connection(id: "0190f1a2-3b4c-7d5e-8f60-718293a4b5c6")

        XCTAssertTrue(store.resolve(type: ConnectedClientViewModel.self, parameters: parameters) is ConnectedClientViewModel)
        XCTAssertTrue(store.resolve(type: DevicesViewModel.self) is DevicesViewModel)
        XCTAssertNotNil(IosKoin.shared.get(protocol: DeviceUnlock.self) as? DeviceUnlock)
    }

    func testPairingIsASheetPerLinkAndDevicesAndClientsArePushed() {
        XCTAssertEqual(target(AppRoutes.Pairing(link: nil, appLink: false)), .swiftUISheet)
        XCTAssertEqual(target(AppRoutes.Devices.shared), .swiftUI)
        XCTAssertEqual(target(AppRoutes.Connection(id: "0190f1a2-3b4c-7d5e-8f60-718293a4b5c6")), .swiftUI)
        let sheet = ShellSheet.route(ShellDestination(AppRoutes.Pairing(link: "https://example.com/pair#a", appLink: false)))
        XCTAssertEqual(sheet.id, .route(ShellDestination(AppRoutes.Pairing(link: "https://example.com/pair#a", appLink: false))))
        XCTAssertNotEqual(sheet.id, ShellSheet.route(ShellDestination(AppRoutes.Pairing(link: nil, appLink: false))).id)
    }

    // MARK: My contacts

    func testMyContactsViewModelsResolveAndTheEditorIsASheet() {
        let store = ScreenViewModelStore()
        defer { store.clear() }

        XCTAssertTrue(store.resolve(type: MyContactsViewModel.self) is MyContactsViewModel)
        XCTAssertTrue(store.resolve(type: MyContactEditorViewModel.self) is MyContactEditorViewModel)
        XCTAssertEqual(target(AppRoutes.MyContacts.shared), .swiftUI)
        XCTAssertEqual(target(AppRoutes.MyContactEditor(id: "1001")), .swiftUISheet)
    }

    func testAContactLineNamesItsKindAndKeepsItsValueOutOfTheDescription() {
        let row = MyContactRow(id: "1001", kind: .telegram, value: "anna_example")

        XCTAssertEqual(row.label.resolved, "Telegram")
        XCTAssertFalse(row.description.contains("anna_example"))
    }

    // MARK: University websites

    func testOfficialPagesLoadInside() {
        let pages = [
            "https://my.itmo.ru/", "https://my.itmo.ru/schedule", "https://id.itmo.ru/auth", "https://MY.ITMO.RU:443/",
            "https://isu.ifmo.ru/pls/apex/f?p=2143", "https://bars.itmo.ru/", "https://lms.tuxedo.se.ifmo.ru/",
        ]
        for page in pages {
            XCTAssertEqual(decision(page, mainFrame: true, gesture: false), .load, page)
            XCTAssertEqual(decision(page, mainFrame: false, gesture: false), .load, page)
        }
    }

    func testTheServicesListTheVtEntriesOnlyForAVtStudent() {
        let store = ScreenViewModelStore()
        defer { store.clear() }
        XCTAssertTrue(store.resolve(type: ItmoServicesViewModel.self) is ItmoServicesViewModel)

        func rows(vtStudent: Bool) -> [String] {
            ItmoServicesUiState(signInNeeded: false, vtStudent: vtStudent).more.map(\.id)
        }
        XCTAssertEqual(rows(vtStudent: false), ["bars", "helpdesk", "physics"])
        XCTAssertEqual(rows(vtStudent: true), ["bars", "helpdesk", "physics", "se", "se_lms"])
        XCTAssertTrue(ItmoSites.shared.isVtStudent(groupNames: ["M3205", " p3219"]))
        XCTAssertFalse(ItmoSites.shared.isVtStudent(groupNames: ["K3221"]))
        XCTAssertFalse(ItmoSites.shared.isVtStudent(groupNames: []))
        // The department's sites stay official pages for everyone; a site the list dropped is not one.
        XCTAssertEqual(decision("https://se.ifmo.ru/", mainFrame: true, gesture: false), .load)
        XCTAssertEqual(decision("https://lms.itmo.ru/", mainFrame: true, gesture: false), .block(showsError: true))
    }

    func testAnotherHttpsPageTheUserTappedOpensOutside() {
        let page = "https://itmo.ru/news"
        XCTAssertEqual(decision(page, mainFrame: true, gesture: true), .openExternally(URL(string: page)!))
    }

    func testRedirectsFramesAndOtherSchemesAreBlocked() {
        // A redirect (no gesture) never leaves; a blocked main frame shows the error, a frame does not.
        XCTAssertEqual(decision("https://itmo.ru/news", mainFrame: true, gesture: false), .block(showsError: true))
        XCTAssertEqual(decision("https://ads.example.com/", mainFrame: false, gesture: true), .block(showsError: false))
        for page in [
            "http://my.itmo.ru/", "https://user@my.itmo.ru/", "tel:+70000000000",
            "itms-apps://apps.apple.com/app/id1", "javascript:alert(1)",
        ] {
            XCTAssertEqual(decision(page, mainFrame: true, gesture: true), .block(showsError: true), page)
        }
        // Another port is not the official origin: a redirect there is blocked, a tap opens it outside.
        XCTAssertEqual(decision("https://my.itmo.ru:8443/", mainFrame: true, gesture: false), .block(showsError: true))
        XCTAssertEqual(ItmoWebDecision.of(url: nil, isMainFrame: true, userGesture: true), .block(showsError: true))
    }

    func testDesktopVersionIsRememberedPerSite() throws {
        let defaults = try XCTUnwrap(UserDefaults(suiteName: "ItmoWebDesktopSitesTests"))
        defaults.removePersistentDomain(forName: "ItmoWebDesktopSitesTests")
        ItmoWebDesktopSites.set("bars", true, in: defaults)
        ItmoWebDesktopSites.set("se", true, in: defaults)
        ItmoWebDesktopSites.set("bars", false, in: defaults)
        XCTAssertFalse(ItmoWebDesktopSites.contains("bars", in: defaults))
        XCTAssertTrue(ItmoWebDesktopSites.contains("se", in: defaults))
        XCTAssertFalse(ItmoWebDesktopSites.contains(nil, in: defaults))
    }

    func testThePageScriptsAreInstalledEachCheckingItsHost() {
        let browser = ItmoWebBrowser(url: "https://bars.itmo.ru/")
        let scripts = browser.webView.configuration.userContentController.userScripts
        XCTAssertEqual(scripts.count, ItmoWebScripts.shared.autoSignIn.count)
        XCTAssertTrue(scripts.allSatisfy { $0.source.contains("indexOf(location.host) < 0) return;") })
    }

    func testItmoWebIsASwiftUIScreenUnderTheNativeBar() {
        XCTAssertEqual(target(AppRoutes.ItmoWeb(url: "https://my.itmo.ru/")), .swiftUI)
        XCTAssertEqual(target(AppRoutes.ItmoServices.shared), .swiftUI)
    }

    func testTheBrowserStartsAtTheRoutesOfficialPageElseAtMyItmo() {
        XCTAssertEqual(ItmoWebBrowser(url: "https://isu.ifmo.ru/").pageURL, URL(string: "https://isu.ifmo.ru/"))
        XCTAssertEqual(ItmoWebBrowser(url: "https://example.com/").pageURL, URL(string: "https://my.itmo.ru/"))
        XCTAssertEqual(ItmoWebBrowser().pageURL, URL(string: "https://my.itmo.ru/"))
    }

    func testTheBarShowsThePageTitleElseTheSiteElseTheHost() {
        XCTAssertEqual(ItmoWebTitle.of(pageTitle: " Заявки ", host: "my.itmo.ru"), "Заявки")
        XCTAssertEqual(ItmoWebTitle.of(pageTitle: "", host: "my.itmo.ru"), "My ITMO")
        XCTAssertEqual(ItmoWebTitle.of(pageTitle: nil, host: "isu.itmo.ru"), "ИСУ")
        XCTAssertEqual(ItmoWebTitle.of(pageTitle: "\n", host: "id.itmo.ru"), "id.itmo.ru", "ITMO.ID is no site")
        XCTAssertEqual(ItmoWebTitle.of(pageTitle: nil, host: nil), "")
    }

    func testAFileIsWhatWebKitCannotShowOrAnAttachment() {
        XCTAssertTrue(ItmoWebDownload.isDownload(canShowMIMEType: false, contentDisposition: nil))
        XCTAssertTrue(ItmoWebDownload.isDownload(canShowMIMEType: true, contentDisposition: "attachment"))
        XCTAssertTrue(ItmoWebDownload.isDownload(canShowMIMEType: true, contentDisposition: "Attachment; filename=\"a.pdf\""))
        XCTAssertFalse(ItmoWebDownload.isDownload(canShowMIMEType: true, contentDisposition: "inline; filename=a.pdf"))
        XCTAssertFalse(ItmoWebDownload.isDownload(canShowMIMEType: true, contentDisposition: "attachments"))
        XCTAssertFalse(ItmoWebDownload.isDownload(canShowMIMEType: true, contentDisposition: nil))
    }

    func testAFileNameStaysInsideTheDirectory() {
        XCTAssertEqual(ItmoWebFiles.fileName(suggested: "Справка.pdf"), "Справка.pdf")
        XCTAssertEqual(ItmoWebFiles.fileName(suggested: "../../etc/passwd"), "passwd")
        XCTAssertEqual(ItmoWebFiles.fileName(suggested: "a\\b.txt"), "b.txt")
        XCTAssertEqual(ItmoWebFiles.fileName(suggested: ".hidden"), "hidden")
        XCTAssertEqual(ItmoWebFiles.fileName(suggested: "a:b.txt"), "a_b.txt")
        XCTAssertEqual(ItmoWebFiles.fileName(suggested: ".."), "file")
        XCTAssertEqual(ItmoWebFiles.fileName(suggested: ""), "file")
    }

    func testOnlyTheLastFileStays() throws {
        let directory = FileManager.default.temporaryDirectory.appendingPathComponent("web-files-test-\(UUID())")
        defer { ItmoWebFiles.clear(directory) }
        let first = try ItmoWebFiles.destination(suggested: "a.pdf", in: directory)
        try Data("a".utf8).write(to: first)
        let second = try ItmoWebFiles.destination(suggested: "b.pdf", in: directory)

        XCTAssertEqual(second, directory.appendingPathComponent("b.pdf"))
        XCTAssertEqual(try FileManager.default.contentsOfDirectory(atPath: directory.path), [])
        ItmoWebFiles.clear(directory)
        XCTAssertFalse(FileManager.default.fileExists(atPath: directory.path))
    }

    func testAPanelIsAnsweredOnce() {
        var answers: [Bool] = []
        let reply = ItmoWebReply(fallback: false) { answers.append($0) }
        reply.send(true)
        reply.send(false)
        XCTAssertEqual(answers, [true])
    }

    func testAPanelNobodyAnswersGetsItsFallback() {
        let answered = expectation(description: "fallback")
        var answers: [String?] = []
        var reply: ItmoWebReply<String?>? = ItmoWebReply(fallback: nil) {
            answers.append($0)
            answered.fulfill()
        }
        XCTAssertNotNil(reply)
        reply = nil
        wait(for: [answered], timeout: 2)
        XCTAssertEqual(answers, [nil])
    }

    // MARK: Update offer

    func testThisBuildOffersItsAppStorePage() {
        XCTAssertEqual(Bundle.main.object(forInfoDictionaryKey: "AppStoreID") as? String, "6838850366")
        XCTAssertEqual(AppUpdateOffer.storeURL(bundle: .main), URL(string: "https://apps.apple.com/app/id6838850366"))
    }

    func testAnAppStoreIdIsItsAppStorePage() {
        XCTAssertEqual(
            AppUpdateOffer.storeURL(appStoreId: "1234567890"),
            URL(string: "https://apps.apple.com/app/id1234567890")
        )
        XCTAssertNil(AppUpdateOffer.storeURL(appStoreId: nil))
        XCTAssertNil(AppUpdateOffer.storeURL(appStoreId: "$(APP_STORE_ID)"))
    }

    func testWithoutAStorePageTheOfferNeverReachesTheGate() async {
        var gates = 0
        let offer = AppUpdateOffer(storeURL: nil) { _ in
            gates += 1
            preconditionFailure("the gate is never built without a store page")
        }

        offer.check()
        await offer.follow()

        XCTAssertEqual(gates, 0)
        XCTAssertNil(offer.pending)
    }

    func testUpdateViewModelShowsTheOfferItIsOpenedWith() {
        let update = AppUpdate(
            installed: AppVersionName(raw: "2.3.0"),
            latest: AppVersionName(raw: "2.4.0"),
            note: "",
            unsupported: true
        )
        let store = ScreenViewModelStore()
        defer { store.clear() }
        let model = store.resolve(
            type: AppUpdateViewModel.self,
            parameters: AppUpdateIosParameters.shared.viewModel(update: update)
        ) as? AppUpdateViewModel

        let state = model?.uiState.value
        XCTAssertEqual(state?.installed, "2.3.0")
        XCTAssertEqual(state?.latest, "2.4.0")
        XCTAssertEqual(state?.unsupported, true)
    }

    // MARK: Helpers

    private func decision(_ page: String, mainFrame: Bool, gesture: Bool) -> ItmoWebDecision {
        ItmoWebDecision.of(url: URL(string: page), isMainFrame: mainFrame, userGesture: gesture)
    }

    private func target(_ route: any AppRoute) -> TargetKind {
        TargetKind(Routes.target(for: route))
    }

    /// `RouteTarget` without its view factories.
    private enum TargetKind: Equatable {
        case tab(ShellTab), gate, swiftUI, fullScreen, cover, sheet(ShellSheet), swiftUISheet, notOnIOS

        init(_ target: RouteTarget) {
            switch target {
            case let .tab(tab): self = .tab(tab)
            case .gate: self = .gate
            case .swiftUI: self = .swiftUI
            case .fullScreen: self = .fullScreen
            case .cover: self = .cover
            case let .sheet(sheet): self = .sheet(sheet)
            case .swiftUISheet: self = .swiftUISheet
            case .notOnIOS: self = .notOnIOS
            }
        }
    }
}
