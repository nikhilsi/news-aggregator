# Drafts for Google Play and the privacy page

**Status:** drafts, Dec 28, 2026. Nothing here is published. Each part needs Nikhil's OK first (#426, #503).

## 1. Privacy page

Three places change on getclearnews.com/privacy. The support page names no phone, so it can stay as it is.

**Cached content.** Now: "article data and images are cached by iOS (URLCache) to improve performance. This cache is managed by the operating system and can be cleared in iOS Settings."

> **Cached content**: images, and on iPhone article data, are kept on your phone for a while so they load faster. You can clear them in your phone's settings, or by removing the app.

**App settings** also names what 2.2 on Android keeps:

> **App settings**: your theme, reader font size, whether each notification is on and at what time, and on Android the topics you pick for Today and when you last visited (to mark new stories). Only the notification settings are sent to us, as described below.

**Notifications.** Now it says "The iPhone app" and names only Apple:

> The apps can send you a morning edition: Today's top story, once a day at the time you pick. They can also send breaking news: one alert when many outlets cover a big story at once, at most one a day. Both are off until you turn them on in Settings.
>
> When you turn either on, the app sends our server these things:
> - An address for notifications: a push token from Apple on iPhone, or a Firebase installation ID from Google on Android. It does not identify you.
> - The time you picked for the morning edition.
> - Your device's time zone, so notifications arrive at the right time where you are.
> - Whether breaking news is on.
>
> We use them only to send these notifications, which Apple's or Google's push service delivers. Nothing else is attached: no name, account, email or location. When you turn both off, they are deleted from our server. They are also deleted when Apple or Google tells us the app is no longer on your device.

**One sentence to check first.** The page says "We do not log IP addresses for tracking purposes." Today the server's own request logs keep searches and article addresses for a few days. Step 10 turns that off (`redact_query_string` in the Worker's log settings). The page then has nothing to add about it.

## 2. Google Play listing

**Name** (30 at most): ClearNews

**Short description** (80 at most, this is 78):

> Today's news in about ten stories. See who covered each one. No ads, no noise.

**Full description**

> ClearNews is a calm news reader. Today is a short brief of about ten stories, refreshed every hour from dozens of outlets. Each story shows once. Every outlet that covered it is one tap away. When you reach the end, you're caught up.
>
> TODAY
> • About ten stories, picked every hour. Every headline is the publisher's own.
> • "Covered by N outlets": see how other outlets reported the same story.
> • Your topics below it: pick the sections you want and their order.
> • Stories that are new since your last visit are marked.
> • "You're all caught up" at the end, with the time of the next edition.
>
> NOTIFICATIONS (off until you turn them on)
> • Morning edition: Today's top story, once a day at the time you pick.
> • Breaking news: one alert when many outlets cover a big story at once. At most one a day, never between 10 PM and 7 AM.
>
> EVERYTHING ELSE
> • Tabs for General, AI, Physical AI, Space, Technology, Science, Seattle, India, Finance, Health, Sports, Entertainment, Feel Good, Offbeat and Travel.
> • A clean reader view with adjustable text size. If a publisher doesn't allow it, the app says so and offers the original.
> • Search across every source.
> • Light, dark and system themes. Phones and tablets.
> • Share any article.
> • No account, no sign-up.
>
> ABOUT THE NEWS
> ClearNews is a news aggregator. It writes no news of its own. Every story names its publisher and its date, and links to the original.
>
> PRIVACY
> No ads, no tracking, no analytics. If you turn on notifications, the app sends an ID for them, your chosen time and your time zone. They're used only to send notifications. Turn notifications off and they're deleted. Full policy: getclearnews.com/privacy.
>
> Questions: support@getclearnews.com

It is the App Store text with three changes. Topics and new marks are added. The line that names Fox News and NPR is left out, because Google lists other companies' names in store text as a problem. "ABOUT THE NEWS" and the email address are added for Google's news rules.

**What's new:** First release on Google Play.

**Category:** News & Magazines. **Contact:** support@getclearnews.com, https://getclearnews.com/support. **Privacy policy:** https://getclearnews.com/privacy.

## 3. Data safety answers, to settle at the form

| Question | Proposed answer |
|-|-|
| Collects or shares data | Yes, collects. Shares nothing: Google delivers the alerts for us, as a service provider |
| Device or other IDs | Yes: the Firebase installation ID. Optional, only with notifications on. For app functions |
| In-app search history, web browsing history | Searches and opened article addresses reach the server to answer the request and are not kept, once the log setting is on. Read Google's definition at the form |
| Encrypted on the way | Yes |
| Can people ask for deletion | Yes: turning both notifications off deletes it at once |

## 4. Pictures

- Icon: `playstore/app-icon-512.png` (made).
- Phone and tablet screenshots: taken from the finished build in step 11, with stories whose photos show no public figures and no publisher's logo. The set follows the App Store's: Today, "Covered by", the reader, notifications, topics, dark.
- A 1024 x 500 banner is required. To design in step 11.
