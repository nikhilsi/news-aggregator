import SwiftUI

/// One story in Today or in a topic section: number, headline, source and time, marks, outlets, photo.
struct StoryRow: View {
    /// Its place in Today. The sections have none.
    var number: Int?
    let article: Article
    /// Where the row is, for the counts.
    let place: StoryPlace
    var isNew = false
    var photo = true
    var onOpen: (ReaderTarget) -> Void
    @Environment(\.dynamicTypeSize) private var typeSize
    @ScaledMetric(relativeTo: .headline) private var numberWidth: CGFloat = 22

    var body: some View {
        HStack(alignment: .top, spacing: 12) {
            if let number {
                Text("\(number)")
                    .font(.headline.monospacedDigit())
                    .foregroundStyle(.tertiary)
                    .frame(minWidth: numberWidth, alignment: .leading)
                    .accessibilityHidden(true)
            }

            VStack(alignment: .leading, spacing: 6) {
                VStack(alignment: .leading, spacing: 4) {
                    Text(article.title)
                        .font(.headline)
                        .foregroundStyle(.primary)
                        // Three lines would cut most headlines at the largest text sizes.
                        .lineLimit(typeSize.isAccessibilitySize ? nil : 3)
                    // One line, or each on its own at the largest text sizes.
                    ViewThatFits(in: .horizontal) {
                        HStack(spacing: 8) { origin }
                        VStack(alignment: .leading, spacing: 4) { origin }
                    }
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    BalanceMarks(article: article)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .contentShape(Rectangle())
                .onTapGesture { open() }
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.isButton)
                .accessibilityHint("Opens reader view")
                .accessibilityIdentifier("story")

                CoverageList(article: article, place: place, onOpen: onOpen)
            }

            if photo, let imageUrl = article.imageUrl, let url = URL(string: imageUrl) {
                Thumb(url: url)
                    .onTapGesture { open() }
            }
        }
        .padding(.vertical, 12)
    }

    @ViewBuilder private var origin: some View {
        Text(article.sourceName)
            .fontWeight(.medium)
        if let publishedAt = article.publishedAt {
            // Stays true while the app sits open, like Today's header.
            TimelineView(.everyMinute) { _ in
                Text(RelativeTimeText.format(publishedAt))
            }
        }
        if isNew { NewMark() }
    }

    private func open() {
        UIImpactFeedbackGenerator(style: .light).impactOccurred()
        onOpen(ReaderTarget(article, place))
    }
}
