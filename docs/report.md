# RepTrack Final Report

CS 501 Mobile Application Development, Fall 2026, Boston University

Team: Aayush Kumar, Patrick Kola

Repository: https://github.com/pitbull51067/RepTrack

## 1. The problem and our solution

Most people who work out use more than one app. One app logs sets in the gym, another tracks walks and runs, and a spreadsheet or a notes app holds the plan and the body weight. Logging a set in the middle of a workout is also slow in a lot of apps, so people stop doing it.

RepTrack puts all of this in one Android app. The user sets a goal (lose weight, build muscle or stay fit) and where they train (gym or home), and the app suggests a weekly plan. During a workout they log weight and reps with as few taps as possible, see what they lifted last time, and get told when they set a new best. They can track a walk or run with GPS, log their weight and see the trend toward their goal weight, and follow their workout or run on a Wear OS watch. The app works offline once the exercise catalog is downloaded. Signing in is optional and adds a cloud backup.

The README has the full feature list, the setup steps and the known issues. This report explains how the app is built, how we tested it, and the decisions we made along the way.

## 2. Architecture and technical implementation

### 2.1 Overview

RepTrack is written in Kotlin (2.2.0) and has two Gradle modules:

- `app`: the phone app (min SDK 26, target SDK 36)
- `wear`: the Wear OS watch app (min SDK 30)

The phone app has one activity and no XML layouts or Fragments. Every screen is Jetpack Compose. We split the code into three layers, and each layer only talks to the one below it:

```
 Compose screens (ui/)          draw the UI state, send user events up
        |
 ViewModels (ui/)               hold one StateFlow of UI state each
        |
 Repositories (data/)           interfaces that hide where data comes from
        |
 Room | DataStore | Ktor (wger, Free Exercise DB) | Firebase Auth | Firestore
 fused location provider | Wearable Data Layer
```

Business rules that do not need Android (plan rules, GPS filtering, run maths, weekly rings, unit conversion, form checks) live in `domain/` as plain Kotlin, so we can test them on the JVM without an emulator.

### 2.2 MVVM

We follow MVVM with one direction of data flow: state goes down to the screen and events go up to the ViewModel.

Each feature has a Route composable and a Screen composable. The Route gets the ViewModel, collects its state with `collectAsStateWithLifecycle()` and passes it down. The Screen is stateless: it takes a UI state object and lambdas for events, and only draws. Because Screens are stateless, our UI tests and accessibility tests can show any state (loading, empty, error, full) without a real ViewModel.

The app has 18 ViewModels. Each one exposes a single `StateFlow<UiState>`, where the UI state is an immutable data class. A ViewModel builds it by combining the repository flows it needs with `combine`, then turns it into a StateFlow with `stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)`. `WhileSubscribed(5_000)` stops the work when the screen is gone, but keeps it alive for five seconds so a rotation does not restart everything.

Here is how setting a weekly goal at setup goes through the layers:

1. The user types "200" into the minutes field. `GoalSetupScreen` calls `onWeeklyMinutesChange("200")`.
2. `GoalSetupViewModel` keeps only digits and writes the text into `SavedStateHandle`, so it survives rotation and the app being killed in the background.
3. The ViewModel's `uiState` flow combines the saved text with the user's units, checks it against the allowed range, and emits a new state with the value and any error.
4. When the user taps Start my plan (or Save on Edit stats), the ViewModel builds a `UserProfile` and calls `ProfileRepository.saveProfile()`. The DataStore version writes it to disk.
5. `WorkoutsViewModel` is already observing the profile flow, so the weekly rings on the Workouts tab update by themselves.

The user's input lives in `SavedStateHandle` in every form (sign in, goal setup, workout session, story options). One thing we did on purpose: the sign-in password is never written to `SavedStateHandle`, because saved state is written to disk when the app goes to the background. It stays in memory only.

**Dependency injection.** We used manual dependency injection instead of Hilt. `AppContainer` is created once in `RepTrackApplication` and builds every repository once. ViewModels get their dependencies through a `viewModelFactory { initializer { ... } }` that reads the container from the application. Every ViewModel takes interfaces in its constructor, so tests pass fakes instead.

### 2.3 Kotlin and Jetpack Compose

- **Navigation.** We use Navigation Compose. Each bottom tab (Workouts, Progress, Exercises, Profile) is its own nested graph, so it keeps its own back stack: opening a workout from the Workouts tab and switching tabs does not lose the workout screen. We follow Android's back rule: Back from any tab goes to the Workouts tab first, and Back from there leaves the app. Full-screen routes (sign in, goal setup, a workout, a run) hide the tabs.
- **Adaptive layout.** From 600 dp wide (tablets, foldables, landscape phones) the bottom bar becomes a navigation rail on the left, and text keeps a readable width instead of stretching.
- **Theme.** Material 3 with our own dark and light color schemes, our own components (the "Volt" cards and buttons), and two bundled fonts (Archivo and Barlow Condensed). The user picks dark, light or follow the phone.
- **Units.** The user's units (kg or lb, cm or feet and inches, km or miles) are provided to the whole UI through a `CompositionLocal` (`LocalUnits`), so any screen can format a number without passing the units through every function.
- **Interop.** The run map is the only Android View in the app: MapLibre's `MapView` inside `AndroidView`, with the screen's lifecycle passed to it.
- **Canvas.** The weekly rings on the Workouts tab and the rest timer ring on the watch are drawn with Compose `Canvas`.

### 2.4 Coroutines and Flow

- **Repositories** expose `Flow` for anything that changes (Room queries, DataStore, the signed-in user) and `suspend` functions for one-off actions (save, delete, sign in).
- **ViewModels** launch work in `viewModelScope`, so it is cancelled when the screen goes away for good.
- **`callbackFlow`** wraps the callback APIs: location updates from the fused location provider, and messages from the watch. `awaitClose` removes the listener, so GPS stops as soon as nobody is collecting.
- **`flatMapLatest`** drives the run screen clock: while a run is active it switches to a flow that ticks once a second, and when the run ends it switches back to a flow that emits once. Nothing ticks when no run is going.
- **Timeouts.** Signing in waits up to 15 seconds for the backup to come back, and signing out waits up to 20 seconds for a last backup, both with `withTimeoutOrNull`. If the network is slow, the app does not hang forever.
- **Mutex.** In the backup repository, a backup, a restore and clearing the phone never run at the same time. Without the lock, signing in (which restores) and the background backup job could both add the same workout twice.
- **Background work.** The automatic backup is a WorkManager `CoroutineWorker`. Every change asks for a unique job (`ExistingWorkPolicy.REPLACE`) with a 20 second delay and a "network connected" constraint. Many quick changes turn into one backup after the user stops, and it waits for a network by itself.
- **Firebase.** Firebase returns Play Services `Task`s. We turn them into suspend calls with `await()` from `kotlinx-coroutines-play-services`.

### 2.5 Data layer

| Source | What it holds | Why we chose it |
|---|---|---|
| Room (database version 8, 11 tables) | workouts and sets, runs and their routes, weigh-ins, the exercise catalog, the user's own plan, planned weights | Structured data with relations and queries, and Flow support so screens update by themselves |
| DataStore (Preferences) | profile (stats, goal, weekly goals), units, theme, setup and sign-in choices, when the catalog was last downloaded | Small key and value settings that do not need tables |
| Ktor client with kotlinx.serialization | the wger exercise catalog (REST API) and Free Exercise DB (how-to photos and steps) | Kotlin-first, built on coroutines, and has a mock engine for tests |
| Firebase Authentication | email and password accounts | Accounts without running our own server |
| Cloud Firestore | the backup, under `users/{uid}` | Per-user documents that security rules can lock to their owner |
| Fused location provider | GPS fixes during a walk or run | Better accuracy and battery use than raw GPS |
| Wearable Data Layer | the workout and the run sent to the watch, and Skip rest and Finish sent back | The standard way for a phone and a watch to talk |
| Health Services (watch) | live heart rate | The supported API for watch sensors |

A few details:

- **Migrations.** Room exports its schema to `app/schemas`, and each version change from 1 to 8 is an `AutoMigration`. Nobody loses data when they update.
- **Offline catalog.** The wger catalog is downloaded in pages (4 pages of 50), saved in Room and refreshed at most once a day. The Exercises tab always reads from Room, so it works offline and only shows an error with Try again when there is nothing saved yet.
- **Backup.** Backup only adds: it never deletes from the cloud, and a restore only adds what the phone is missing. A workout, run or weigh-in counts as already there when one with the same start or log time exists, so restoring twice makes no copies. Run routes are saved as encoded polylines to keep the documents small.
- **Accounts on one phone.** Signing out backs up first, then removes that account's workouts, runs, weigh-ins, plan and profile from the phone. The exercise catalog, theme and units stay. Signing in restores the account's backup before the app opens, so a returning user goes straight to the tabs and two people sharing a phone never see each other's data.

### 2.6 Sensors and hardware

**GPS.** A run is recorded in a foreground service (type `location`) with a notification, so tracking keeps going with the screen off or the app in the background. We ask the fused location provider for high accuracy fixes every 2 seconds. Raw GPS is noisy, so `RunProgress` (plain Kotlin) decides which fixes count:

- a fix with accuracy worse than 25 m is dropped
- a fix that would mean moving faster than 12.5 m/s (45 km/h) is dropped as a jump
- a move shorter than 3 m is ignored, so standing still does not add distance from drift

Distance uses the haversine formula. Pace is only shown after the first 50 m, because before that it jumps around. Calories use MET values for walking and running speeds from the 2024 Adult Compendium of Physical Activities: kcal = MET × body weight in kg × hours.

**Heart rate.** The watch app reads live heart rate through Health Services. The sensor is only on while the watch screen is shown, and the readings are not stored.

**Location permission.** The app asks for location (and notifications on Android 13 and newer) only when the user starts a run, not at launch. If the user only allows approximate location, the run still starts, and the screen explains that fixes may be too fuzzy to count.

### 2.7 The Wear OS app

The `wear` module is a small Compose for Wear OS app. It keeps no data of its own: the phone is the source of truth.

- The phone puts the current workout and the current run in two Data Layer data items. The watch reads them whenever they change, even if the watch app was closed when they were sent.
- To save battery and Data Layer traffic, the phone does not send the time every second. It sends the start time once, and the watch counts the time and pace itself. The run is only sent again when the distance (rounded to 10 m) or the calories change.
- Skip rest and Finish are sent from the watch to the phone as messages. Finish needs two taps, so a stray tap cannot end a run by accident.

At first, sending the run to the watch and saving it lived in the run screen's ViewModel. When we let users leave the run screen during a run, that would have broken the watch: leaving the screen cleared the ViewModel, so the watch lost the run and Finish did nothing. We moved both into `RunSession`, which is created once in `AppContainer` next to `RunRecorder`. Now a run, the watch and Finish all work from any screen.

### 2.8 Key decisions and trade-offs

1. **Manual DI instead of Hilt.** The app is small enough that one `AppContainer` is easy to read and debug, and it has no annotation processing. The trade-off is wiring each new class by hand.
2. **Ktor instead of Retrofit.** Ktor is Kotlin-first and built on coroutines, and its mock engine let us test the wger download without a network.
3. **Store metric, convert at the edges.** Everything is saved in kg, cm and meters. Units only change what is shown and typed. Switching units never changes saved data, and we never pile up rounding errors. The trade-off is converting in every form and label, which we kept in one place (`Units` and `LocalUnits`).
4. **Offline first.** Screens always read from Room or DataStore, never straight from the network. The app works with no signal, which matters in a basement gym. The cloud is only a backup.
5. **Backup that only adds, plus clearing the phone at sign-out.** We compared what other apps do when two accounts share a phone and went with the cloud as the source of truth. The trade-off: deleting something on the phone does not delete it from the backup, and signing out needs a network (or the user picks "Sign out anyway").
6. **Recording a run outside the UI.** `RunRecorder`, `RunSession` and the foreground service outlive every screen. The user can leave the run screen and use the rest of the app while a run records, and a bar above the tabs takes them back.
7. **Rest timer started by the user.** Logging a set does not start the rest timer by itself. People rest different amounts between exercises, so the user starts it when they want it.
8. **Weekly goal defaults from health guidance.** If the user leaves the weekly goals empty, we use 150 minutes, the WHO's weekly minimum of moderate activity for adults. The WHO and the CDC do not give a distance, so for distance we used 150 minutes of brisk walking at 2.5 mph, the speed the CDC counts as moderate. That is about 6.2 miles, which we rounded to 10 km.

## 3. Testing, quality, security and accessibility

### 3.1 Automated tests

| Kind | Count | Tools | Where it runs |
|---|---|---|---|
| Unit tests (phone app) | 572 | JUnit 4, kotlinx-coroutines-test, Ktor MockEngine, fake repositories | JVM, and in CI |
| Unit tests (watch app) | 12 | JUnit 4 | JVM, and in CI |
| Compose UI and Room tests | 280 | Compose UI Test, Espresso, in-memory Room | emulator or phone |
| Accessibility checks (part of the 280) | 55 | Google's Accessibility Test Framework through Compose UI Test | emulator or phone |

What the unit tests cover:

- every ViewModel, with fake repositories: normal use, empty states, errors, and coming back after the app is killed (`SavedStateHandle`)
- the domain rules: form checks, starter plans, GPS filtering (`RunProgressTest`), run maths, polyline encoding, the weekly rings, last time and new bests, unit conversion
- the backup: what is uploaded, what a restore adds, failures, and the Firestore document mapping, including older backups without the newest fields
- the data layer pieces that can run on the JVM: the wger download and once-a-day refresh with Ktor's mock engine, and DataStore with a temp file
- `RunSession`: saving a run and Finish on the watch while the run screen is closed

The device tests cover every screen, Room against an in-memory database, tab navigation and back behavior, and the story picture renderer. Fakes for every repository live in `testing/` and `fakes/`, so no test talks to real Firebase, wger or GPS. That also keeps the tests fast and the same every run.

GitHub Actions builds the app and runs the unit tests on every push to `main` and on every pull request. It writes `google-services.json` from a repository secret first. The device tests need an emulator, so we ran them locally before merging. In the last week we chained the build, the unit tests and the device tests in front of every commit, so a commit only happened when everything passed.

### 3.2 Manual testing

Some things cannot be tested well with automated tests, so we tested them by hand on the emulators:

- **Runs.** We played routes from the emulator's Extended controls (Location, Routes) to check distance, pace, the map and the story picture.
- **The watch.** We paired a Wear OS emulator with the phone emulator in Device Manager and tested a workout (sets, rest ring, Skip rest) and a walk or run (Finish). Heart rate came from the watch emulator's Health Services panel.
- **Leaving and coming back.** We closed the app from recents in the middle of a workout and in the middle of a run, then opened it again.
- **Accounts.** We signed in and out with two different accounts on one emulator.

### 3.3 Debugging

Some of the bugs we found and how we fixed them:

- **Account B saw account A's workouts.** We found this by signing in with two accounts on one emulator. The data stayed on the phone after sign-out, and the next account's restore only added to it. We changed sign-out to back up and then clear the phone, and sign-in to restore before the app opens. We also started backing up run routes, because clearing the phone would otherwise have deleted the maps.
- **An unfinished workout disappeared.** When the app was closed from recents during a workout, the sets were saved but nothing showed them again. We added a query for sessions with no finish time, and a card on the Workouts tab to resume the workout (the timer carries on) or save it to history as it was.
- **The run screen trapped the user.** Back during a run asked "Stop this run?", so nothing else in the app could be used. We changed Back to just leave the screen, added the bar above the tabs, and moved the watch logic into `RunSession` (see 2.7).
- **A unit test hung forever.** A collector started in a ViewModel's `init` had a clock that ticked every second. `runTest` waits for all pending work to finish, so it never ended. We rebuilt that state from flows with no ticker.
- **49 device tests failed at once.** Gradle ran the phone's device tests on the watch emulator too, because both emulators were open. We now run them with `ANDROID_SERIAL=emulator-5554` so only the phone emulator is used.
- **Merging our two branches.** We built some of the same features in parallel, and merging them gave 17 conflicts. We kept one version of each feature, and the existing tests caught a bug in the merged code: after deleting a workout, the screen showed "not found" instead of going back, because the deleted flag was lost when the workout disappeared from the list.
- **A test that depended on the emulator's data.** One navigation test tapped the first Start button on the Workouts tab. When the empty workout button was removed, the first Start on our emulator became the walk or run button. The test now opens the workout screen directly through the nav controller, so it does not depend on what is saved on the test phone.

### 3.4 Security and privacy

- **No secrets in Git.** `google-services.json` is in `.gitignore` and was never committed. CI gets it from a GitHub secret. The wger API, Free Exercise DB and OpenFreeMap need no API key.
- **Passwords.** Firebase Authentication handles passwords. The app never saves the password, not even in saved state.
- **Cloud data.** Firestore rules allow each user to read and write only `users/{their own uid}`. The phone also remembers which account its data belongs to, so a backup never goes to the wrong account.
- **Shared phones.** Signing out removes the account's personal data from the phone after backing it up.
- **Location.** It is only asked for when a run starts. While tracking, the foreground service shows a notification, so the user always knows location is in use.
- **Routes.** A route is only backed up to the user's own account. A story picture leaves the phone only when the user taps Share, and "Hide start and end" (on by default) cuts the first and last 200 m off the drawn route, so a picture does not show where the user lives.
- **Errors.** Firebase errors are mapped to our own short messages (wrong email or password, email already used, weak password, no network), so users never see raw exception text.

What is still missing for security: there is no way to delete an account and its backup from inside the app, and the release build is not minified yet.

### 3.5 Accessibility

- **Automated checks.** `AccessibilityChecksTest` runs Google's Accessibility Test Framework on every screen in dark theme, light theme and at the largest font (2× font scale): 55 tests that check touch targets, text contrast and labels.
- **Touch targets.** Buttons and rows are at least 48 dp tall.
- **TalkBack labels.** Icons have content descriptions that say what they do, for example the run screen's back arrow says the run keeps recording. Busy cards are read as one clear sentence with `clearAndSetSemantics`, so the weekly rings are read as "This week: 2 of 3 workouts, 95 of 150 active minutes, ..." instead of a pile of numbers.
- **Headings and live regions.** Screen titles are marked as headings, and messages that appear on their own, like errors, are live regions, so TalkBack reads them out.
- **Not color alone.** The week strip shows a check for a done day and a cross for a missed day, and its summary says how many planned days were missed.
- **Contrast in both themes.** The sky blue distance ring picks a darker blue on light backgrounds, so it keeps enough contrast.
- **Large screens.** Tablets get a navigation rail, and text keeps a readable width.

One known issue: at the largest font, the plan card header on the Home tab and the bottom bar labels wrap badly.

### 3.6 Release readiness

Ready:

- The app runs on Android 8.0 (API 26) to Android 16 (API 36), on phones and tablets, with a watch app for Wear OS 3 (API 30) and newer.
- It works offline, saves input across rotation and process death, and has loading, empty and error states with a way to retry.
- Database migrations from every earlier version are in place.
- Automated tests run in CI on every push to `main`.
- A debug APK can be built with `./gradlew :app:assembleDebug` and installed on any Android phone.

Still to do before a Play Store release:

- a release signing key and a minified (R8) release build, since `isMinifyEnabled` is still false and `versionName` is 0.1.0
- deleting an account and its backup from inside the app, which Google Play requires for apps that let users make an account
- a privacy policy page
- Sign in with Google
- fixing the known issues listed in the README

## 4. Repository and documentation

- **README.md:** what the app does, feature status, known issues, requirements, setup and run steps (including the watch app and installing the APK), tests, project structure, how we worked, configuration and secrets, and licenses for every outside resource.
- **docs/report.md:** this report.
- **docs/presentations:** the slides from Project Update 1 and 2.
- **Commits and branches:** until December 6 we made one branch per feature and merged it into `main` through a pull request. In the last days before the final we worked on one `dev` branch and merged it into `main`. Commit messages are short and say what changed.
- **Issues:** each user story is a GitHub issue on our project board.
- **CI:** `.github/workflows/android.yml` builds the app and runs the unit tests.
- **Database schemas:** `app/schemas` keeps every Room schema version, which the migrations need.

## 5. Limitations and future work

- Sign in with Google is not done. Accounts are email and password only.
- An account and its backup cannot be deleted from inside the app.
- Backup only adds, so deleting a workout on the phone does not delete it from the backup, and a restore brings it back.
- Map tiles need an internet connection. A run still records offline, but its map only draws online.
- We keep about 200 exercises from wger, not the whole catalog, to keep the download small.
- At the largest font, two places wrap badly (see 3.5).
- The app is Android only.

## 6. Responsible AI usage

