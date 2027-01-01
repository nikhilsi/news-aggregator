> Archived Dec 31, 2026. What is true today: [the Android README](../../android/ClearNews/README.md).

# Google Play: the store entry

**Status:** live on Google Play since Dec 30, 2026 with the first approved text. Nikhil approved a second version the same day. It is live since Dec 31, 2026 (#503). `playstore/metadata/` now holds the text for 2.3.0.

## 1. Files

- Text: `playstore/metadata/`, written new on Dec 30, 2026 in plain sentences. The first draft followed the App Store's text, and Nikhil turned it down as AI-sounding. The App Store has the same new wording since iPhone 2.2 (Dec 30, 2026).
- Icon and banner: `playstore/app-icon-512.png`, `playstore/feature-graphic-1024x500.png`.
- Pictures: `playstore/screenshots/`, taken by `android/scripts/store-shots.sh` from real stories picked by hand: no other company's logo, no known faces, and NASA's own story in the reader.
- The privacy page: `web/public/privacy.html`.

**Category:** News & Magazines. **Contact:** support@getclearnews.com, https://getclearnews.com/support. **Privacy policy:** https://getclearnews.com/privacy.

## 2. Data safety answers, to settle at the form

| Question | Proposed answer |
|-|-|
| Collects or shares data | Yes, collects. Shares nothing: Google delivers alerts and counts use for us, as a service provider |
| Device or other IDs | Yes: the Firebase installation ID and the Analytics app ID. For app functions (alerts) and analytics |
| App interactions | Yes: openings, time in the app, and from 2.3.0 the tabs and stories opened (topic and outlet, never the headline), for analytics |
| Approximate location | Yes: the country and city Analytics works out from the internet address, for analytics |
| In-app search history, web browsing history | Not kept: they reach the server to answer the request, and its logs leave them out. Read Google's definition at the form |
| Encrypted on the way | Yes |
| Can people ask for deletion | Turning both notifications off deletes that data at once. The counts can't be deleted for one person: the app never shows its random number. Google deletes them by itself (privacy page) |
