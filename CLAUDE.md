# ClearNews

A calm news reader: a website, an iPhone app and an Android app on one Cloudflare Worker. The aim is a reader who is caught up in as few taps and minutes as possible. Weigh every change against it.

It is a small project for a few readers, made with care. Prefer the simple way.

Start with [NOW.md](NOW.md). The [README](README.md) lists every doc and what it answers. The CenterEye area is `clearnews`.

## Go ahead, or ask

- Commit and push without asking. One logical change per commit, with the reason in the message.
- These need Nikhil's go each time, because they reach readers or can't be taken back: deploys, store submissions, TestFlight builds for testers, DNS and mail records, secrets, and deleting data.
- New text that readers see needs his OK first.

## Commands

```bash
# The site. The Worker's tests need it built.
cd web && NEXT_PUBLIC_API_URL=/api/v1 npx next build

# The Worker, from worker/
npm test                                    # everything
TZ=UTC npx vitest run test/api.test.ts      # one file
npm run typecheck
scripts/dev.sh start                        # the site with live stories on :8787; then: stop
npm run deploy && npm run verify            # only on Nikhil's go

# iPhone, from the repo's root
ios/tests/run.sh                            # the rules, on the Mac
ios/tests/walk.sh                           # the app, on a simulator

# Android, from android/ClearNews
export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home ANDROID_HOME=~/Library/Android/sdk
./gradlew testDebugUnitTest lintDebug
../scripts/emulator.sh start cn-api37-pixel8a; ../scripts/ui-tests.sh; ../scripts/emulator.sh stop
```

## Easy to get wrong

- **The published apps can't be updated quickly.** Paths, JSON fields, tab ids and the sign-up fields stay as they are. New fields are fine. The list is in `docs/cloudflare-architecture.md`, section 1. After a change to the API or the reader, run the decoder sweep (`docs/deploy-runbook.md`).
- **Cloudflare's login.** The scripts load the ClearNews token. A plain `npx wrangler` command doesn't, and uses another company's login. Load the token first (`docs/deploy-runbook.md`).
- **`npm run deploy` uploads the files on disk,** committed or not. Check `git status` first.
- **Alerts reach real phones.** Never lower the breaking news bar on production for a test.
- **This repo is public.** The keys and both Google files are ignored by git, with copies in `~/.secrets/`. Keep them out of commits, chat and logs.
- **The website and the apps share their rules.** Loading, topic sections and "New" marks: `docs/android-spec.md`, sections 6 and 9. The six counts: `docs/analytics.md`. Change one, then check the other two.
- **`defuddle` stays at 0.19.6.** Another version changes what the reader takes out of a page.
- **Test devices:** only emulators named `cn-` (port 5578) and simulators named `CN`. Never Nikhil's phone. Never `adb kill-server`, since other apps' sessions share it.

## Product rules

- Every word of news on screen is the publisher's. AI only labels, groups and ranks.
- A source whose stories don't open in the reader goes, and gets a replacement that does. Test each candidate through production's reader first.
- General keeps a balance of right- and left-leaning outlets (Fox News and NPR News).
- Headlines in Hindi and other non-Latin scripts stay hidden.
- Readers pick their topics. Nothing is learned from clicks.
- Alerts are off until the reader turns them on.
- The website, the iPhone app and the Android app stay level with each other.
- Store text is short, plain and about the reader. Both stores share it.
- Android ships on Google Play only.

## Docs

They are written mainly for Claude, so fewer is better. Each fact has one home. Leave out what the code already shows. Change the doc in the same commit as the code. Finished work moves from NOW to the CHANGELOG, and finished plans are deleted, since git keeps them.
