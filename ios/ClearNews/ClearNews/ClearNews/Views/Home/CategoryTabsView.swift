import SwiftUI

struct CategoryTabsView: View {
    let categories: [Category]
    let selected: String
    var onSelect: (String) -> Void
    @ScaledMetric(relativeTo: .subheadline) private var hPadding: CGFloat = 14
    @ScaledMetric(relativeTo: .subheadline) private var vPadding: CGFloat = 8

    var body: some View {
        ScrollViewReader { row in
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(categories) { category in
                        let isSelected = category.id == selected

                        Button {
                            UIImpactFeedbackGenerator(style: .light).impactOccurred()
                            onSelect(category.id)
                        } label: {
                            Text(category.name)
                                .font(.subheadline)
                                .fontWeight(.medium)
                                .padding(.horizontal, hPadding)
                                .padding(.vertical, vPadding)
                                .background(
                                    isSelected
                                        ? Color.blue.opacity(0.15)
                                        : Color(.systemGray6)
                                )
                                .foregroundStyle(isSelected ? .blue : .secondary)
                                .clipShape(Capsule())
                        }
                        .buttonStyle(.plain)
                        .accessibilityAddTraits(isSelected ? .isSelected : [])
                        .id(category.id)
                    }
                }
                .padding(.horizontal)
                .padding(.vertical, 4)
            }
            // A tab opened from Today's "See all" can be out of sight.
            .onChange(of: selected) { _, id in
                withAnimation { row.scrollTo(id, anchor: .center) }
            }
        }
    }
}
