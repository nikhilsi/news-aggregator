# Android 2.2 spec: two independent reviews, answered

**Date:** Dec 28, 2026  
**Reviewed:** version 1 of [docs/android-spec.md](../2026-12-android-2.2-spec.md), before any code  
**Reviewers:** two separate agents. One took the app (25 findings), one took alerts, the server and Google Play (20 findings).  
**Result:** every finding answered in version 2. One was taken in part. The same reviewers then checked version 2 (last section). Section numbers below are the spec's.

## The app

| # | Severity | Finding | Answer |
|-|-|-|-|
| 1 | High | The reader has no state for a failed request | Taken. 8.9: the error text and Retry |
| 2 | High | Photo order is backwards, and the photo blinks at the hand-over | Taken. 8.3: the list's photo first, loaded once and handed to the page |
| 3 | High | "Keep the place" has no method | Taken. 5 and 8.12: rotation keeps the page, a reload returns to the same share of its length |
| 4 | High | A failed refresh is undefined, and the return reload can do nothing | Taken. 6.3 and "Coming back": the list stays, `refresh=true` |
| 5 | High | A new visit reloads only Today | Taken. 6: the current list and the topic sections |
| 6 | High | A new tab opens scrolled down (an old bug) | Taken. 6.2 |
| 7 | High | Five rules from the website's topic sections are missing | Taken. 9, and back goes to Today (3) |
| 8 | Medium | The next-page trigger can loop or stall | Taken. 6.4 |
| 9 | Medium | A 5-minute cache makes lists go back in time | Taken. 6.11: no cache |
| 10 | Medium | Typing changes the search before it runs | Taken. 6.7, with a clear button |
| 11 | Medium | Canceling and error texts are incomplete | Taken. 6.1 and 6.9 |
| 12 | Medium | "Saved on this phone only." would be false | Taken. The sentence is cut (13) |
| 13 | Medium | Three color pairs miss the spec's own contrast rule | Taken. 12 names them |
| 14 | Medium | Two traps in copying the iPhone's reader style | Taken. 8.5 and 8.6 |
| 15 | Medium | Step 5 could pass with a broken reader | Taken. 14 |
| 16 | Medium | Two checks can't be done as written | Taken. The network is stood in for inside OkHttp (15) |
| 17 | Medium | Step 4 depends on later steps | Taken. 14 |
| 18 | Medium | No reading width on tablets | Taken. 8.7 |
| 19 | Medium | The double-tap check can swallow an alert tap | Taken. 5 and 11.1 |
| 20 | Low | Which headline, outlet and date win isn't stated | Taken. 8.4 |
| 21 | Low | The dark start screen can't follow the app before Android 12 | Taken. 12 |
| 22 | Low | Reloading after the page dies can loop | Taken. 8.13: once |
| 23 | Low | Accessibility checks cover less than the line says | Taken. 15 |
| 24 | Low | Cuts: the script, two emulators, a test | Taken. Scripts are off, the emulators and the test are gone |
| 25 | Low | Small text and number gaps | Taken. 4.2, 6.6 and 7 |

## Alerts, the server and Google Play

| # | Severity | Finding | Answer |
|-|-|-|-|
| 1 | High | A shared story record would take alerts from one platform | Taken. 11.2: Android has its own tables, setup and calls |
| 2 | High | One bad ID could silence every Android phone | Taken. 11.2: the phone waits 15 minutes, and live answers are recorded in step 10 |
| 3 | High | No safe test alert, and no proof for iPhone | Taken. Step 10: a script to one phone, the bar is never lowered, iPhone logs compared |
| 4 | High | "Existing tests pass unedited" can't be met | Taken. Step 9 names the one test that changes |
| 5 | High | A missing setting makes every registration fail | Taken. 11.1, and step 10 starts with the live library |
| 6 | Medium | Pushed but not deployed is a trap | Taken. The server is now the last step before Nikhil, and its change deploys alone |
| 7 | Medium | Turning off has no failure path | Taken. 11.1 |
| 8 | Medium | Turning on has gaps | Taken. 11.1 |
| 9 | Medium | The app that ships is never tested with Firebase | Taken. 4.2 and steps 10 and 12 |
| 10 | Medium | The guard against wrong deletes doesn't fit Google's codes | Taken. 11.2: each platform says what its answers mean |
| 11 | Medium | Breaking news reaches only the first 10 seconds of phones | Taken for Android. The iPhone's limit is written down in 11.2 and unchanged |
| 12 | Medium | 1,000 rows is wrong for a public app | Taken. 10,000 |
| 13 | Medium | No notification icon | Taken. 11.1 |
| 14 | Medium | Tap handling is underspecified | Taken. 11.1 |
| 15 | Medium | The "off in Android" line shows at the wrong times | Taken. 11.1 and 13 |
| 16 | Medium | Privacy page and data safety are in the wrong order | Taken. Step 10 |
| 17 | Low | Another app can fake a headline | Taken. 11.1 |
| 18 | Low | The Google Play list is incomplete | Taken. Step 12 |
| 19 | Low | Logs and scripts | Taken. 11.2. `verify.mjs` and the runbook change in step 9 |
| 20 | Low | Cuts: the project ID setting, and committing Firebase's values | Half taken. The setting is gone. The values stay out of the public repo, because GitHub flags Google keys. A release build now fails without them instead |

## Second pass, on version 2

All taken.

| # | Severity | Finding | Answer |
|-|-|-|-|
| 1 | High | No release build could be made until step 10 (both reviewers) | 4.2: only the store bundle fails without Firebase's file |
| 2 | High | Leaving Today for another tab throws it away | 6.2: Today stays in memory |
| 3 | High | Turning a switch off and on quickly can leave a phone silent | 11.1: one call at a time, then compare with the switches |
| 4 | Medium | The rule for "loading more" described the bug, not the fix | 6.1 |
| 5 | Medium | When topic sections reload was only partly said | 6, "Coming back" |
| 6 | Medium | A long list loses its place on a new visit, and step 3 said it wouldn't | 6 and step 3 |
| 7 | Medium | A slow photo wasn't covered | 8.3 |
| 8 | Medium | "The same place" couldn't be judged | 8.12 and step 5 |
| 9 | Medium | Google's 400 answers still overlapped, and nothing scheduled the check | 11.2 and step 10 |
| 10 | Medium | iPhone alerts were checked only while Android was idle | 11.2: Android starts after the iPhone's. One more morning in step 10 |
| 11 | Medium | Sharing the send loop would mean rewriting the iPhone's | 11.2: the iPhone's loops stay as they are |
| 12 | Medium | The "off in Android" line could never show on Android 8 to 12 | 11.1 |
| 13 | Low | No way to see that turning off removed the phone | Step 10 |
| 14 | Low | Two starting points for the reader had no description | 5 and 8.1 |
| 15 | Low | Small mismatches in step numbers, checks and data | 4.1, 6.6, 11.2, steps 8 and 9 |

## Checked by hand before answering

- The shared story record, the test that would fail and the guard's codes: read in `worker/src/notify/` and `worker/test/notify.test.ts`.
- The missing setting: read in Firebase's own source.
- The log setting: in the installed tool's settings list and Cloudflare's docs (`redact_query_string`).

## Bugs the reviews added to the comparison

- Android: a failed next page asks again without end. A new tab opens part way down. Back from Settings leaves Settings highlighted.
- iPhone: a refresh that fails replaces the list with the error, so coming back after an hour with no signal clears Today. Not changed.
