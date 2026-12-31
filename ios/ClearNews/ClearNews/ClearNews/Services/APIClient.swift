import Foundation

enum APIError: LocalizedError {
    case invalidURL
    case httpError(statusCode: Int, detail: String?)
    case decodingError(Error)
    case networkError(Error)
    /// The server has no stories yet, right after a start.
    case notReady

    var isTimeout: Bool {
        if case .networkError(let error) = self { (error as NSError).code == NSURLErrorTimedOut } else { false }
    }

    var errorDescription: String? {
        switch self {
        case .invalidURL:
            return "Invalid URL"
        case .httpError(let statusCode, let detail):
            return detail ?? "Server error (\(statusCode))"
        case .decodingError, .notReady:
            return "Failed to process server response"
        case .networkError(let error):
            if (error as NSError).code == NSURLErrorNotConnectedToInternet {
                return "No internet connection"
            }
            if (error as NSError).code == NSURLErrorTimedOut {
                return "Request timed out"
            }
            return "Network error: \(error.localizedDescription)"
        }
    }
}

final class APIClient {
    static let shared = APIClient()

    private let session: URLSession
    private let decoder: JSONDecoder

    private init() {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 30
        config.timeoutIntervalForResource = 60
        session = URLSession(configuration: config)

        decoder = Self.makeDecoder()
    }

    /// How every answer is read. The tests read their made-up answers with it too.
    static func makeDecoder() -> JSONDecoder {
        let decoder = JSONDecoder()
        decoder.keyDecodingStrategy = .convertFromSnakeCase
        decoder.dateDecodingStrategy = .custom { decoder in
            let container = try decoder.singleValueContainer()
            let string = try container.decode(String.self)

            // Try ISO 8601 with fractional seconds first, then without
            let formatters = [
                APIClient.isoFormatterWithFractional,
                APIClient.isoFormatter
            ]
            for formatter in formatters {
                if let date = formatter.date(from: string) {
                    return date
                }
            }
            throw DecodingError.dataCorruptedError(
                in: container,
                debugDescription: "Cannot decode date: \(string)"
            )
        }
        return decoder
    }

    // MARK: - Date Formatters

    nonisolated(unsafe) private static let isoFormatter: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime]
        return f
    }()

    nonisolated(unsafe) private static let isoFormatterWithFractional: ISO8601DateFormatter = {
        let f = ISO8601DateFormatter()
        f.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return f
    }()

    // MARK: - Public API

    /// Health check — hits /health at root (not under /api/v1)
    func healthCheck() async throws -> HealthResponse {
        guard let url = URL(string: Constants.baseURL + "/health") else {
            throw APIError.invalidURL
        }
        let request = URLRequest(url: url)
        return try await execute(request)
    }

    func get<T: Decodable>(_ path: String, queryItems: [URLQueryItem]? = nil) async throws -> T {
        let request = try buildRequest(path: path, queryItems: queryItems, method: "GET")
        return try await execute(request)
    }

    /// A JSON POST whose answer has no body (204), such as the morning edition sign-up (#435).
    func post<B: Encodable>(_ path: String, body: B) async throws {
        var request = try buildRequest(path: path, method: "POST")
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONEncoder().encode(body)
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            throw APIError.networkError(error)
        }
        let status = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200...299).contains(status) else {
            let detail = try? JSONDecoder().decode(ErrorDetail.self, from: data).detail
            throw APIError.httpError(statusCode: status, detail: detail)
        }
    }

    // MARK: - Private

    private func buildRequest(
        path: String,
        queryItems: [URLQueryItem]? = nil,
        method: String
    ) throws -> URLRequest {
        guard var components = URLComponents(string: Constants.apiBaseURL + path) else {
            throw APIError.invalidURL
        }
        if let queryItems, !queryItems.isEmpty {
            components.queryItems = queryItems
        }
        guard let url = components.url else {
            throw APIError.invalidURL
        }

        var request = URLRequest(url: url)
        request.httpMethod = method

        return request
    }

    private func execute<T: Decodable>(_ request: URLRequest) async throws -> T {
        let data: Data
        let response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            throw APIError.networkError(error)
        }

        guard let httpResponse = response as? HTTPURLResponse else {
            throw APIError.networkError(
                NSError(domain: "APIClient", code: -1, userInfo: [NSLocalizedDescriptionKey: "Invalid response"])
            )
        }

        guard (200...299).contains(httpResponse.statusCode) else {
            // Try to extract FastAPI's { detail: "..." } error message
            let detail = try? JSONDecoder().decode(ErrorDetail.self, from: data).detail
            throw APIError.httpError(statusCode: httpResponse.statusCode, detail: detail)
        }

        do {
            return try decoder.decode(T.self, from: data)
        } catch {
            throw APIError.decodingError(error)
        }
    }
}

// FastAPI error response shape
private struct ErrorDetail: Decodable {
    let detail: String
}

struct HealthResponse: Decodable {
    let status: String
}
