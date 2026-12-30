import Foundation

/// The sections under Today (#501): a few stories from each topic the reader picked. They load after Today does, and
/// again with every reload of it. The same rules as Android (docs/android-spec.md section 9) and the website.
@MainActor
@Observable
final class TopicSections {
    struct Section: Identifiable, Equatable {
        let id: String
        let name: String
        let stories: Stories
    }

    enum Stories: Equatable {
        case loading, failed
        case loaded([Article])
    }

    static let defaults = ["ai", "physical_ai", "space", "local", "india", "finance"]
    static let shown = 4
    /// Enough to fill a section after skipping what Today shows.
    static let asked = 15

    /// The picked topics in the reader's order, kept on the phone.
    var picked: [String] {
        didSet { store.set(picked, forKey: Self.key) }
    }

    private(set) var lists: [String: Stories] = [:]

    private let api: StoryAPI
    private let store: UserDefaults
    private static let key = "topics"
    private var loads: [String: Task<Void, Never>] = [:]
    /// The load of Today these lists belong to.
    private var loadedWith = 0

    init(api: StoryAPI, store: UserDefaults) {
        self.api = api
        self.store = store
        picked = store.stringArray(forKey: Self.key) ?? Self.defaults
    }

    /// Loads what is missing: every section after a new load of Today, or a topic that was just picked.
    func update(todayLoads: Int, tabs: [Category]) {
        guard todayLoads > 0, !tabs.isEmpty else { return }
        let all = todayLoads != loadedWith
        loadedWith = todayLoads
        // A topic picked again later loads again.
        lists = lists.filter { picked.contains($0.key) }
        for id in Self.known(picked, tabs: tabs) where all || (lists[id] == nil && loads[id] == nil) {
            load(id, refresh: todayLoads > 1)
        }
    }

    private func load(_ id: String, refresh: Bool) {
        loads[id]?.cancel()
        loads[id] = Task {
            let answer = try? await api.stories(category: id, search: "", page: 1, perPage: Self.asked, refresh: refresh)
            if Task.isCancelled { return }
            loads[id] = nil
            // `complete: false` comes only with an empty list, when the server couldn't read its own.
            if let answer, answer.complete != false {
                lists[id] = .loaded(answer.articles)
            } else if case .loaded = lists[id] {
                // Stories already there stay.
            } else {
                lists[id] = .failed
            }
        }
    }

    // MARK: - The rules

    /// The topics that can be picked: every tab but Today and Latest.
    static func available(_ tabs: [Category]) -> [Category] {
        tabs.filter { $0.id != Category.today && $0.id != Category.latest }
    }

    /// The picked topics that still exist, in the reader's order.
    static func known(_ picked: [String], tabs: [Category]) -> [String] {
        let ids = Set(available(tabs).map(\.id))
        var seen = Set<String>()
        return picked.filter { ids.contains($0) && seen.insert($0).inserted }
    }

    /// What each section shows. A story is skipped when Today or an earlier section already has it, or has another
    /// outlet's article about it.
    static func sections(today: [Article], picked: [String], tabs: [Category], lists: [String: Stories]) -> [Section] {
        var seen = Set<String>()
        func addresses(_ story: Article) -> [String] { [story.url] + (story.coverage ?? []).map(\.url) }
        today.forEach { seen.formUnion(addresses($0)) }
        return known(picked, tabs: tabs).map { id in
            let name = tabs.first { $0.id == id }?.name ?? id
            guard case .loaded(let all) = lists[id] else {
                return Section(id: id, name: name, stories: lists[id] ?? .loading)
            }
            let rows = Array(ArticleService.unique(all.filter { seen.isDisjoint(with: addresses($0)) }).prefix(shown))
            rows.forEach { seen.formUnion(addresses($0)) }
            return Section(id: id, name: name, stories: .loaded(rows))
        }
    }
}
