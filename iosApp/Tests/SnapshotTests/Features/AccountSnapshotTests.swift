import Shared
import SnapshotTesting
import SwiftUI
import XCTest
@testable import ITMOWidgets

/// The update offer, the browser's chrome and `Сервисы ИТМО` in all four appearances, one reference per state
/// Android's references cover, and the VT account sheet. The content views are rendered directly, without ViewModels.
@MainActor
final class AccountSnapshotTests: XCTestCase {
    private let pageHeight: CGFloat = 480

    // MARK: Update offer

    func testUpdateSupportedWithNote() {
        let state = AppUpdateUiState(
            installed: "2.3.0",
            latest: "2.4.0",
            note: "Синтетическая заметка о версии: новые виджеты.",
            unsupported: false
        )
        assertAppearances(of: AppUpdateContent(state: state), named: "update-supported")
    }

    func testUpdateUnsupported() {
        let state = AppUpdateUiState(installed: "2.3.0", latest: "2.5.0", note: "", unsupported: true)
        assertAppearances(of: AppUpdateContent(state: state), named: "update-unsupported")
    }

    // MARK: Browser

    func testItmoWebLoading() {
        let page = ItmoWebContent(load: .loading, progress: 0.4, retry: {}) {
            Color(uiColor: .secondarySystemBackground)
        }
        assertAppearances(of: page, named: "my-itmo-loading", appearances: [.light, .dark], height: pageHeight)
    }

    func testItmoWebFailed() {
        let page = ItmoWebContent(load: .failed, retry: {}) {
            Color(uiColor: .secondarySystemBackground)
        }
        assertScreenAppearances(of: page, named: "my-itmo-failed", height: pageHeight)
    }

    // MARK: ITMO services

    func testItmoServices() {
        assertScreenAppearances(of: services(), named: "itmo-services", height: 1000)
    }

    func testItmoServicesWithSignIn() {
        assertScreenAppearances(
            of: services(signInNeeded: true), named: "itmo-services-sign-in", appearances: [.light, .dark], height: 1000
        )
    }

    /// A student of the VT department's faculty: its sites and the account row close the list.
    func testItmoServicesOfAVtStudent() {
        assertScreenAppearances(of: services(vtStudent: true), named: "itmo-services-vt", height: 1400)
    }

    private func services(signInNeeded: Bool = false, vtStudent: Bool = false) -> some View {
        NavigationStack {
            ItmoServicesContent(state: ItmoServicesUiState(signInNeeded: signInNeeded, vtStudent: vtStudent))
                .itmoDetailHeader(title: AppStrings.string("itmo_services_title"), subtitle: nil)
        }
    }

    // MARK: My contacts

    /// Invented contacts; nobody's real ones.
    func testMyContactsList() {
        let rows = [
            MyContactRow(id: "1001", kind: .email, value: "ivanova.a@example.com"),
            MyContactRow(id: "1002", kind: .email, value: "anna.ivanova.work.address@example.org"),
            MyContactRow(id: "1003", kind: .phone, value: "+7(921)000-00-00"),
            MyContactRow(id: "1004", kind: .site, value: "example.com/anna"),
            MyContactRow(id: "TELEGRAM", kind: .telegram, value: "anna_example"),
            MyContactRow(id: "VK", kind: .vk, value: "https://vk.com/anna.example"),
        ]
        assertScreenAppearances(
            of: myContacts(MyContactsStatusReady(rows: rows, socialEditable: true)), named: "my-contacts", height: 900
        )
    }

    func testMyContactsEmpty() {
        assertScreenAppearances(
            of: myContacts(MyContactsStatusReady(rows: [], socialEditable: true)), named: "my-contacts-empty",
            appearances: [.light, .dark], height: 700
        )
    }

    func testMyContactsSignIn() {
        assertScreenAppearances(
            of: myContacts(MyContactsStatusSignInRequired.shared), named: "my-contacts-sign-in",
            appearances: [.light, .dark], height: 700
        )
    }

    func testMyContactEditorNew() {
        let state = editor(kinds: [.email, .phone, .site, .telegram, .vk, .twitter], kind: .phone, text: "8 921", problem: .phone)
        assertMyContactEditor(named: "my-contact-new", state: state)
    }

    func testMyContactEditorRefused() {
        let state = editor(
            id: "1001", kind: .email, original: "ivanova.a@example.com", text: "anna@example.org",
            refusal: "Синтетический отказ ИСУ: такой адрес уже есть"
        )
        assertMyContactEditor(named: "my-contact-refused", state: state)
    }

    func testMyContactEditorOldKept() {
        let state = editor(id: "1001", kind: .email, original: "ivanova.a@example.com", text: "anna@example.org", oldKept: true)
        assertMyContactEditor(named: "my-contact-old-kept", state: state)
    }

    private func myContacts(_ status: MyContactsStatus) -> some View {
        NavigationStack {
            MyContactsContent(state: MyContactsUiState(status: status))
                .itmoDetailHeader(
                    title: AppStrings.string("me_contacts"), subtitle: AppStrings.string("my_contacts_subtitle")
                )
        }
    }

    private func editor(
        id: String? = nil,
        kinds: [MyContactKind] = [],
        kind: MyContactKind? = nil,
        original: String = "",
        text: String = "",
        problem: MyContactProblem? = nil,
        refusal: String? = nil,
        oldKept: Bool = false
    ) -> MyContactEditorUiState {
        MyContactEditorUiState(
            editedId: id, kinds: kinds, moreKinds: false, kind: kind, original: original, text: text, problem: problem,
            refusal: refusal, saving: false, deleting: false, confirmingDelete: false, oldKept: oldKept,
            unreadable: false
        )
    }

    /// The form sheet as `MyContactEditorSheet` presents it, without its ViewModel.
    private func assertMyContactEditor(
        named name: String,
        state: MyContactEditorUiState,
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let screen = Color(.systemGroupedBackground).sheet(isPresented: .constant(true)) {
            NavigationStack {
                MyContactEditorForm(state: state, text: .constant(state.text))
                    .navigationTitle(Text(verbatim: state.title.resolved))
                    .navigationBarTitleDisplayMode(.inline)
            }
        }
        assertScreenAppearances(
            of: screen, named: name, appearances: [.light, .dark], height: 760, settle: 2.5,
            file: file, testName: testName, line: line
        )
    }

    // MARK: VT account

    /// Synthetic credentials; no real account.
    func testSeAccountWithTheShownPassword() {
        let credentials = SeCredentials(login: "s123456", password: "Abcd(1234")
        let state = SeAccountUiState(passwordShown: true, status: SeAccountStatusReady(credentials: credentials))
        assertSeAccountSheet(named: "se-account-shown") {
            SeAccountCredentialsView(state: state, credentials: credentials)
        }
    }

    func testSeAccountWithoutAnAccount() {
        assertSeAccountSheet(named: "se-account-none") {
            SeAccountStatusView(status: SeAccountStatusNoAccount.shared)
        }
    }

    /// The sheet as the app presents it (a content-height kit sheet), drawn in a window.
    private func assertSeAccountSheet(
        named name: String,
        @ViewBuilder content: @escaping () -> some View,
        file: StaticString = #filePath,
        testName: String = #function,
        line: UInt = #line
    ) {
        let screen = Color(.systemGroupedBackground).sheet(isPresented: .constant(true)) {
            ItmoSheet(title: AppStrings.string("se_account_title"), height: .content) {
                content()
            }
        }
        assertScreenAppearances(
            of: screen, named: name, appearances: [.light, .dark], height: 760, settle: 2.5,
            file: file, testName: testName, line: line
        )
    }
}
