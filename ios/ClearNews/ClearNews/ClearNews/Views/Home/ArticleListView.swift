import SwiftUI

/// One list: Today with its edition, or the cards of a tab or a search.
struct ArticleListView: View {
    let home: HomeModel
    let list: ArticleService
    var onOpen: (ReaderTarget) -> Void
    @Environment(\.horizontalSizeClass) private var sizeClass

    /// 1 column on iPhone (compact), 2 columns on iPad (regular)
    private var columns: [GridItem] {
        sizeClass == .regular
            ? [GridItem(.flexible(), spacing: 16), GridItem(.flexible(), spacing: 16)]
            : [GridItem(.flexible())]
    }

    var body: some View {
        if list.isLoading {
            SkeletonListView()
        } else if let error = list.error {
            ErrorView(message: error) {
                Task { await home.retry() }
            }
        } else if list.articles.isEmpty {
            EmptyStateView()
        } else if let briefAt = list.briefAt {
            // The first tab while the server has a brief (#425). Otherwise the cards, as in 2.0.
            TodayView(home: home, briefAt: briefAt, onOpen: onOpen)
        } else {
            articleList
        }
    }

    private var articleList: some View {
        ScrollView {
            LazyVGrid(columns: columns, spacing: 16) {
                ForEach(list.articles) { article in
                    ArticleCardView(article: article, isNew: home.visits.isNew(article))
                        .onTapGesture {
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            onOpen(ReaderTarget(article))
                        }
                        .accessibilityElement(children: .combine)
                        .accessibilityAddTraits(.isButton)
                        .accessibilityHint("Opens reader view")
                }

                if list.loadMoreFailed {
                    Button("Retry") { list.loadMore() }
                        .buttonStyle(.bordered)
                        .padding()
                } else if list.hasMore {
                    // The end shows: the next page. Asked again after a refresh, which stops a page on its way.
                    ProgressView()
                        .padding()
                        .task(id: "\(list.articles.count) \(list.isRefreshing)") { list.loadMore() }
                } else {
                    // End of feed
                    Text("You're all caught up")
                        .font(.subheadline)
                        .foregroundStyle(.tertiary)
                        .padding(.vertical, 20)
                }
            }
            .padding(.horizontal)
            .padding(.vertical, 8)
        }
        // A new list starts at the top.
        .id(list.listId)
        .refreshable {
            await home.pull()
        }
    }
}
