import FirebaseAnalytics
import FirebaseCore
import Foundation

/// Google Analytics (docs/analytics.md): the six counts, and how many people use the app and how often. The build of
/// Google's library without its advertising parts. Info.plist turns off what is left of them.
enum GoogleAnalytics {
    /// Off without GoogleService-Info.plist, which isn't in the public repo, in test builds, and in Europe, where an
    /// app has to ask the reader first.
    static func start() {
        #if DEBUG
        CountLog.start()
        #else
        guard let file = Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist"),
              let options = FirebaseOptions(contentsOfFile: file),
              !Self.inEurope(TimeZone.current.identifier) else { return }
        FirebaseApp.configure(options: options)
        #endif
    }

    static func send(_ name: String, _ facts: [String: Any]) {
        #if DEBUG
        CountLog.add(name, facts)
        #else
        if FirebaseApp.app() != nil { Analytics.logEvent(name, parameters: facts) }
        #endif
    }

    /// By the phone's time zone, which needs no permission. A little wider than the EU: better one country too many.
    /// The website and the Android app have the same list (web/src/lib/analytics.ts, Counting.kt).
    static func inEurope(_ timeZone: String) -> Bool {
        timeZone.hasPrefix("Europe/") || elsewhere.contains(timeZone)
    }

    /// Places in the EU, Iceland and Norway whose time zones have other names, and the zone that says nothing.
    private static let elsewhere: Set = [
        "Atlantic/Azores", "Atlantic/Canary", "Atlantic/Madeira", "Atlantic/Reykjavik",
        "Arctic/Longyearbyen", "Africa/Ceuta", "Asia/Nicosia", "Asia/Famagusta",
        "America/Cayenne", "America/Guadeloupe", "America/Marigot", "America/Martinique",
        "Indian/Mayotte", "Indian/Reunion", "UTC", "Etc/UTC", "GMT",
    ]
}

#if DEBUG
/// The counts of a test build, one a line, in the file named by COUNTS_FILE. Nothing goes to Google.
/// ios/ClearNews/ClearNews/ClearNewsUITests reads it.
enum CountLog {
    /// A test starts as a first visit.
    static func start() {
        guard ProcessInfo.processInfo.environment["FRESH"] != nil, let id = Bundle.main.bundleIdentifier else { return }
        UserDefaults.standard.removePersistentDomain(forName: id)
    }

    static func add(_ name: String, _ facts: [String: Any]) {
        guard let path = ProcessInfo.processInfo.environment["COUNTS_FILE"] else { return }
        let line = ([name] + facts.sorted { $0.key < $1.key }.map { "\($0.key)=\($0.value)" }).joined(separator: " ") + "\n"
        let before = (try? String(contentsOfFile: path, encoding: .utf8)) ?? ""
        try? (before + line).write(toFile: path, atomically: true, encoding: .utf8)
    }
}
#endif
