import Foundation

// MARK: - A stand-in for the server

struct Call: Equatable { let category: String; let search: String; let page: Int; let perPage: Int; let refresh: Bool }

final class FakeAPI: StoryAPI {
    var calls: [Call] = []
    var tabCalls = 0
    var offline = false
    var tabs = ["all", "latest", "ai", "space", "local"]
    /// Calls that wait until let go, by "category page".
    var held: Set<String> = []
    private var waiting: [String: [CheckedContinuation<Void, Never>]] = [:]
    /// What to answer. By default 3 pages of 20, dated `published`.
    var answer: (Call) throws -> ArticleListResponse = { FakeAPI.page($0) }

    func stories(category: String, search: String, page: Int, perPage: Int, refresh: Bool) async throws -> ArticleListResponse {
        let call = Call(category: category, search: search, page: page, perPage: perPage, refresh: refresh)
        calls.append(call)
        let failsNow = offline
        let key = "\(category) \(page)"
        // Not canceled with the task: the answer comes late, as from a slow network.
        if held.contains(key) { await withCheckedContinuation { waiting[key, default: []].append($0) } }
        if failsNow { throw APIError.networkError(NSError(domain: NSURLErrorDomain, code: NSURLErrorNotConnectedToInternet)) }
        return try answer(call)
    }

    func categories() async throws -> [Category] {
        tabCalls += 1
        if offline { throw APIError.networkError(NSError(domain: NSURLErrorDomain, code: NSURLErrorNotConnectedToInternet)) }
        return try JSONDecoder().decode([Category].self, from: JSONSerialization.data(withJSONObject: tabs.map { ["id": $0, "name": $0.capitalized, "sourceCount": 1] as [String: Any] }))
    }

    func letGo(_ key: String) {
        held.remove(key)
        waiting.removeValue(forKey: key)?.forEach { $0.resume() }
    }

    static func story(_ id: String, at date: String = "2026-12-30T10:00:00Z", also: [String] = []) -> [String: Any] {
        ["title": "T \(id)", "url": "https://n.test/\(id)", "source_id": "s", "source_name": "S", "source_type": "rss", "category": "c", "published_at": date,
         "coverage": also.map { ["source_name": "O", "title": "O \($0)", "url": "https://n.test/\($0)"] }]
    }

    static func list(_ stories: [[String: Any]], page: Int = 1, pages: Int = 1, brief: String? = nil, complete: Bool = true) -> ArticleListResponse {
        var body: [String: Any] = ["articles": stories, "complete": complete, "pagination": ["page": page, "per_page": 20, "total": 60, "total_pages": pages]]
        if let brief { body["brief_at"] = brief }
        return try! APIClient.makeDecoder().decode(ArticleListResponse.self, from: JSONSerialization.data(withJSONObject: body))
    }

    static func page(_ call: Call) -> ArticleListResponse {
        if call.category == "all" && call.search.isEmpty {
            return list((0..<10).map { story("today\($0)") }, brief: "2026-12-30T10:00:00Z")
        }
        return list((0..<20).map { story("\(call.category)\(call.search)-\(call.page)-\($0)") }, page: call.page, pages: 3)
    }
}

// MARK: - A small test runner

var failures = 0
var checks = 0
func check(_ ok: Bool, _ what: String, line: Int = #line) {
    checks += 1
    if !ok { failures += 1; print("  FAILED line \(line): \(what)") }
}
/// Lets everything that can run, run.
func settle() async { for _ in 0..<60 { await Task.yield() } }

final class Clock { var now = ISO8601DateFormatter().date(from: "2026-12-30T10:10:00Z")!; func pass(minutes: Double) { now += minutes * 60 } }

func fresh() -> (FakeAPI, HomeModel, Clock, UserDefaults) {
    let api = FakeAPI(), clock = Clock()
    let store = UserDefaults(suiteName: "clearnews-tests")!
    store.removePersistentDomain(forName: "clearnews-tests")
    return (api, HomeModel(api: api, store: store, now: { clock.now }, partialWait: .milliseconds(5)), clock, store)
}
func test(_ name: String, _ body: () async -> Void) async {
    let before = failures
    await body()
    print(failures == before ? "ok   \(name)" : "FAIL \(name)")
}

// MARK: - The three bugs (#799)

await test("a new tab opened while more stories load can still grow") {
    let (api, home, _, _) = fresh()
    await home.cameToFront()
    await home.show(category: "latest")
    api.held = ["latest 2"]
    home.other.loadMore()
    await settle()
    check(home.other.isLoadingMore, "the second page is on its way")
    await home.show(category: "space")
    check(home.other.articles.count == 20 && !home.other.isLoadingMore, "Space has its first page")
    home.other.loadMore()
    await settle()
    check(home.other.articles.count == 40, "Space got its second page: \(home.other.articles.count)")
    api.letGo("latest 2")
    await settle()
    check(home.other.articles.allSatisfy { $0.url.contains("space") }, "the late page of Latest is dropped")
}

await test("tabs missing after an offline start come with Retry, a pull and the next opening") {
    for way in ["retry", "pull", "front", "tab"] {
        let (api, home, _, _) = fresh()
        api.offline = true
        await home.cameToFront()
        await settle()
        check(home.tabs.categories.isEmpty && home.today.error == "No internet connection", "offline: \(home.today.error ?? "nil")")
        api.offline = false
        switch way {
        case "retry": await home.retry()
        case "pull": await home.pull()
        case "front": await home.cameToFront()
        default: await home.show(category: "latest")
        }
        await settle()
        check(home.tabs.categories.count == 5, "tabs back after \(way)")
        let asked = api.tabCalls
        await home.pull()
        await settle()
        check(api.tabCalls == asked, "then not asked again")
    }
}

await test("a refresh that fails keeps the stories; only a pull says why") {
    let (api, home, clock, _) = fresh()
    await home.cameToFront()
    api.offline = true
    clock.pass(minutes: 90)
    await home.cameToFront()
    check(api.calls.last?.refresh == true, "coming back after an hour asks again")
    check(home.today.articles.count == 10 && home.today.error == nil && home.today.briefAt != nil, "Today stays")
    check(home.message == nil, "and nothing is said")
    await home.pull()
    check(home.today.articles.count == 10 && home.today.error == nil, "Today stays after a pull too")
    check(home.message == "No internet connection", "the pull says why")
    api.offline = false
    await home.cameToFront()
    check(home.today.loads == 2, "the next opening tries again")
}

// MARK: - Loading

await test("Today keeps its list while another tab shows, and loads nothing on a quick return") {
    let (api, home, _, _) = fresh()
    await home.cameToFront()
    let list = home.today.listId
    await home.show(category: "space")
    check(!home.isToday && home.other.articles.first?.url.contains("space") == true, "Space shows")
    let asked = api.calls.count
    await home.show(category: "all")
    check(home.isToday && home.today.articles.count == 10 && home.today.listId == list, "the same Today")
    check(api.calls.count == asked, "without the network")
}

await test("a late answer or failure of the tab left behind changes nothing") {
    let (api, home, _, _) = fresh()
    await home.cameToFront()
    for fails in [false, true] {
        api.held = ["latest 1"]
        api.offline = fails
        let slow = Task { await home.show(category: "latest") }
        await settle()
        api.offline = false
        await home.show(category: "space")
        api.letGo("latest 1")
        await slow.value
        check(home.other.error == nil && home.other.articles.first?.url.contains("space") == true, "Space stays (fails: \(fails))")
    }
}

await test("no next page during a refresh, and pages go on after it") {
    let (api, home, _, _) = fresh()
    await home.cameToFront()
    await home.show(category: "latest")
    api.held = ["latest 1"]
    let pull = Task { await home.pull() }
    await settle()
    let asked = api.calls.count
    home.other.loadMore()
    await settle()
    check(api.calls.count == asked, "nothing asked")
    api.letGo("latest 1")
    await pull.value
    home.other.loadMore()
    await settle()
    check(home.other.articles.count == 40, "then the second page")
}

await test("a refresh while more stories load doesn't block later pages") {
    let (api, home, _, _) = fresh()
    await home.cameToFront()
    await home.show(category: "latest")
    api.held = ["latest 2"]
    home.other.loadMore()
    await settle()
    await home.pull()
    api.letGo("latest 2")
    await settle()
    check(home.other.articles.count == 20, "the canceled page is not added")
    home.other.loadMore()
    await settle()
    check(home.other.articles.count == 40, "the list still grows")
}

await test("after a next page fails, Retry gets it") {
    let (api, home, _, _) = fresh()
    await home.cameToFront()
    await home.show(category: "latest")
    api.offline = true
    home.other.loadMore()
    await settle()
    check(home.other.loadMoreFailed && home.other.hasMore && home.other.articles.count == 20, "failed, list kept")
    api.offline = false
    home.other.loadMore()
    await settle()
    check(!home.other.loadMoreFailed && home.other.articles.count == 40, "and then it comes")
}

await test("a story shows once, and a page of repeats asks for the next") {
    let (api, home, _, _) = fresh()
    api.answer = { call in
        call.category == "latest"
            ? FakeAPI.list(call.page < 3 ? [FakeAPI.story("a"), FakeAPI.story("a"), FakeAPI.story("b")] : [FakeAPI.story("c")], page: call.page, pages: 3)
            : FakeAPI.page(call)
    }
    await home.cameToFront()
    await home.show(category: "latest")
    check(home.other.articles.map(\.title) == ["T a", "T b"], "each once")
    home.other.loadMore()
    await settle()
    check(home.other.articles.map(\.title) == ["T a", "T b", "T c"] && !home.other.hasMore, "page 3 came by itself")
}

await test("a server without a feed yet is asked again, and never empties a list") {
    let (api, home, _, _) = fresh()
    var first = true
    api.answer = { call in
        defer { first = false }
        return first ? FakeAPI.list([], complete: false) : FakeAPI.page(call)
    }
    await home.cameToFront()
    check(home.today.articles.count == 10 && api.calls.count == 2, "asked twice")
    api.answer = { _ in FakeAPI.list([], complete: false) }
    await home.pull()
    check(home.today.articles.count == 10 && home.message == "Failed to process server response", "the list stays")
}

await test("a server that stays without a feed shows an error, and coming back tries again") {
    let (api, home, _, _) = fresh()
    api.answer = { _ in FakeAPI.list([], complete: false) }
    await home.cameToFront()
    check(home.today.error != nil && home.today.loads == 0, "an error with Retry, not an empty list")
    api.answer = { FakeAPI.page($0) }
    await home.cameToFront()
    check(home.today.articles.count == 10 && home.today.error == nil, "then the stories")
}

await test("Today without an edition starts at the top on a new visit") {
    let (api, home, clock, _) = fresh()
    api.answer = { _ in FakeAPI.list([FakeAPI.story("a")]) }
    await home.cameToFront()
    let list = home.today.listId
    clock.pass(minutes: 45)
    await home.cameToFront()
    check(home.today.loads == 2 && home.today.listId != list, "a new list")
}

await test("Today reloads on a new visit or when its edition is over an hour old, not before") {
    let (api, home, clock, _) = fresh()
    await home.cameToFront()
    clock.pass(minutes: 20)
    home.visits.stillHere()
    await home.cameToFront()
    check(home.today.loads == 1, "20 minutes: nothing")
    clock.pass(minutes: 31)
    await home.cameToFront()
    check(home.today.loads == 2 && api.calls.last?.refresh == true, "31 minutes away: a new visit")
}

await test("a new visit on another tab reloads it from the top, and Today when it is next opened") {
    let (_, home, clock, _) = fresh()
    await home.cameToFront()
    await home.show(category: "space")
    home.visits.stillHere()
    let list = home.other.listId, today = home.today.listId
    clock.pass(minutes: 40)
    await home.cameToFront()
    check(home.other.loads == 2 && home.other.listId != list, "Space is a new list")
    check(home.today.loads == 1, "Today waits")
    await home.show(category: "all")
    check(home.today.loads == 2 && home.today.listId == today, "then reloads in place")
}

await test("a search belongs to its tab, and its next pages keep it") {
    let (api, home, _, _) = fresh()
    await home.cameToFront()
    await home.show(category: "all", search: "mars")
    check(!home.isToday && home.today.articles.count == 10, "Today waits behind the search")
    home.other.loadMore()
    await settle()
    check(api.calls.last == Call(category: "all", search: "mars", page: 2, perPage: 20, refresh: false), "page 2 of the search")
}

// MARK: - Visits (#502)

await test("new marks: none on a first visit, then what came after the last one ended") {
    let (_, home, clock, store) = fresh()
    let old = FakeAPI.list([FakeAPI.story("old", at: "2026-12-30T10:05:00Z")]).articles[0]
    let new = FakeAPI.list([FakeAPI.story("new", at: "2026-12-30T10:30:00Z")]).articles[0]
    check(!home.visits.arrive() && !home.visits.isNew(new), "a first visit marks nothing")
    clock.pass(minutes: 30)
    check(!home.visits.arrive() && !home.visits.isNew(new), "30 minutes exactly is the same visit")
    clock.now = ISO8601DateFormatter().date(from: "2026-12-30T10:10:00Z")!
    home.visits.stillHere()
    clock.pass(minutes: 40)
    check(home.visits.arrive(), "40 minutes away is a new visit")
    check(home.visits.isNew(new) && !home.visits.isNew(old), "only what came after 10:10")
    clock.pass(minutes: 5)
    let again = Visits(store: store, now: { clock.now })
    check(!again.arrive() && again.isNew(new), "a quick return keeps the marks, after a restart too")
    clock.pass(minutes: -300)
    check(!home.visits.arrive(), "a clock set back starts no visit")
}

// MARK: - Topic sections (#501)

let tabs = ["all", "latest", "ai", "space", "local"].map { id in
    try! JSONDecoder().decode(Category.self, from: JSONSerialization.data(withJSONObject: ["id": id, "name": id.uppercased(), "sourceCount": 1] as [String: Any]))
}
func stories(_ list: [[String: Any]]) -> [Article] { FakeAPI.list(list).articles }
func urls(_ s: TopicSections.Section) -> [String] { if case .loaded(let a) = s.stories { a.map { $0.url.replacingOccurrences(of: "https://n.test/", with: "") } } else { ["\(s.stories)"] } }

await test("sections: four stories, in the reader's order, nothing twice") {
    let s = TopicSections.sections(
        today: stories([FakeAPI.story("t1", also: ["t1b"])]),
        picked: ["space", "gone", "ai", "latest", "all", "space"],
        tabs: tabs,
        lists: [
            "space": .loaded(stories([FakeAPI.story("t1"), FakeAPI.story("t1b"), FakeAPI.story("x", also: ["t1"]), FakeAPI.story("s1", also: ["s1b"]), FakeAPI.story("s2"), FakeAPI.story("s3"), FakeAPI.story("s4"), FakeAPI.story("s5")])),
            "ai": .loaded(stories([FakeAPI.story("s1b"), FakeAPI.story("s5"), FakeAPI.story("a1")])),
        ])
    check(s.map(\.id) == ["space", "ai"], "known topics only: \(s.map(\.id))")
    check(urls(s[0]) == ["s1", "s2", "s3", "s4"], "\(urls(s[0]))")
    check(urls(s[1]) == ["s5", "a1"], "a fifth story doesn't count as shown: \(urls(s[1]))")
    let states = TopicSections.sections(today: [], picked: ["ai", "space", "local"], tabs: tabs, lists: ["space": .failed, "local": .loaded([])])
    check(states.map(\.stories) == [.loading, .failed, .loaded([])], "loading, failed and empty are told apart")
}

await test("sections load after Today, again with each reload, and keep their stories meanwhile") {
    let (api, _, _, store) = fresh()
    store.set(["ai", "space"], forKey: "topics")
    let topics = TopicSections(api: api, store: store)
    topics.update(todayLoads: 0, tabs: tabs)
    topics.update(todayLoads: 1, tabs: [])
    await settle()
    check(api.calls.isEmpty, "not before Today and the tabs")
    topics.update(todayLoads: 1, tabs: tabs)
    topics.update(todayLoads: 1, tabs: tabs)
    await settle()
    check(Set(api.calls.map(\.category)) == ["ai", "space"] && api.calls.count == 2 && api.calls.allSatisfy { $0.perPage == 15 && !$0.refresh }, "15 stories each, once: \(api.calls)")
    api.offline = true
    topics.update(todayLoads: 2, tabs: tabs)
    if case .loaded = topics.lists["ai"] {} else { check(false, "old stories stay while it loads") }
    await settle()
    if case .loaded = topics.lists["ai"] {} else { check(false, "and after it fails") }
    check(api.calls.count == 4 && api.calls.last?.refresh == true, "asked again with refresh")
    topics.picked.append("local")
    topics.update(todayLoads: 2, tabs: tabs)
    await settle()
    check(api.calls.count == 5 && topics.lists["local"] == .failed, "a new topic loads alone")
    api.offline = false
    topics.picked = ["ai", "space"]
    topics.update(todayLoads: 2, tabs: tabs)
    topics.picked = ["local", "ai", "space"]
    topics.update(todayLoads: 2, tabs: tabs)
    await settle()
    check(api.calls.count == 6 && api.calls.last?.category == "local", "picked again, loaded again")
    check(TopicSections(api: api, store: store).picked == ["local", "ai", "space"], "the picks are kept")
}

print("\(checks) checks, \(failures) failed")
exit(failures == 0 ? 0 : 1)
