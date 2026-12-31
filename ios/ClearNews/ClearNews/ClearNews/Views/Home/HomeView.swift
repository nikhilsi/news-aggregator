import SwiftUI

/// Whether the reader sees Today's edition, and which load of it.
private struct TodayOnScreen: Equatable {
    let shows: Bool
    let loads: Int
}

struct HomeView: View {
    let home: HomeModel
    /// Whether this tab shows, and not Settings.
    let isShowing: Bool
    @Environment(\.scenePhase) private var scenePhase
    @State private var searchText = ""
    @State private var selectedTarget: ReaderTarget?
    private var notifications = NotificationService.shared

    init(home: HomeModel, isShowing: Bool) {
        self.home = home
        self.isShowing = isShowing
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 0) {
                // Category pills — only show once loaded
                if !home.tabs.categories.isEmpty {
                    CategoryTabsView(categories: home.tabs.categories, selected: home.category) { id in
                        Task { await home.choose(tab: id, search: home.search) }
                    }
                }

                ZStack {
                    // Today stays behind the other tabs, so going back finds it where it was.
                    ArticleListView(home: home, list: home.today, onOpen: open)
                        .opacity(home.isToday ? 1 : 0)
                        .allowsHitTesting(home.isToday)
                        .accessibilityHidden(!home.isToday)
                    if !home.isToday {
                        ArticleListView(home: home, list: home.other, onOpen: open)
                    }
                }
            }
            .overlay(alignment: .bottom) { pullMessage }
            .navigationTitle("ClearNews")
            // A small title in the bar: the large one took room from the stories (#425).
            .navigationBarTitleDisplayMode(.inline)
            .searchable(text: $searchText, prompt: "Search articles")
        }
        .sheet(item: $selectedTarget) { target in
            ReaderView(target: target, counts: home.counts)
        }
        .task(id: searchText) {
            // Skip if search hasn't changed (e.g., on initial appear)
            let search = searchText.trimmingCharacters(in: .whitespaces)
            guard search != home.search else { return }
            // Debounce: wait 400ms after user stops typing
            if !search.isEmpty { try? await Task.sleep(for: .milliseconds(400)) }
            guard !Task.isCancelled else { return }
            // Its own task: the next key must not cancel a request on its way.
            Task { await home.show(category: home.category, search: search) }
        }
        // A tapped morning edition: its story in the reader, with Today behind it (#435).
        .onChange(of: notifications.openTarget) { _, target in
            openFromNotification(target)
        }
        .onAppear {
            openFromNotification(notifications.openTarget)
        }
        .onChange(of: scenePhase, initial: true) { old, phase in
            if phase == .active {
                Task { await home.cameToFront() }
            } else if old == .active {
                home.wentAway()
            }
        }
        // Again with each load, so a return visit counts too.
        .onChange(of: TodayOnScreen(shows: isShowing && home.isToday && home.today.briefAt != nil && selectedTarget == nil, loads: home.today.loads), initial: true) { _, today in
            if today.shows { home.counts.today() }
        }
        .task(id: scenePhase) {
            // Noted each minute on screen, in case the app is closed without a word.
            while scenePhase == .active, (try? await Task.sleep(for: .seconds(60))) != nil {
                home.visits.stillHere()
            }
        }
    }

    private func open(_ target: ReaderTarget) {
        selectedTarget = target
    }

    /// Why a pull failed, for a few seconds. The stories stay.
    @ViewBuilder private var pullMessage: some View {
        if let message = home.message {
            Text(message)
                .font(.subheadline)
                .padding(.horizontal, 16)
                .padding(.vertical, 10)
                .background(.regularMaterial, in: Capsule())
                .padding(.bottom, 12)
                .transition(.opacity)
                .task(id: message) {
                    AccessibilityNotification.Announcement(message).post()
                    try? await Task.sleep(for: .seconds(4))
                    withAnimation { home.message = nil }
                }
        }
    }

    private func openFromNotification(_ target: ReaderTarget?) {
        guard let target else { return }
        notifications.openTarget = nil
        searchText = ""
        Task { await home.show(category: Category.today) }
        selectedTarget = target
    }
}
