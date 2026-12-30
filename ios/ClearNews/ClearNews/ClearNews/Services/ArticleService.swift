import Foundation

/// One list of stories: a tab, or a search in it. Loads the first page, the next pages and refreshes.
/// The rules are Android's (docs/android-spec.md section 6). Home has two of these: Today, and whatever else shows.
@MainActor
@Observable
final class ArticleService {
    private(set) var articles: [Article] = []
    /// A first load: placeholders in place of a list.
    private(set) var isLoading = false
    private(set) var isLoadingMore = false
    /// The next page didn't come. Only Retry asks again.
    private(set) var loadMoreFailed = false
    private(set) var error: String?
    private(set) var hasMore = false
    /// When Today's brief was built; nil on other tabs, in a search, or while the server has no brief.
    private(set) var briefAt: Date?
    private(set) var loadedAt: Date?
    /// How many first pages have arrived, for the topic sections under Today.
    private(set) var loads = 0
    /// Changes when the list is a new one, which starts at the top.
    private(set) var listId = 0
    private(set) var isRefreshing = false

    private let api: StoryAPI
    private let now: () -> Date
    private let partialWait: Duration
    private var category = Category.today
    private var search = ""
    private var page = 1
    private var load: Task<String?, Never>?
    private var nextPage: Task<Void, Never>?

    init(api: StoryAPI, now: @escaping () -> Date, partialWait: Duration) {
        self.api = api
        self.now = now
        self.partialWait = partialWait
    }

    /// A new list, from its first page. Also Retry after an error.
    func open(category: String, search: String = "") async {
        self.category = category
        self.search = search
        stopLoads()
        articles = []
        briefAt = nil
        error = nil
        hasMore = false
        isLoading = true
        listId += 1
        let task = Task { () -> String? in
            do {
                var answer = try await first(refresh: false)
                if answer.complete == false {
                    // The server has no feed yet, right after a start.
                    try await Task.sleep(for: partialWait)
                    answer = try await first(refresh: false)
                    // Still none: an error with Retry. An empty list would count as loaded.
                    if answer.complete == false { throw APIError.notReady }
                }
                try Task.checkCancellation()
                show(answer)
            } catch {
                // A failure already on its way when the load was canceled belongs to the list left behind.
                if Task.isCancelled { return nil }
                self.error = error.localizedDescription
                isLoading = false
            }
            return nil
        }
        load = task
        _ = await task.value
    }

    func retry() async {
        await open(category: category, search: search)
    }

    /// Asks the server again behind the list. If that fails the list stays, and the reason is returned.
    @discardableResult
    func refresh(fromTheTop: Bool = false) async -> String? {
        if isLoading || error != nil {
            await retry()
            return nil
        }
        stopLoads()
        isRefreshing = true
        let task = Task { () -> String? in
            do {
                let answer = try await first(refresh: true)
                try Task.checkCancellation()
                // Sent only with an empty list, which must not replace a full one.
                if answer.complete == false { throw APIError.notReady }
                // Cards start at the top after a new visit. Today keeps its place.
                if fromTheTop && answer.briefAt == nil { listId += 1 }
                show(answer)
                return nil
            } catch {
                if Task.isCancelled { return nil }
                isRefreshing = false
                return error.localizedDescription
            }
        }
        load = task
        return await task.value
    }

    /// The end of the list shows. A page that only repeats known stories asks for the one after it.
    func loadMore() {
        guard hasMore, !isLoading, !isLoadingMore, !isRefreshing else { return }
        isLoadingMore = true
        loadMoreFailed = false
        nextPage = Task {
            do {
                while true {
                    let answer = try await api.stories(category: category, search: search, page: page + 1, perPage: Self.pageSize, refresh: false)
                    try Task.checkCancellation()
                    page += 1
                    hasMore = answer.pagination.page < answer.pagination.totalPages
                    // The feed can move between two requests, and a story then comes twice.
                    let before = articles.count
                    articles = Self.unique(articles + answer.articles)
                    if articles.count > before || !hasMore { break }
                }
            } catch {
                if Task.isCancelled { return }
                loadMoreFailed = true
            }
            isLoadingMore = false
        }
    }

    // MARK: - Private

    private static let pageSize = 20

    /// A new load ends the ones before it, "loading more" included. Without that a new tab stayed at one page (#799).
    private func stopLoads() {
        load?.cancel()
        nextPage?.cancel()
        isLoadingMore = false
        loadMoreFailed = false
        isRefreshing = false
    }

    private func first(refresh: Bool) async throws -> ArticleListResponse {
        try await api.stories(category: category, search: search, page: 1, perPage: Self.pageSize, refresh: refresh)
    }

    private func show(_ answer: ArticleListResponse) {
        page = 1
        articles = Self.unique(answer.articles)
        hasMore = answer.pagination.page < answer.pagination.totalPages
        briefAt = answer.briefAt
        loadedAt = now()
        error = nil
        isLoading = false
        isRefreshing = false
        loads += 1
    }

    static func unique(_ stories: [Article]) -> [Article] {
        var seen = Set<String>()
        return stories.filter { seen.insert($0.url).inserted }
    }
}
