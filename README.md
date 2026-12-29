# Android starter: the boilerplate for a new app

**[See the features with screenshots →](https://fighttechvn.github.io/boilerplate-android-starter/)**

A small working Android app with the parts every app needs (onboarding, a first-run tour, a home, a dashboard,
settings, a paywall with Play Billing, ads with consent, analytics), a landing site to go with it, and the
checklist that takes it from this folder to Google Play.

```
starter/          the app module: copy it with tools/new_app.py, or edit it in place
starter/landing/  the website: home, privacy, terms, delete-data, app-ads.txt
kit/ads/          AdMob + Unity Ads + consent, behind one controller
kit/analytics/    Firebase Analytics + Crashlytics + Play in-app review
tools/new_app.py  makes a new app module from starter/
```

```
python3 tools/new_app.py --brand glowtimer --package glow.timer.app --name "Glow Timer"
./gradlew :glowtimer:testDebugUnitTest :glowtimer:installDebug
```

The script copies `starter/` to `<brand>/`, moves the sources to the new package, renames the app and its
landing site, and registers the module in `settings.gradle.kts` and in the ad-id list of `build.gradle.kts`.
In the checklists below, read `starter` as your own brand.

Kotlin and Views built in code: no Compose, no XML layouts, no fragments. The only libraries are the repo's own
kits (`:kit-ads`, `:kit-analytics`), Play Billing and AndroidX core. Gradle needs JDK 17.

**Never commit:** keystores and their passwords, `google-services.json`, `ads-ids.properties`, the Play
license key, service-account files. `.gitignore` already leaves them out; keep them in `.app_dist/` or your
CI secrets.

Contents: [What is where](#what-is-where) · [Patterns to keep](#the-patterns-to-keep) ·
[Features an app needs](#1-features-an-app-needs-before-it-is-submitted) · [Tasks, in order](#2-tasks-in-order) ·
[Phone test](#3-phone-test-before-every-release) · [After release](#4-after-each-release)

## What is where

Paths are inside `starter/` (sources under `src/main/java/<package>/`).

| File | What it holds | Change it when |
|---|---|---|
| `build.gradle.kts` | `appId`, `brand`, version, signing, build types (`debug`, `qa`, `release`) | once, by `new_app.py` |
| `core/AppConfig.kt` | site and support links, paywall after onboarding, rewarded unlock, history length | setting the app's rules |
| `core/Prefs.kt` | every stored setting | adding a setting |
| `core/Demo.kt` | the demo items, and `ProGate`: what a free user may use | replacing the content |
| `core/UsageLog.kt` | uses per day, the data behind the dashboard | rarely |
| `ui/Skin.kt` | the whole look: colours, radius, type weight, light or dark | giving the app its style |
| `ui/Ui.kt` | view builders that draw in the current skin; `Ui.onBack` | adding a kind of control |
| `ui/OnboardingActivity.kt` | first-run pages, as a list | changing the pages |
| `ui/MainActivity.kt` | the window with the tabs, the banner slot and the tour's steps | adding a tab or a tour step |
| `ui/Coach.kt` | the first-run tour: dimmed screen, one lit control, a bubble | rarely |
| `ui/HomeScreen.kt` | the demo home: main action, item grid, the Pro gate | building the real home |
| `ui/DashboardScreen.kt` | numbers and the bar chart | changing what is counted |
| `ui/SettingsScreen.kt` | Pro, theme, switches, tour, rate, share, feedback, privacy, terms | adding a setting |
| `ui/PaywallActivity.kt` | benefits, three plans, restore, legal links | changing the offer |
| `billing/Billing.kt` | Play Billing: products, purchase, restore, signature check | rarely |
| `ads/Ads.kt` | when ads may show: banner, interstitial at a break, rewarded unlock | changing ad rules |
| `landing/` | the website: home, privacy, terms, delete-data, `app-ads.txt`, Firebase Hosting config | before the store listing |

**A different style.** Screens hold no colours. They call `Ui`, and `Ui` reads `Skin.current`. The default is
Simple: flat, black on white, no rims, and dark when the phone is in dark mode (`simple` and `simple_dark`). To
restyle the app, edit those two and remove or add the others; the theme picker in Settings lists whatever is in
`Skin.all`. The landing site has the same eight colours as variables at the top of `landing/public/style.css`.

## The patterns to keep

1. **Main action** (`HomeScreen.runAction`): do the work, then `Prefs.coreUses += 1`, `Feature.success(…, core = true)`
   and `Ads.breakpoint(…)`, in that order. That one place feeds the dashboard, the Play review prompt and the
   interstitial, and opens the ad gate after the first use.
2. **Pro gate** (`HomeScreen.tap` with `ProGate.access`): open items are used at once; locked ones offer Pro or,
   when `AppConfig.REWARDED_UNLOCK` is on, one rewarded ad. Ask `ProGate`, never `Billing.isPro` directly in a
   screen, so the rule stays in one tested place.
3. **Paywall entry** (`PaywallActivity.open(context, source)`): always with a `source`, so conversion can be read
   per entry point.
4. **Tour step** (`Coach.Step(tag, title, body)`): give the view a tag and add a step in `MainActivity.startTour`.
   Steps find their view by tag on every frame, so they survive a rebuild of the screen.
5. **Back** (`Ui.onBack(activity, ::handleBack)`): an activity that does something of its own on Back registers
   it this way; `onBackPressed` alone is not called on Android 13+ with predictive back.
6. **Rules in plain Kotlin, with a test**: anything that decides what a user gets (`ProGate`, `UsageLog`) lives
   outside the screens and has a unit test.

---

# Checklists

`[x]` is already done in the starter. `[ ]` is yours to do for each new app.

## 1. Features an app needs before it is submitted

### Always

- [x] **Onboarding**: says what the app does in three pages or fewer, can be skipped, asks for nothing.
- [x] **First-run tour**: points at the main action and the paid items once; can be replayed from Settings.
- [x] **A main action that works in the first minute**, without an account and without a purchase.
- [x] **Settings**: restore purchases, privacy policy, terms, feedback email, rate, share, version number.
- [x] **Paywall**: benefits, prices from Play (never typed into the app), the trial length when there is one,
      renewal and cancellation text, restore, terms and privacy links, a close button that is easy to hit.
- [x] **Pro survives**: restore on a new phone, Pro cached for offline use, checked again on every resume, and
      the user's selection falls back to a free item when a subscription ends (`ProGate.usable`).
- [x] **Purchases are verified** against the Play license key before Pro unlocks.
- [x] **Ads behave**: none before the first use, none on onboarding or the paywall, an interstitial only at a
      finished action and at most one every 2 minutes, nothing ad-related for Pro.
- [x] **Consent**: Google's UMP form where the law requires it, and "Ad privacy choices" in Settings where the
      user has that right.
- [x] **Analytics and crash reports**: screens, the main action, paywall views and purchases are events
      (`kit-analytics`); the app runs without `google-services.json`.
- [x] **Review prompt**: Play's in-app review after a few successes in a row, never on first launch.
- [x] **Light and dark**, edge to edge, system bar icons readable in both.
- [x] **Back** works the same on every Android version (`Ui.onBack`).
- [x] **Accessibility basics**: every icon-only control has a description, touch targets are at least 44dp, text
      uses `sp`.
- [x] **Languages**: all text in `strings.xml`, a second language in place, per-app language through Android.
- [x] **Debug helpers**: pretend-Pro switch and "show onboarding again", in debug builds only.
- [ ] **The real content**: replace `core/Demo.kt` and `ui/HomeScreen.kt`. An app that is only the demo will be
      rejected as having minimum functionality.
- [ ] **A real icon and name**, with no other company's trademark in either.
- [ ] **Empty, loading and error states** for every screen that loads something. The dashboard's empty state is
      the model.
- [ ] **Rotation, split screen and large fonts** (Android font size at its largest) on every screen you add.

### When the app needs it (not in the starter)

- [ ] **A permission**: ask at the moment the feature is used, explain first, and keep working when it is
      refused. Notifications need `POST_NOTIFICATIONS` on Android 13+.
- [ ] **A sensitive permission** (accessibility service, all files, exact alarms, background location, SMS,
      a foreground service type): an in-app disclosure the user must accept before the permission screen, a
      declaration in Play Console, and usually a short video. Plan a week for this.
- [ ] **An age question**, when the app may reach under-18s: no ads SDK, no consent form and no analytics until
      an adult age is given.
- [ ] **Backup and restore** of the user's work to a file. `android:allowBackup` is on; exclude anything that
      must not move to another phone.
- [ ] **App shortcuts** (`res/xml/shortcuts.xml`), **home-screen widgets**, **Quick Settings tiles**.
- [ ] **Deep links** from the landing site into the app.
- [ ] **In-app update prompt** (Play's `AppUpdateManager`) for releases that fix something serious.
- [ ] **"What's new"** after an update that changes how something works.
- [ ] **Cross-promotion** of your other apps.
- [ ] **App-open ads**, **more mediation networks**: each one needs its AdMob group, its lines in `app-ads.txt`,
      and new Data safety answers.
- [ ] **Tablets, foldables, Android TV**: a layout that uses the width, not a stretched phone.
- [ ] **RTL** languages: check every screen mirrored before adding Arabic or Hebrew.

## 2. Tasks, in order

### A. Identity (once)

- [ ] Final package name. It can never change after the first upload.
- [ ] App name, 30 characters or fewer, checked against Play for an app with the same name.
- [ ] Which Play developer account publishes it.
- [ ] Upload keystore created, and its file and passwords stored in `.app_dist/` (ignored by git) and in a private
      place with a backup. Losing it means asking Google to reset the key.
- [ ] `.app_dist/starter-keystore.properties` with `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.

### B. The app

- [ ] `core/AppConfig.kt`: `SITE` and `SUPPORT_EMAIL`.
- [ ] `ui/Skin.kt` and `landing/public/style.css`: the look.
- [ ] `core/Demo.kt`, `ui/HomeScreen.kt`, `ui/DashboardScreen.kt`: the real content.
- [ ] `res/values*/strings.xml`: every text, in each language; the locale added to `res/xml/locales_config.xml`.
- [ ] `ui/OnboardingActivity.kt` and the tour steps in `MainActivity.startTour`: say what this app does.
- [ ] `ui/PaywallActivity.kt` and `pw_b1…` strings: the benefits Pro really gives.
- [ ] Icon: `res/drawable/ic_launcher_foreground.xml` and `@color/icon_bg`.
- [ ] Unit tests for every rule you added; `./gradlew :starter:testDebugUnitTest` passes.

### C. Firebase

- [ ] Android app added to the Firebase project with this package name.
- [ ] `google-services.json` in `starter/` (ignored by git; CI restores it from a secret).
- [ ] SHA-1 and SHA-256 of the upload key, and later of Play's app signing key, added in Firebase.
- [ ] A test crash appears in Crashlytics; events appear in Analytics DebugView.

### D. Ads

- [ ] AdMob app created; banner, interstitial and rewarded units created.
- [ ] `starter.appId`, `.banner`, `.interstitial`, `.rewarded`, `.unityGameId` in `ads-ids.properties` (copy `ads-ids.properties.example`).
- [ ] Unity project and its bidding group in AdMob mediation.
- [ ] AdMob › Privacy & messaging: the European consent message published for this app.
- [ ] Optional: `AppConfig.AD_FLAGS_URL` set to your own flags server and the package added there, so ad
      networks and formats can be switched without an update. Empty means the built-in defaults.
- [ ] Test devices registered in AdMob and Unity, and in `kit/ads/…/QaDevices.kt` if the repository is
      private (an advertising ID identifies a real phone), so nobody on the team taps a real ad.
- [ ] After the app is live: link it to its store listing in AdMob, and check `app-ads.txt` shows "Authorized".

### E. Pro

- [ ] Play Console › Monetize › Subscriptions: `premium` with base plans `monthly` and `yearly`; a free-trial
      offer on `yearly` if wanted (the app shows it by itself).
- [ ] Play Console › Monetize › In-app products: `premium_lifetime`.
- [ ] Prices set, and checked in two or three other currencies.
- [ ] License key (Monetize › Monetization setup › Licensing) passed to the build:
      `-PlicenseKey_starter=<key>`. Without it a purchase is never accepted.
- [ ] License testers added (Settings › License testing), then on a phone: buy each plan with the test card,
      restore after reinstall, cancel, and see Pro end.

### F. Landing site (`landing/`)

- [ ] `public/index.html`: every "Dummy" line replaced; a real screenshot instead of the drawn phone if you
      have one.
- [ ] `public/privacy.html`, `terms.html`, `delete-data.html`: date, company name, contact address, country;
      every line checked against what the app really does; the template boxes removed.
- [ ] `public/app-ads.txt`: the sellers of every ad network the app uses (the file here is an example line).
- [ ] `.firebaserc`: the Firebase project id. Create the Hosting site (`firebase hosting:sites:create starter`),
      then `firebase deploy --only hosting:starter` from `landing/`.
- [ ] These return 200: `/`, `/privacy`, `/terms`, `/delete-data`, `/app-ads.txt`. `AppConfig.SITE` points at
      the site.

### G. Store listing

- [ ] Title (30), short description (80), full description (4000), with the words people search for and no
      other brand's name.
- [ ] Icon 512×512, feature graphic 1024×500.
- [ ] Phone screenshots: at least 2, better 6 to 8, 1080 px wide or more, showing the real app. 7-inch and
      10-inch sets if the app supports tablets.
- [ ] Category, tags, contact email, website, privacy policy URL.
- [ ] Translated listings for the languages the app ships in.
- [ ] Release notes, 500 characters or fewer per language.

### H. App content (Play Console › Policy › App content)

- [ ] Privacy policy URL.
- [ ] Ads: yes, when the free version shows them.
- [ ] App access: all features available without special access, or test credentials given.
- [ ] Content rating questionnaire.
- [ ] Target audience and content: age groups (13+ unless the app is built for children).
- [ ] Data safety, matching the privacy page: advertising ID and approximate location (ads), app interactions
      and diagnostics (analytics, crash reports), purchase history (Play Billing); data is encrypted in transit;
      the deletion URL is `/delete-data`.
- [ ] Advertising ID declaration: yes, for advertising and analytics.
- [ ] Government, financial and health declarations: answered, usually "no".
- [ ] Declarations for any sensitive permission or foreground service type the merged manifest contains. Check
      it with `aapt2 dump permissions <apk>`: the ad SDKs add permissions you did not write.

### I. Build

- [ ] Version name and code set (`-PversionName=… -PversionCode=…`); the code is higher than every earlier upload.
- [ ] `./gradlew :starter:testDebugUnitTest` and `:starter:lintRelease` pass.
- [ ] `./gradlew :starter:assembleQa` installed on a phone and taken through [the phone test](#3-phone-test-before-every-release).
      The `qa` build is the release code with test ads.
- [ ] `./gradlew :starter:bundleRelease -PlicenseKey_starter=<key>` builds. It refuses to build with Google's
      sample ad ids.
- [ ] The bundle is signed with the upload key, and has the right package, version and no debuggable flag.
- [ ] The bundle, its `mapping.txt` and its SHA-256 saved outside the build folder; a git tag on the commit.

### J. Release

- [ ] App created in Play Console (name, default language, app or game, free or paid) and the declarations
      accepted.
- [ ] Play App Signing accepted on the first upload.
- [ ] Internal testing first: upload, install from Play on a phone, buy with a license tester.
- [ ] A personal developer account created after November 2023 must run a closed test with 12 testers for
      14 days before production; organisation accounts do not.
- [ ] Countries chosen, release notes added, rollout started on the chosen track (closed, open or production).
- [ ] Sent for review. Play first runs quick checks for some minutes, then the review, usually a few days and
      up to seven or more for a new app.
- [ ] While a review is running, change nothing in the listing, the declarations or the release: a new
      submission starts the review again.

## 3. Phone test before every release

On the `qa` build, on a real phone, from a fresh install:

- [ ] First launch: onboarding, skip and Back on each page, then Home; the paywall after onboarding can be closed.
- [ ] The tour: every step points at its control, Skip and Back end it, it does not come back on the next
      launch, and Settings can replay it.
- [ ] The main action works, and the dashboard counts it.
- [ ] A locked item: the dialog, the paywall from it, the rewarded unlock.
- [ ] Paywall: prices and trial from Play, each plan can be chosen, purchase with a license tester, restore.
- [ ] Pro: no banner, no interstitial, every item open; after the test subscription ends, the free limits return.
- [ ] Ads: no ad before the first use; the banner appears after it; an interstitial only after a finished action.
- [ ] Consent: with a European test location the form appears once, and "Ad privacy choices" is in Settings.
- [ ] Every row in Settings does something: links open, feedback opens an email, share opens the sheet.
- [ ] Each theme, the phone's dark mode, the largest font size, and rotation.
- [ ] The second language, set in Android's per-app language.
- [ ] Update from the version that is live now: settings and Pro are kept.
- [ ] Airplane mode: the app opens, Pro is still Pro, the paywall says the store is unavailable.
- [ ] No crash in `adb logcat -s AndroidRuntime:E` during all of the above.

## 4. After each release

- [ ] The version on Play is the one you sent; install it from Play and open it.
- [ ] Crashlytics and Android vitals the next day and after a week: crash-free users, ANRs.
- [ ] AdMob shows requests and fills for each format; `app-ads.txt` is "Authorized".
- [ ] A first real purchase appears in Play Console and in the `pro_purchase` event.
- [ ] Reviews answered; anything that comes up twice goes on the list for the next version.
- [ ] The landing site still matches the app: features, privacy text, screenshots.

## Debug helpers and tests

Settings shows a "Debug build" section in debug builds only: a switch that pretends Pro is owned (to see both
sides of every gate without Play) and a row that shows onboarding again. `-PdemoPro=true` builds a
store-screenshot app with Pro on.

`./gradlew :starter:testDebugUnitTest` runs `UsageLogTest` and `ProGateTest`.

## License

MIT. See [LICENSE](LICENSE). The ad, analytics and billing SDKs the app links to keep their own terms.
