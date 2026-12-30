import SwiftUI

/// Which topics show under Today, and their order (#501). Every change is kept at once.
struct EditTopicsView: View {
    let topics: TopicSections
    let tabs: [Category]
    @Environment(\.dismiss) private var dismiss

    private var chosen: [String] { TopicSections.known(topics.picked, tabs: tabs) }
    private var others: [Category] { TopicSections.available(tabs).filter { !chosen.contains($0.id) } }

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(chosen, id: \.self) { id in
                        row(id, name: tabs.first { $0.id == id }?.name ?? id, picked: true)
                    }
                    .onMove { from, to in
                        var ids = chosen
                        ids.move(fromOffsets: from, toOffset: to)
                        topics.picked = ids
                    }
                } header: {
                    Text("Pick the sections shown under Today and their order.")
                        .font(.subheadline)
                        .textCase(nil)
                }
                Section {
                    // Not by id: a row that kept its identity across the sections came without its handle.
                    ForEach(others, id: \.self) { topic in
                        row(topic.id, name: topic.name, picked: false)
                    }
                }
                Section {
                    Button("Reset to the defaults") {
                        withAnimation { topics.picked = TopicSections.defaults }
                    }
                }
            }
            // Shows the handles that move a row. There is nothing to delete.
            .environment(\.editMode, .constant(.active))
            .navigationTitle("Edit topics")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
    }

    private func row(_ id: String, name: String, picked: Bool) -> some View {
        Button {
            withAnimation { topics.picked = picked ? chosen.filter { $0 != id } : chosen + [id] }
        } label: {
            HStack(spacing: 12) {
                Image(systemName: picked ? "checkmark.circle.fill" : "circle")
                    .foregroundStyle(picked ? Color.blue : Color.secondary)
                    .imageScale(.large)
                Text(name)
                    .foregroundStyle(.primary)
                Spacer(minLength: 0)
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityElement(children: .combine)
        .accessibilityAddTraits(picked ? .isSelected : [])
    }
}
