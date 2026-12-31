import XCTest

/// Walks the app like a reader, on the simulator with the live stories, and checks the counts it makes
/// (docs/analytics.md). A test build writes them to a file (CountLog) and sends Google nothing. The rules themselves
/// are tested on the Mac: ios/tests/run.sh.
final class CountsWalkTests: XCTestCase {
    private let app = XCUIApplication()
    private let file = "/tmp/clearnews-counts-\(UUID().uuidString).txt"

    private var counts: [String] {
        ((try? String(contentsOfFile: file, encoding: .utf8)) ?? "").split(separator: "\n").map(String.init)
    }
    private var names: [String] { counts.map { String($0.split(separator: " ")[0]) } }

    override func setUp() {
        continueAfterFailure = false
        // A first visit, with nothing kept from an earlier run.
        app.launchEnvironment = ["COUNTS_FILE": file, "FRESH": "1"]
        app.launch()
    }

    override func tearDown() { try? FileManager.default.removeItem(atPath: file) }

    /// Waits for the next count and checks it against `pattern`.
    private func expect(_ pattern: String, at index: Int, line: UInt = #line) {
        let deadline = Date().addingTimeInterval(20)
        while counts.count <= index, Date() < deadline { usleep(100_000) }
        XCTAssertGreaterThan(counts.count, index, "no count \(index): \(counts)", line: line)
        XCTAssertNotNil(counts[index].range(of: "^\(pattern)$", options: .regularExpression), "\(counts[index]) is not \(pattern)", line: line)
    }

    private func close() {
        app.buttons["Close reader"].tap()
        XCTAssertTrue(app.buttons["Close reader"].waitForNonExistence(timeout: 5))
    }

    func testAVisitFromTodayToTheEnd() {
        let stories = app.descendants(matching: .any).matching(identifier: "story")
        XCTAssertTrue(stories.firstMatch.waitForExistence(timeout: 20))
        expect("today_open", at: 0)

        stories.firstMatch.tap()
        expect("story_open opened_from=today outlet=.+ position=1 tab=today topic=.+", at: 1)
        XCTAssertTrue(app.webViews.firstMatch.waitForExistence(timeout: 20))
        sleep(3)
        app.swipeUp()
        sleep(1)
        close()
        expect("story_close opened_from=today outlet=.+ percent=[1-9][0-9]* position=1 read_minutes=[0-9]+ seconds=[1-9][0-9]* tab=today topic=.+", at: 2)
        XCTAssertFalse(names.contains("caught_up"), "not yet: \(counts)")

        let end = app.descendants(matching: .any)["caughtUp"].firstMatch
        for _ in 0..<12 where !names.contains("caught_up") { app.swipeUp() }
        expect("caught_up seconds=[1-9][0-9]* stories_opened=1 taps=2", at: 3)
        XCTAssertTrue(end.exists)

        // Leaving at the end and coming back is the same visit.
        XCUIDevice.shared.press(.home)
        sleep(1)
        app.activate()
        sleep(2)
        XCTAssertEqual(counts.count, 4, "\(counts)")

        app.buttons["Latest"].tap()
        expect("tab_open tab=latest", at: 4)
        XCTAssertTrue(stories.firstMatch.waitForExistence(timeout: 20))
        app.scrollViews.descendants(matching: .any).matching(identifier: "story").allElementsBoundByIndex.first { $0.isHittable }!.tap()
        expect("story_open opened_from=tab outlet=.+ position=[0-9]+ tab=latest topic=.+", at: 5)
        close()
        expect("story_close opened_from=tab outlet=.+ percent=[0-9]+ position=[0-9]+ (read_minutes=[0-9]+ )?seconds=[0-9]+ tab=latest topic=.+", at: 6)
        XCTAssertEqual(counts.count, 7, "\(counts)")
    }
}
