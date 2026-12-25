# AdMob mediation — setup runbook

Each phase starts by **uncommenting that network's adapter line** in
`android/app/build.gradle.kts` (and, for Mintegral, its Maven repository in
`android/settings.gradle.kts`) and rebuilding once. Meta's US-state opt-out signal is already
connected to UMP's GPP data; other networks may need their own privacy-signal integration. The
remaining work is account/console setup; this file is the checklist so it stays mechanical instead
of research. Do it once per network, then never again.

Adapter lines stay commented out until the network is configured in AdMob: each adapter adds the
network's SDK to the APK (native libs, and for Meta an extra dex under `assets/`) and earns
nothing until a mediation group maps to it.

AdMob's mediation configuration is console-only (the `mediationGroups` API is limited-access and
not worth the approval effort), and every network needs its own account first. Budget roughly
**30 minutes for the first network, 20 per additional one**.

## Suggested order

| Phase | Networks | Why |
| ----- | -------- | --- |
| 1 | **Meta Audience Network** | Usually the largest bidding lift for EU/US traffic; bidding-only, so no waterfall/eCPM tuning |
| 2 | **AppLovin**, **Unity Ads** | Next largest; both bidding, both quick |
| 3 | **Mintegral** | Optional; mostly pays off if you have APAC/LatAm users |

Ship each phase and watch **AdMob → Reporting → Mediation → eCPM and impressions per ad source**
for a few days before adding the next one. That keeps `app-ads.txt`, the partner lists and the
Play Console SDK declaration in sync with what is actually serving.

---

## Per network: the shape of the work

Every network follows the same six moves; create placements only where that network requires them
for bidding:

0. Uncomment the network's adapter line in `android/app/build.gradle.kts`, rebuild.
1. Create an account and register the Android app; create **bidding** placements for the
   **banner** and **interstitial** formats where required.
2. Copy the network's placement IDs and any account or app keys required for mapping.
3. In **AdMob → Mediation**, create (or extend) a mediation group per format, add the network as
   a **Bidding** ad source, sign the bidding partnership agreement, map the IDs.
4. Add the network to the **European regulations** and **US state regulations** ad partner lists
   (AdMob → Privacy & messaging).
5. Append the network's line(s) to `app-ads.txt`, and declare its SDK in Play Console.

Meta's US-state **Limited Data Use** signal is applied from the UMP US National GPP section before
AdMob initializes. When UMP records an opt-out of sale, sharing, or targeted advertising (or GPC),
the app enables Meta LDU and lets Meta determine whether the user is in a state where LDU applies.
The **Privacy options** menu entry is shown when UMP requires it, so users can revisit their choice.
For EEA traffic, Google lists Meta's consent-forwarding version as unspecified; confirm the
Meta-specific GDPR/TCF requirements with your Meta partner manager before enabling EEA demand.

The sections below give the exact click path per network.

---

## Phase 1 — Meta Audience Network

Build first:

- [ ] Uncomment `implementation("com.google.ads.mediation:facebook:6.22.1.0")` in
      `android/app/build.gradle.kts` and rebuild.

Account and placements (business.facebook.com/pub/start):

1. [ ] Create a Business account (or use an existing one) → **Create new account**.
2. [ ] Create a **property** for the app → platform **Android** → app details → add a payment account.
3. [ ] Mediation platform: **Google AdMob** → **Create placement**. Create two:
       one with format **Banner** (anchored adaptive banners are ≤ 250dp high, so *Banner*,
       not *Medium rectangle*) and one **Interstitial**.
4. [ ] Copy both **Placement ID**s.
5. [ ] Note your **Business ID** (Business Settings) — needed for `app-ads.txt`.

AdMob:

1. [ ] **Mediation → Create mediation group** → format *Banner*, platform *Android* → enable,
       **Add ad units** (your existing banner unit) → **Ad Sources → Bidding → Add ad source**
       → *Meta Audience Network* → **Acknowledge & agree** (bidding partnership) → **Add mapping**
       → paste the banner Placement ID → Save.
2. [ ] Repeat step 1 for the *Interstitial* group and interstitial ad unit.
3. [ ] **Privacy & messaging → European regulations → Ad partners** → add **Meta**.
4. [ ] **Privacy & messaging → US state regulations → Ad partners** → add **Meta**.

`app-ads.txt` (one line per Placement ID, or one with your Business ID):

```text
facebook.com, <Business ID>, RESELLER, c3e20eee3f780d68
```

Testing: Meta serves test ads only in **test mode** (Meta docs: *Testing Audience Network
implementation*), and the test device must have the Facebook app installed and be logged in.
Verify with AdMob **ad inspector → single ad source testing → Meta Audience Network (Bidding)**.
Test both opt-out and opt-in UMP choices with a regulated-US debug geography and verify that the
LDU setting is applied before mediation initializes. Turn Meta test mode **off** before release.

## Phase 2 — AppLovin

Build first:

- [ ] Uncomment the `applovin` line in `android/app/build.gradle.kts` and rebuild.

Account (dash.applovin.com):

1. [ ] Sign up / log in → **Account → Keys** → copy the **SDK Key** (and the **Report Key**,
       only needed for waterfall — we use bidding only).
2. [ ] No placements are needed for bidding.

AdMob:

1. [ ] Mediation group *Banner* → **Bidding → Add ad source** → *AppLovin* → partnership
       agreement → **Add mapping** → paste the **SDK Key** → Save.
2. [ ] Same for the *Interstitial* group.
3. [ ] **European regulations** and **US state regulations** ad partners → add **AppLovin Corp.**

`app-ads.txt`: the seller line is in the AppLovin dashboard under
*Account → IAB supply chain validation* — copy it from there (it contains your account-specific
publisher id).

## Phase 2 — Unity Ads

Build first:

- [ ] Uncomment the `unity-ads` and `unity` lines in `android/app/build.gradle.kts` and rebuild.

Account (cloud.unity.com):

1. [ ] **Projects → New project** → **Monetization** tab → **Enable ads**.
2. [ ] "I will use **Mediation**", mediation partner **Google AdMob/Ad Manager**.
3. [ ] Copy the **Game ID**.
4. [ ] **Placements** tab: bidding placements for all formats are created automatically; if not,
       **Add ad unit** per format with setup **Bidding**. Copy the **Placement ID** for banner
       and interstitial.

AdMob:

1. [ ] Mediation group *Banner* → **Bidding → Add ad source** → *Unity Ads* → partnership
       agreement → **Add mapping** → **Game ID** + banner **Placement ID** → Save.
2. [ ] Same for *Interstitial*.
3. [ ] **European regulations** and **US state regulations** ad partners → add **Unity Ads**.

`app-ads.txt`: **Setup → Organization Settings → App-ads.txt → Show full list** in the Unity
dashboard gives the exact lines — append that list to your file. Also set the **Developer
Website** there to the same root domain as in your Play listing. Unity documents an
`ownerdomain=<yourdomain.com>` line as required; include it once at the top of the file.

Testing: Unity has **Force test mode** per app (Monetization → Testing). Use ad inspector
**Unity Ads (Bidding)** to verify, then disable test mode.

## Phase 3 — Mintegral (optional)

Build first:

- [ ] Uncomment the `mintegral` line in `android/app/build.gradle.kts` **and** its Maven
      repository in `android/settings.gradle.kts`, then rebuild.

Account (dev.mintegral.com):

1. [ ] **APP Setting** → copy the **App Key**.
2. [ ] **Add APP** (Android) → copy the **App ID**.
3. [ ] **Placements & Units → Add Placement** per format, bidding type **Header Bidding**
       → copy **Placement ID** and **Ad Unit ID**.

AdMob:

1. [ ] Mediation group → **Bidding → Add ad source** → *Mintegral* → partnership agreement →
       **Add mapping** → **App Key**, **App ID**, **Placement ID**, **Ad Unit ID** → Save.
2. [ ] Same for the other format.
3. [ ] Ad partners: add **Mobvista/Mintegral** to the European and US state lists.

`app-ads.txt`: Mintegral's seller entry is listed in their
*app-ads.txt* documentation/blog; use the line matching your account type (DIRECT if you have a
direct Mintegral account).

---

## After each phase

- [ ] **Play Console → Monetize with ads**: declare **every** ad SDK now bundled
      (Meta, AppLovin, Unity, Mintegral as applicable). Missing declarations are a policy issue.
- [ ] AdMob → app page → **app-ads.txt status**: re-check 24–48 h after changing the file.
- [ ] Test on a physical device: AdMob **ad inspector → single ad source testing** for each new
      source, with the network's test mode on; switch test modes off afterwards.
- [ ] Watch **AdMob → Reporting → Mediation** for 3–7 days: *impressions*, *match rate* and
      *eCPM per ad source*. A source with impressions but flat eCPM is not worth its APK weight.

## APK size trade-off

Measured on debug builds (uncompressed APK content):

| Configuration | APK content | dex | removed payload |
| ------------- | ----------- | --- | --------------- |
| All four adapters | 88.0 MB (1477 files) | 36.4 MB | — |
| Meta only | 71.5 MB (1131 files) | 23.7 MB | **16.5 MB uncompressed, ~7 MB compressed** |

The three unconfigured adapters were dead weight in every download: 12.7 MB dex (AppLovin, Unity,
Mintegral plus Meta's adapter code), ~3.4 MB native libs (AppLovin crash reporter, Unity
coherence) and Mintegral's full resource set. R8 shrinks the code part in release builds, but not
the native libs and not Meta's extra dex (`assets/audience_network/classes.dex`, 5.5 MB). Play
splits native libs per ABI from the AAB, so the .so part is halved per device — the dex and asset
part is not.

Enabling a network costs one uncomment plus a rebuild; remove it the same way if its eCPM does not
justify itself.

## Optional: verify revenue via the AdMob API

Console reports are enough for most decisions. If you want the numbers in a script instead, the
**AdMob API v1beta** (`admob.googleapis.com`, `mediationReport`) is read-only reporting and does
work — it needs a Google Cloud service account with the AdMob API enabled and an OAuth grant on
the publisher account. Ask if you want that script; it is ~50 lines and can be added to `scripts/`.
