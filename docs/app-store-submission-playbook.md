# App Store: releasing a new version

How a ClearNews update gets to TestFlight and the App Store. The first submission (account, icon, categories, tester group, every API body) is done: [archive/2026-02-app-store-first-submission.md](archive/2026-02-app-store-first-submission.md).

Uploads and submissions each need Nikhil's go. So does a TestFlight build for the Family Testers, since they get an email.

## 1. Before you start

- Raise the version and the build number, and run the tests: [ios/README.md](../ios/README.md).
- Update `appstore/metadata/`. Nikhil approves the text, and it gets a pass for AI tells.
- If the app collects something new, change `PrivacyInfo.xcprivacy`, `web/public/privacy.html` and App Privacy (section 5).

**The API.** App Store Connect key `5R9VGXLC4T`, file `~/.secrets/apple/AuthKey_5R9VGXLC4T.p8`. The issuer ID is in `ios/scripts/testflight-upload.sh`. The app's ID is `6759177704`. A login token lasts at most 20 minutes:

```python
import jwt, time
now = int(time.time())
token = jwt.encode({'iss': ISSUER, 'iat': now, 'exp': now + 1200, 'aud': 'appstoreconnect-v1'},
                   open(KEY_FILE).read(), algorithm='ES256', headers={'kid': KEY_ID})
```

Every call goes to `https://api.appstoreconnect.apple.com` with `Authorization: Bearer <token>`.

## 2. Upload the build

`ios/scripts/testflight-upload.sh`. Then wait until the build is processed: `GET /v1/builds?filter[app]=6759177704&sort=-uploadedDate&limit=1` shows `processingState` `VALID`.

## 3. Create the version and submit

1. `POST /v1/appStoreVersions` with the version number, platform `IOS` and `releaseType` `AFTER_APPROVAL`, which means it goes live by itself.
2. Attach the build: `PATCH /v1/appStoreVersions/{id}/relationships/build`.
3. Set the text: `GET /v1/appStoreVersions/{id}/appStoreVersionLocalizations`, then `PATCH /v1/appStoreVersionLocalizations/{id}` with `description`, `keywords` and `whatsNew`. `whatsNew` works only once a build is attached.
4. Set the review notes: `PATCH /v1/appStoreReviewDetails/{id}`, or `POST` when the version has none.
5. Read everything back and compare it with `appstore/metadata/`.
6. Submit, in three calls: `POST /v1/reviewSubmissions` (platform `IOS`), `POST /v1/reviewSubmissionItems` with the version, then `PATCH /v1/reviewSubmissions/{id}` with `submitted: true`. If the second fails, an empty submission stays in `READY_FOR_REVIEW`. Use it again.
7. The version should now say `WAITING_FOR_REVIEW`.

TestFlight can be skipped: upload, create the version, attach and submit. No tester gets an email.

**Screenshots** are copied from the last version. To replace them, delete the copies, upload the new ones and set their order. An upload has three steps: reserve, send the parts, confirm with the file's MD5. Wait until each one's `assetDeliveryState` is `COMPLETE`. Sizes have to match exactly: 1320 x 2868 for the 6.9-inch iPhone, 2064 x 2752 for the 13-inch iPad.

## 4. TestFlight

1. Set the "What to Test" text: `POST /v1/betaBuildLocalizations`. Show it to Nikhil first.
2. Add the build to the group: `POST /v1/betaGroups/{id}/relationships/builds`.
3. Ask for beta review: `POST /v1/betaAppReviewSubmissions`. The Family Testers are an outside group, so each new version needs it. It usually takes a few hours.

Builds expire after 90 days. Crash reports come through the API too (`betaFeedbackCrashSubmissions`).

## 5. App Privacy

It has no API. In App Store Connect: App Privacy, Data Types, Edit. Each type then asks what it is used for, whether it is linked to the person and whether it is used for tracking. "Publish" on the last question puts it on the product page at once. The answers have to match `PrivacyInfo.xcprivacy`.

## 6. When something goes wrong

- **`403 FORBIDDEN.REQUIRED_AGREEMENTS_MISSING_OR_EXPIRED`:** Apple changed its license agreement. Nikhil accepts it at developer.apple.com/account. The API works again about 15 minutes later.
- **`409 STATE_ERROR.ENTITY_STATE_INVALID` when submitting:** the reason is in `meta.associatedErrors`. In November 2026 it was a new age rating question (`socialMedia`). Answer it on the app info that is in `PREPARE_FOR_SUBMISSION`: `GET /v1/apps/6759177704/appInfos`, then `PATCH /v1/ageRatingDeclarations/{appInfoId}`. Some fields are `true` or `false`, others are words such as `"NONE"`.
- **"Failed to Use Accounts" or "Copy failed" on upload:** use the script. It logs in with the key and puts Apple's own `rsync` first.
- **No emails from App Store Connect:** they are set per person, under Users and Access, your user, Notifications.
- **Export compliance:** the project already says the app uses only standard encryption, so no build asks.
- **The EU** needs a trader status under Business before an update can ship there. ClearNews is set to "not a trader".
