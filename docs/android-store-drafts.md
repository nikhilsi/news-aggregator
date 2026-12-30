# Google Play: the store entry

**Status:** prepared Dec 30, 2026, not published. The wording needs Nikhil's OK first (#426, #503).

## 1. Files

- Text: `playstore/metadata/`. It is the App Store's text with these changes: topics and new marks added, the line that names Fox News and NPR left out (Google lists other companies' names in store text as a problem), the news and email lines added for Google's news rules, and Analytics named.
- Icon and banner: `playstore/app-icon-512.png`, `playstore/feature-graphic-1024x500.png`.
- Pictures: `playstore/screenshots/`, taken by `android/scripts/store-shots.sh` from real stories picked by hand: no other company's logo, no known faces, and NASA's own story in the reader.
- The privacy page: `web/public/privacy.html`.

**Category:** News & Magazines. **Contact:** support@getclearnews.com, https://getclearnews.com/support. **Privacy policy:** https://getclearnews.com/privacy.

## 2. Data safety answers, to settle at the form

| Question | Proposed answer |
|-|-|
| Collects or shares data | Yes, collects. Shares nothing: Google delivers alerts and counts use for us, as a service provider |
| Device or other IDs | Yes: the Firebase installation ID and the Analytics app ID. For app functions (alerts) and analytics |
| App interactions | Yes: openings and time in the app, for analytics |
| Approximate location | Yes: the country and city Analytics works out from the internet address, for analytics |
| In-app search history, web browsing history | Not kept: they reach the server to answer the request, and its logs leave them out. Read Google's definition at the form |
| Encrypted on the way | Yes |
| Can people ask for deletion | Turning both notifications off deletes that data at once. For the rest, by email |
