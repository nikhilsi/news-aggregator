import SwiftUI

/// "Your topics" below the finish line: a few stories from each topic the reader picked (#501).
struct TopicSectionsView: View {
    let sections: [TopicSections.Section]
    let isNew: (Article) -> Bool
    var onOpen: (ReaderTarget) -> Void
    var onSeeAll: (String) -> Void
    var onEdit: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack {
                Text("Your topics")
                    .font(.subheadline.bold())
                    .foregroundStyle(.secondary)
                    .accessibilityAddTraits(.isHeader)
                Spacer()
                Button("Edit topics", action: onEdit)
                    .font(.subheadline)
            }
            if sections.isEmpty {
                quiet("No topics picked. Use Edit topics to add sections here.")
            }
            ForEach(sections) { section in
                HStack(alignment: .firstTextBaseline) {
                    Text(section.name)
                        .font(.headline)
                        .accessibilityAddTraits(.isHeader)
                    Spacer()
                    Button("See all") { onSeeAll(section.id) }
                        .font(.subheadline)
                        .accessibilityLabel("See all in \(section.name)")
                }
                .padding(.top, 20)
                .padding(.bottom, 6)
                Rectangle()
                    .fill(.primary)
                    .frame(height: 2)
                    .accessibilityHidden(true)
                switch section.stories {
                case .failed:
                    quiet("Could not load \(section.name).")
                case .loading:
                    placeholder
                case .loaded(let stories) where stories.isEmpty:
                    quiet("Nothing beyond what Today shows.")
                case .loaded(let stories):
                    ForEach(Array(stories.enumerated()), id: \.element.url) { index, story in
                        if index > 0 { Divider() }
                        let place = StoryPlace(.topics, topic: section.id, position: index + 1, tab: Category.today)
                        StoryRow(article: story, place: place, isNew: isNew(story), photo: false, onOpen: onOpen)
                    }
                }
            }
        }
        .buttonStyle(.borderless)
        .tint(.storyLink)
        .padding(.bottom, 24)
    }

    private func quiet(_ text: String) -> some View {
        Text(text)
            .font(.subheadline)
            .foregroundStyle(.secondary)
            .padding(.vertical, 12)
    }

    private var placeholder: some View {
        VStack(alignment: .leading, spacing: 16) {
            ForEach(0..<3, id: \.self) { _ in
                VStack(alignment: .leading, spacing: 8) {
                    RoundedRectangle(cornerRadius: 4).frame(height: 14)
                    RoundedRectangle(cornerRadius: 4).frame(width: 120, height: 10)
                }
            }
        }
        .foregroundStyle(Color(.systemGray5))
        .padding(.vertical, 12)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("Loading")
    }
}
