import Foundation

/// "New since your last visit", by the website's rules (web/src/lib/visits.ts). A visit starts after 30 minutes
/// away. Stories published after the previous visit ended are new. A quick return keeps the same marks, and a first
/// visit has none. Two moments, kept on the phone. Nothing is sent.
@MainActor
@Observable
final class Visits {
    /// Stories published after this are new; nil on a first visit.
    private(set) var newSince: Date?

    private let store: UserDefaults
    private let now: () -> Date
    private static let away: TimeInterval = 30 * 60
    private static let lastSeen = "lastSeen"
    private static let base = "visitBase"

    init(store: UserDefaults, now: @escaping () -> Date) {
        self.store = store
        self.now = now
    }

    /// The app came on screen. Returns whether a new visit starts.
    func arrive() -> Bool {
        let before = store.object(forKey: Self.lastSeen) as? Date
        let at = now()
        store.set(at, forKey: Self.lastSeen)
        guard let before else { return false }
        let newVisit = at.timeIntervalSince(before) > Self.away
        if newVisit { store.set(before, forKey: Self.base) }
        newSince = store.object(forKey: Self.base) as? Date
        return newVisit
    }

    /// Called each minute on screen, and on leaving.
    func stillHere() {
        store.set(now(), forKey: Self.lastSeen)
    }

    func isNew(_ article: Article) -> Bool {
        guard let newSince, let publishedAt = article.publishedAt else { return false }
        return publishedAt > newSince
    }
}
