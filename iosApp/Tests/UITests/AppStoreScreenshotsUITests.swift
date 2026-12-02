import XCTest

/// The App Store screenshots: the demo session in Russian without the demo banner, one screen per test, named
/// `<NN>-<screen>` in the order of the product page. Run on the size App Store Connect asks for with
/// `ITMO_SIM_DEVICE_TYPE=<type> scripts/ios/screenshots.sh AppStoreScreenshotsUITests` (the light set is the one used).
final class AppStoreScreenshotsUITests: XCTestCase {
    private let rootTimeout: TimeInterval = 30
    private let stepTimeout: TimeInterval = 10

    override func setUp() {
        continueAfterFailure = false
    }

    func testToday() {
        let app = launch()
        XCTAssertTrue(element(app, "shell.root.home").waitForExistence(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "01-today")
    }

    func testSchedule() {
        let app = openSchedule()
        settle()
        attachScreenshot(named: "02-schedule")
    }

    func testLesson() {
        let app = openSchedule()
        let lesson = lessons(app).firstMatch
        XCTAssertTrue(lesson.waitForExistence(timeout: stepTimeout), "the demo week has lessons")
        let onScreen = lessons(app).allElementsBoundByIndex.first { $0.isHittable } ?? lesson
        onScreen.tap()
        XCTAssertTrue(element(app, "schedule.lessonSheet").waitForExistence(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "03-lesson")
    }

    func testRecordbook() {
        let app = openRecordbook()
        XCTAssertTrue(subjectRow(app).waitForExistence(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "04-recordbook")
    }

    func testSubject() {
        let app = openRecordbook()
        let row = subjectRow(app)
        XCTAssertTrue(row.waitForExistence(timeout: stepTimeout))
        if !row.isHittable { element(app, "shell.root.recordbook").swipeUp() }
        row.tap()
        XCTAssertTrue(element(app, "subject.hero").waitForExistence(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "05-subject")
    }

    func testSportMine() {
        let app = launch()
        app.selectTab("sport")
        XCTAssertTrue(element(app, "sport.score").waitForExistence(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "06-sport")
    }

    func testSportSignUp() {
        let app = launch()
        app.selectTab("sport")
        XCTAssertTrue(element(app, "shell.root.sport").waitForExistence(timeout: stepTimeout))
        app.buttons["Запись"].firstMatch.tap()
        XCTAssertTrue(element(app, "sport.search").waitForExistence(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "07-sport-sign")
    }

    func testTeacher() {
        let app = openFriends()
        search(app, "Корнилов")
        let row = element(app, "user_list_row_999101")
        XCTAssertTrue(row.waitForExistence(timeout: stepTimeout))
        row.tap()
        let reviews = element(app, "user_profile_reviews")
        XCTAssertTrue(reviews.waitForExistence(timeout: stepTimeout), "the reviews section")
        for _ in 0..<6 where !reviews.isShown { element(app, "user_profile_list").swipeUp(velocity: .slow) }
        settle()
        attachScreenshot(named: "08-teacher")
    }

    func testFriends() {
        let app = openFriends()
        XCTAssertTrue(element(app, "user_list_row_999002").waitForExistence(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "09-friends")
    }

    func testWidgets() {
        let app = launch()
        app.selectTab("me")
        let entry = element(app, "widgets_row")
        XCTAssertTrue(entry.waitForExistence(timeout: stepTimeout))
        for _ in 0..<4 where !entry.isHittable { element(app, "main").swipeUp() }
        entry.tap()
        XCTAssertTrue(element(app, "settings.widgets.next.preview").waitUntilDrawn(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "10-widgets")
    }

    func testPass() {
        let app = launch()
        XCTAssertTrue(element(app, "shell.root.home").waitForExistence(timeout: stepTimeout))
        element(app, "shell.passAccessory").tap()
        XCTAssertTrue(element(app, "qr_pass_image").waitUntilDrawn(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "11-pass")
    }

    func testMe() {
        let app = launch()
        app.selectTab("me")
        XCTAssertTrue(element(app, "profile_name").waitForExistence(timeout: stepTimeout))
        settle()
        attachScreenshot(named: "12-me")
    }

    // MARK: Helpers

    private func launch() -> XCUIApplication {
        let app = XCUIApplication.itmoStoreScreenshots()
        app.launch()
        XCTAssertTrue(app.tabBars.firstMatch.waitForExistence(timeout: rootTimeout))
        return app
    }

    private func openSchedule() -> XCUIApplication {
        let app = launch()
        app.selectTab("schedule")
        XCTAssertTrue(element(app, "schedule.list").waitForExistence(timeout: rootTimeout))
        return app
    }

    private func openRecordbook() -> XCUIApplication {
        let app = launch()
        app.selectTab("recordbook")
        XCTAssertTrue(element(app, "shell.root.recordbook").waitForExistence(timeout: rootTimeout))
        return app
    }

    private func openFriends() -> XCUIApplication {
        let app = launch()
        app.selectTab("me")
        XCTAssertTrue(element(app, "shell.root.me").waitForExistence(timeout: stepTimeout))
        element(app, "friends_row").tap()
        XCTAssertTrue(element(app, "social.friends").waitForExistence(timeout: stepTimeout))
        return app
    }

    /// `DemoStudy.ALGORITHMS` in the current semester.
    private func subjectRow(_ app: XCUIApplication) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "identifier BEGINSWITH %@", "recordbook.row.990203"))
            .firstMatch
    }

    private func lessons(_ app: XCUIApplication) -> XCUIElementQuery {
        app.descendants(matching: .any).matching(NSPredicate(format: "identifier BEGINSWITH %@", "timeline.lesson."))
    }

    private func search(_ app: XCUIApplication, _ query: String) {
        let field = app.textFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: stepTimeout))
        field.tap()
        field.typeText(query)
    }

    /// Lets avatars, images and transitions finish before the capture.
    private func settle() {
        Thread.sleep(forTimeInterval: 1.5)
    }

    private func element(_ app: XCUIApplication, _ identifier: String) -> XCUIElement {
        app.descendants(matching: .any)[identifier].firstMatch
    }
}
