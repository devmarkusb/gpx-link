# Google Play declarations

Google rejects releases whose Data safety form does not match what the app and its SDKs send.
These files keep the two in step.

| File | Role |
| ---- | ---- |
| `data_safety.csv` | The Data safety form, exported from Play Console and uploaded from here |
| `declarations.json` | Reviewed permissions and libraries, plus the answers the CSV must contain |

## First-time setup

1. Finish the form in Play Console, then use **App content → Data safety → Export to CSV**.
2. Save the file as `android/play/data_safety.csv`. Always start from an export, because Google
   changes the questions over time.
3. Run `python3 scripts/play_declarations.py check --require-csv` from the repo root.
4. Commit the file. Merging it to `main` uploads it to Google Play.

## What the app itself sends

In `declarations.json`, `data_types` covers the ad SDKs. `collected_only` covers what the app sends to
other services at the user's request, which is declared as collected but not shared.

The map's **My location** button centres the map, so the tile servers can tell the area. That is why `PSL_PRECISE_LOCATION` is declared.

## When CI reports an unreviewed permission or library

1. Look up what the SDK collects in the [Google Play SDK Index](https://play.google.com/sdks).
2. If the answers change, edit the form in Play Console, export it again, and update `data_safety`
   in `declarations.json`.
3. Check the declarations that have no API (see below) and the privacy policy.
4. Run `python3 scripts/play_declarations.py accept` and commit the result.

If CI reports **Permissions including SDKs**, build with `./gradlew assembleRelease` in `android/`
and accept from the built manifest instead:

```bash
python3 scripts/play_declarations.py accept --merged-manifest \
  android/app/build/intermediates/merged_manifest/release/processReleaseMainManifest/AndroidManifest.xml
```

Version numbers are ignored, so an SDK update that collects new data without needing a new
permission is not detected. Review the release notes of ad SDK updates yourself.

## Uploading

The **Android data safety** workflow runs when `data_safety.csv` changes on `main`, or manually. It
uses the `PLAY_SERVICE_ACCOUNT_JSON` secret. An upload overwrites the answers in Play Console.

To upload locally, run `bundle exec fastlane upload_data_safety` in `android/`. Add
`validate_only:true` to check the file without contacting Google.

## Still manual in Play Console

- Location permission and advertising ID declarations
- Checking **Publishing overview** after an upload, and sending the changes for review if they are
  waiting there
