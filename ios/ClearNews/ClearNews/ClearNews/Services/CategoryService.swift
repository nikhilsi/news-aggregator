import Foundation

@MainActor
@Observable
final class CategoryService {
    private(set) var categories: [Category] = []

    private let api: StoryAPI
    private var load: Task<Void, Never>?

    init(api: StoryAPI) {
        self.api = api
    }

    /// Asked for with every list until they are there: after an offline start they used to stay missing (#799).
    /// The stories show without tabs meanwhile. `again` doesn't wait for a request that may hang.
    func fetchIfMissing(again: Bool = false) {
        guard categories.isEmpty, again || load == nil else { return }
        load?.cancel()
        load = Task {
            let answer = try? await api.categories()
            if Task.isCancelled { return }
            if let answer { categories = answer }
            load = nil
        }
    }
}
