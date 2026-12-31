import Foundation

/// What the reader opens: an article from a list, or another outlet's headline
/// from a "Covered by N outlets" list. Coverage entries carry no photo or date,
/// and the server often has none for them either, so the reader falls back to
/// what is known here.
struct ReaderTarget: Identifiable, Hashable {
    let url: String
    let title: String
    let sourceName: String
    let imageUrl: String?
    let publishedAt: Date?
    /// Where it was opened from, for the counts.
    let place: StoryPlace

    var id: String { url }

    init(_ article: Article, _ place: StoryPlace) {
        self.place = place
        url = article.url
        title = article.title
        sourceName = article.sourceName
        imageUrl = article.imageUrl
        publishedAt = article.publishedAt
    }

    /// A story from a tapped morning edition (#435): its address, headline and outlet.
    init(url: String, title: String, sourceName: String) {
        self.url = url
        self.title = title
        self.sourceName = sourceName
        imageUrl = nil
        publishedAt = nil
        place = StoryPlace(.alert)
    }

    /// Another outlet's headline, under a story at `place`.
    init(_ coverage: Coverage, _ place: StoryPlace) {
        self.place = StoryPlace(.coverage, topic: place.topic, position: place.position, tab: place.tab)
        url = coverage.url
        title = coverage.title
        sourceName = coverage.sourceName
        imageUrl = nil
        publishedAt = nil
    }
}

/// Where a story was opened from, for the counts (docs/analytics.md).
struct StoryPlace: Hashable {
    enum Origin: String { case today, coverage, topics, tab, search, alert }
    let openedFrom: Origin
    let topic: String?
    /// Its place in the list, from 1.
    let position: Int?
    let tab: String?

    init(_ openedFrom: Origin, topic: String? = nil, position: Int? = nil, tab: String? = nil) {
        self.openedFrom = openedFrom
        self.topic = topic
        self.position = position
        self.tab = tab
    }
}
