import SwiftUI

/// The Today screen (#425, iOS 2.1): the hourly brief as numbered compact rows,
/// then a finish line and the reader's topics (#501). The server picks and orders the stories; every headline
/// shown is the publisher's own. Matches the web's TodayView.tsx.
struct TodayView: View {
    let home: HomeModel
    let briefAt: Date
    var onOpen: (ReaderTarget) -> Void
    @State private var editingTopics = false
    @Environment(\.dynamicTypeSize) private var typeSize
    private var notifications = NotificationService.shared
    private var articles: [Article] { home.today.articles }

    init(home: HomeModel, briefAt: Date, onOpen: @escaping (ReaderTarget) -> Void) {
        self.home = home
        self.briefAt = briefAt
        self.onOpen = onOpen
    }

    /// A readable column on iPad, as the web's max-w-3xl.
    private static let maxWidth: CGFloat = 700

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                header
                    .padding(.bottom, 12)
                Divider()
                // By position: the brief is ordered. The id resets a row (its open outlet list)
                // when another story moves into its place.
                ForEach(Array(articles.enumerated()), id: \.offset) { index, article in
                    let place = StoryPlace(.today, topic: article.mainTopic, position: index + 1, tab: Category.today)
                    StoryRow(number: index + 1, article: article, place: place, isNew: home.visits.isNew(article), onOpen: onOpen)
                        .id(article.url)
                    Divider()
                }
                caughtUp
                    // Only when it comes on screen: a list that was left at the end says nothing until it is scrolled.
                    .onGeometryChange(for: Bool.self) { Self.isOnScreen($0) } action: { onScreen in
                        if onScreen, home.isToday { home.counts.caughtUp() }
                    }
                if !notifications.offerDone && !notifications.isOn {
                    morningOffer
                }
                if !home.tabs.categories.isEmpty {
                    TopicSectionsView(
                        sections: TopicSections.sections(
                            today: articles, picked: home.topics.picked, tabs: home.tabs.categories, lists: home.topics.lists
                        ),
                        isNew: home.visits.isNew,
                        onOpen: onOpen,
                        onSeeAll: { id in Task { await home.choose(tab: id) } },
                        onEdit: { editingTopics = true }
                    )
                }
            }
            .frame(maxWidth: Self.maxWidth)
            .frame(maxWidth: .infinity)
            .padding(.horizontal)
            .padding(.top, 8)
        }
        .refreshable {
            await home.pull()
        }
        .sheet(isPresented: $editingTopics) {
            EditTopicsView(topics: home.topics, tabs: home.tabs.categories)
        }
        // A tapped notification opens its story, which this sheet would hold back.
        .onChange(of: notifications.openTarget) { _, target in
            if target != nil { editingTopics = false }
        }
        // After each load of Today, when the tabs arrive, and when the picks change.
        .onChange(of: TopicsKey(loads: home.today.loads, tabs: home.tabs.categories, picked: home.topics.picked), initial: true) { _, key in
            home.topics.update(todayLoads: key.loads, tabs: key.tabs)
        }
    }

    /// Whether the words are in the part of the list that shows, above the bar at the bottom.
    private nonisolated static func isOnScreen(_ line: GeometryProxy) -> Bool {
        guard let visible = line.bounds(of: .scrollView) else { return false }
        return visible.maxY - line.safeAreaInsets.bottom > line.size.height / 2
    }

    private var header: some View {
        VStack(alignment: .leading, spacing: 8) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Today")
                    .font(.title2.bold())
                Text(Date.now.formatted(.dateTime.weekday(.wide).month(.wide).day()))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            // Redrawn every minute, so "updated" stays true while the app sits open.
            TimelineView(.everyMinute) { _ in
                // One line where it fits, then two. At large text sizes each has its own.
                ViewThatFits(in: .horizontal) {
                    HStack(spacing: 8) { edition; fresh }
                    VStack(alignment: .leading, spacing: 6) {
                        HStack(spacing: 8) { edition }
                        fresh
                    }
                    VStack(alignment: .leading, spacing: 6) { edition; fresh }
                }
            }
        }
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private var edition: some View {
        Chip(text: articles.count == 1 ? "1 story" : "\(articles.count) stories", look: .count)
        Chip(text: "updated \(RelativeTimeText.format(briefAt))", look: .quiet)
    }

    @ViewBuilder private var fresh: some View {
        let count = articles.filter(home.visits.isNew).count
        if count > 0 {
            Chip(text: "\(count) new since your last visit", look: .new)
        }
    }

    /// Shown once: the morning edition, offered where a reader has just finished Today (#435).
    private var morningOffer: some View {
        // In a row, or stacked at the largest text sizes.
        let layout = typeSize.isAccessibilitySize
            ? AnyLayout(VStackLayout(alignment: .leading, spacing: 12))
            : AnyLayout(HStackLayout(spacing: 12))
        return layout {
            Image(systemName: "bell")
                .foregroundStyle(.secondary)
                .accessibilityHidden(true)
            Text("Get this every morning at \(notifications.timeLabel).")
                .font(.subheadline)
                .frame(maxWidth: .infinity, alignment: .leading)
            Button("Turn on") {
                Task { await notifications.turnOn() }
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.small)
            Button {
                notifications.dismissOffer()
            } label: {
                Image(systemName: "xmark")
                    .foregroundStyle(.secondary)
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Not now")
        }
        .padding(12)
        .background(Color(.secondarySystemBackground))
        .clipShape(RoundedRectangle(cornerRadius: 12))
        .padding(.bottom, 24)
    }

    private var caughtUp: some View {
        let next = briefAt.addingTimeInterval(HomeModel.editionInterval)
        return TimelineView(.everyMinute) { context in
            VStack(spacing: 4) {
                Text("You're all caught up.")
                    .font(.headline)
                    // green-700 / green-400: the system green is too light to read on white.
                    .foregroundStyle(Color(light: 0x15803D, dark: 0x4ADE80))
                Text(next > context.date
                    ? "The next edition is due around \(next.formatted(date: .omitted, time: .shortened))."
                    : "The next edition is due shortly.")
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 28)
            .accessibilityElement(children: .combine)
            .accessibilityIdentifier("caughtUp")
        }
    }
}

/// What the topic sections depend on.
private struct TopicsKey: Equatable {
    let loads: Int
    let tabs: [Category]
    let picked: [String]
}

/// A rounded label in Today's header.
private struct Chip: View {
    enum Look { case count, quiet, new }
    let text: String
    let look: Look

    /// The web's chips: blue-800 on blue-100 (blue-200 on blue-900 in dark), and white on blue-600 for new stories.
    private var colors: (text: Color, back: Color) {
        switch look {
        case .count: (Color(light: 0x1E40AF, dark: 0xBFDBFE), Color(light: 0xDBEAFE, dark: 0x1E3A8A))
        case .quiet: (.secondary, Color(.systemGray5))
        case .new: (.white, .newMark)
        }
    }

    var body: some View {
        Text(text)
            .font(.caption.weight(look == .quiet ? .regular : .semibold))
            .padding(.horizontal, 10)
            .padding(.vertical, 4)
            .background(colors.back)
            .foregroundStyle(colors.text)
            .clipShape(RoundedRectangle(cornerRadius: 12))
    }
}
