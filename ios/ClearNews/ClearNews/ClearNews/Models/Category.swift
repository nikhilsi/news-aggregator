import Foundation

struct Category: Codable, Identifiable, Hashable {
    let id: String
    let name: String
    let sourceCount: Int

    /// The first tab, and the one with everything. The rest are topics.
    static let today = "all"
    static let latest = "latest"
}
