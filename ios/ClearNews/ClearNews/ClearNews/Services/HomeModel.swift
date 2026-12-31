import Foundation

/// The Home screen: which tab or search shows, and when lists load again.
/// Today is its own list. It keeps its stories, topic sections and place while something else shows.
@MainActor
@Observable
final class HomeModel {
    let today: ArticleService
    let other: ArticleService
    let tabs: CategoryService
    let topics: TopicSections
    let visits: Visits
    let counts: Counts

    private(set) var category = Category.today
    /// The search that was sent, not what is being typed.
    private(set) var search = ""
    /// Why a pull failed. The list stays.
    var message: String?

    private let now: () -> Date
    private var started = false
    /// A visit started while another tab showed: Today reloads when it is next opened.
    private var visitSinceToday = false

    /// The server builds a new edition every hour (worker/src/ai/brief.ts).
    static let editionInterval: TimeInterval = 60 * 60

    /// The tests pass their own server, store and clock.
    init(
        api: StoryAPI? = nil, store: UserDefaults = .standard, now: @escaping () -> Date = Date.init,
        partialWait: Duration = .seconds(3), count: @escaping Counts.Send = { _, _ in }
    ) {
        let api = api ?? APIClient.shared
        self.now = now
        today = ArticleService(api: api, now: now, partialWait: partialWait)
        other = ArticleService(api: api, now: now, partialWait: partialWait)
        tabs = CategoryService(api: api)
        topics = TopicSections(api: api, store: store)
        visits = Visits(store: store, now: now)
        counts = Counts(store: store, clock: { ProcessInfo.processInfo.systemUptime }, send: count)
    }

    var isToday: Bool { category == Category.today && search.isEmpty }
    private var shown: ArticleService { isToday ? today : other }

    func show(category: String, search: String = "") async {
        guard category != self.category || search != self.search else { return }
        self.category = category
        self.search = search
        tabs.fetchIfMissing()
        if isToday {
            await refreshTodayIfOld()
        } else {
            await other.open(category: category, search: search)
        }
    }

    /// The reader chose a tab, in the row of tabs or with "See all".
    func choose(tab: String, search: String = "") async {
        if tab != category { counts.tab(tab) }
        await show(category: tab, search: search)
    }

    func retry() async {
        tabs.fetchIfMissing(again: true)
        await shown.retry()
    }

    /// A pull to refresh.
    func pull() async {
        tabs.fetchIfMissing(again: true)
        let list = shown
        let loads = today.loads
        let problem = await list.refresh()
        if today.loads != loads { visitSinceToday = false }
        // Not on a tab opened meanwhile.
        if let problem, list === shown { message = problem }
    }

    /// The app came to the front. The first time everything loads; after that, only what is old does, and quietly.
    func cameToFront() async {
        let newVisit = visits.arrive()
        counts.shown(newVisit: newVisit)
        tabs.fetchIfMissing()
        guard started else {
            started = true
            await today.open(category: Category.today)
            return
        }
        if newVisit { visitSinceToday = true }
        if isToday {
            await refreshTodayIfOld()
        } else if newVisit, !other.isLoading, !other.isRefreshing {
            await other.refresh(fromTheTop: true)
        }
    }

    func wentAway() {
        visits.stillHere()
        counts.hidden()
    }

    private func refreshTodayIfOld() async {
        guard !today.isLoading, !today.isRefreshing else { return }
        let since = today.briefAt ?? today.loadedAt
        let isOld = since.map { now().timeIntervalSince($0) > Self.editionInterval } ?? true
        guard isOld || visitSinceToday || today.error != nil else { return }
        let loads = today.loads
        await today.refresh(fromTheTop: visitSinceToday)
        if today.loads != loads { visitSinceToday = false }
    }
}
