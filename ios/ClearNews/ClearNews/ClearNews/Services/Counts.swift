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
    private let clock: () -> TimeInterval
    private static let key = "visitCounts"

    /// Nil until the app has been on screen once.
    private var visit: Visit?
    /// Since when the app has been on screen; nil while it isn't.
    private var since: TimeInterval?
    private var before = 0.0
    /// What happened while the app was not on screen. A tapped notification opens its story just before the app is
    /// back, and only then is it known whether a new visit starts.
    private var waiting: [() -> Void] = []

    /// `clock` gives seconds that only go up, whatever happens to the phone's time.
    init(store: UserDefaults, clock: @escaping () -> TimeInterval, send: @escaping Send) {
        self.store = store
        self.clock = clock
        self.send = send
    }

    private var sinceShown: Double { since.map { clock() - $0 } ?? 0 }

    /// Seconds the app has been on screen since it started. Time in the background doesn't count.
    fileprivate var onScreen: Double { before + sinceShown }

    func shown(newVisit: Bool) {
        if newVisit {
            visit = Visit()
        } else if visit == nil {
            visit = store.data(forKey: Self.key).flatMap { try? JSONDecoder().decode(Visit.self, from: $0) } ?? Visit()
        }
        since = clock()
        let counts = waiting
        waiting = []
        for count in counts { count() }
    }

    func hidden() {
        visit?.seconds += sinceShown
        before = onScreen
        since = nil
        store.set(try? JSONEncoder().encode(visit), forKey: Self.key)
    }

    /// Runs `count` on this visit, as soon as the app is on screen.
    private func whenShown(_ count: @escaping (inout Visit) -> Void) {
        let run = { [self] in
            var now = visit ?? Visit()
            count(&now)
            visit = now
        }
        if since == nil { waiting.append(run) } else { run() }
    }

    private func tap(_ name: String, _ facts: [String: Any]) {
        whenShown { [send] visit in
            visit.taps += 1
            send(name, facts)
        }
    }

    /// Today's edition is on the screen. Once a visit.
    func today() {
        whenShown { [send] visit in
            guard !visit.today else { return }
            visit.today = true
            send("today_open", [:])
        }
    }

    /// The reader got to "You're all caught up". Once a visit.
    func caughtUp() {
        whenShown { [self] visit in
            guard !visit.caughtUp else { return }
            visit.caughtUp = true
            let seconds = Int((visit.seconds + sinceShown).rounded())
            send("caught_up", ["taps": visit.taps, "stories_opened": visit.stories, "seconds": seconds])
        }
    }

    func tab(_ id: String) { tap("tab_open", ["tab": Self.tabName(id)]) }

    /// A story opened in the reader.
    func story(_ target: ReaderTarget) -> Story {
        let story = Story(counts: self, facts: Self.facts(of: target))
        whenShown { $0.stories += 1 }
        tap("story_open", story.facts)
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
            let all = facts.merging(["reason": reason]) { $1 }
            counts.whenShown { [counts] _ in counts.send("story_failed", all) }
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
        // A tapped alert: the site, as on Android, whose alerts carry no outlet's name.
        facts["outlet"] = target.place.openedFrom == .alert ? site(of: target.url) : target.sourceName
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
