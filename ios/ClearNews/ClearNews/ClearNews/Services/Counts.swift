import Foundation

/// Six counts that say whether a reader got caught up without wasted taps. The names and what each one means are in
/// docs/analytics.md, and the website and the Android app use the same ones. Google Analytics takes them away
/// (GoogleAnalytics.swift); the tests use a list.
@MainActor
final class Counts {
    typealias Send = (_ name: String, _ facts: [String: Any]) -> Void

    /// This visit so far. Kept on the phone, so closing the app in the middle of a visit doesn't start it over.
    private struct Visit: Codable {
        var taps = 0
        var stories = 0
        var today = false
        var caughtUp = false
        var seconds = 0.0
    }

    private let send: Send
    private let store: UserDefaults
    private let now: () -> Date
    private static let key = "visitCounts"

    private var visit = Visit()
    /// Since when the app has been on screen; nil while it isn't.
    private var since: Date?
    private var before = 0.0
    /// A tapped notification can open its story before the app has said it is on screen.
    private var early: [() -> Void]? = []

    init(store: UserDefaults, now: @escaping () -> Date, send: @escaping Send) {
        self.store = store
        self.now = now
        self.send = send
    }

    private var sinceShown: Double { since.map { now().timeIntervalSince($0) } ?? 0 }

    /// Seconds the app has been on screen since it started. Time in the background doesn't count.
    fileprivate var onScreen: Double { before + sinceShown }

    func shown(newVisit: Bool) {
        let kept = store.data(forKey: Self.key).flatMap { try? JSONDecoder().decode(Visit.self, from: $0) }
        visit = newVisit ? Visit() : kept ?? Visit()
        since = now()
        let waiting = early ?? []
        early = nil
        for count in waiting { count() }
    }

    func hidden() {
        var kept = visit
        kept.seconds += sinceShown
        store.set(try? JSONEncoder().encode(kept), forKey: Self.key)
        before = onScreen
        since = nil
    }

    fileprivate func whenShown(_ count: @escaping () -> Void) {
        if early == nil { count() } else { early?.append(count) }
    }

    fileprivate func tap(_ name: String, _ facts: [String: Any]) {
        visit.taps += 1
        send(name, facts)
    }

    /// Today's edition is on the screen. Once a visit.
    func today() {
        guard !visit.today else { return }
        visit.today = true
        send("today_open", [:])
    }

    /// The reader got to "You're all caught up". Once a visit.
    func caughtUp() {
        guard !visit.caughtUp else { return }
        visit.caughtUp = true
        let seconds = Int((visit.seconds + sinceShown).rounded())
        send("caught_up", ["taps": visit.taps, "stories_opened": visit.stories, "seconds": seconds])
    }

    func tab(_ id: String) { tap("tab_open", ["tab": Self.tabName(id)]) }

    /// A story opened in the reader.
    func story(_ target: ReaderTarget) -> Story {
        let story = Story(counts: self, facts: Self.facts(of: target))
        whenShown {
            self.visit.stories += 1
            self.tap("story_open", story.facts)
        }
        return story
    }

    @MainActor
    final class Story {
        fileprivate let facts: [String: Any]
        private let counts: Counts
        private let from: Double
        private var isClosed = false

        fileprivate init(counts: Counts, facts: [String: Any]) {
            self.counts = counts
            self.facts = facts
            from = counts.onScreen
        }

        /// `reason` is the server's word, or "timeout" or "network" when it gave none.
        func failed(_ reason: String) {
            counts.whenShown { self.counts.send("story_failed", self.facts.merging(["reason": reason]) { $1 }) }
        }

        /// `share` is how far down the reader got, from 0 to 1.
        func closed(share: Double, readMinutes: Int) {
            guard !isClosed else { return }
            isClosed = true
            var all = facts
            all["seconds"] = Int((counts.onScreen - from).rounded())
            all["percent"] = Int((share * 100).rounded())
            if readMinutes > 0 { all["read_minutes"] = readMinutes }
            counts.tap("story_close", all)
        }
    }

    /// What is known about an opened story: never its headline or address.
    private static func facts(of target: ReaderTarget) -> [String: Any] {
        var facts: [String: Any] = ["opened_from": target.place.openedFrom.rawValue]
        facts["outlet"] = target.sourceName.isEmpty ? site(of: target.url) : target.sourceName
        facts["topic"] = target.place.topic
        facts["position"] = target.place.position
        facts["tab"] = target.place.tab.map(tabName)
        return facts
    }

    /// The site an address is on, like "npr.org".
    private static func site(of address: String) -> String {
        let host = URL(string: address)?.host() ?? "unknown"
        return host.hasPrefix("www.") ? String(host.dropFirst(4)) : host
    }

    /// The first tab goes by its name, not its id ("all").
    private static func tabName(_ id: String) -> String { id == Category.today ? "today" : id }
}
