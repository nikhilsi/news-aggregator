import Foundation

/// The two calls the Home screen makes. The tests answer them without a network.
protocol StoryAPI {
    func stories(category: String, search: String, page: Int, perPage: Int, refresh: Bool) async throws -> ArticleListResponse
    func categories() async throws -> [Category]
}

extension APIClient: StoryAPI {
    func stories(category: String, search: String, page: Int, perPage: Int, refresh: Bool) async throws -> ArticleListResponse {
        var items = [
            URLQueryItem(name: "page", value: String(page)),
            URLQueryItem(name: "per_page", value: String(perPage)),
        ]
        if category != Category.today {
            items.append(URLQueryItem(name: "category", value: category))
        }
        if !search.isEmpty {
            items.append(URLQueryItem(name: "search", value: search))
        }
        if refresh {
            items.append(URLQueryItem(name: "refresh", value: "true"))
        }
        return try await get("/articles", queryItems: items)
    }

    func categories() async throws -> [Category] {
        try await get("/categories")
    }
}
