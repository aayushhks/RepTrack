# RepTrack

RepTrack is an Android workout app for the gym and for home. You set a goal, plan your week, log your sets quickly, track walks and runs with GPS, see your progress toward your goal weight, and follow your workout or run on a Wear OS watch.

Team project for CS 501 Mobile Application Development, Fall 2026, Boston University.

## Team

- Aayush Kumar
- Patrick Kola

## Status

Final version (December 8, 2026).

- Sign in: the app opens on a sign-in screen with Firebase email and password (sign in or create an account). The user can also choose "Use without an account", and that choice is remembered. Signing in first brings back the account's backup (for up to 15 seconds), so an account that already set up its goal goes straight to the tabs, and only an account with no saved profile is asked for goal setup. When someone who used the app without an account signs in, the sign-in screen says the workouts on the phone will be added to the account.
- Goal setup: after sign in the app asks for units (pounds, feet and inches and miles to start with, or kg, cm and km), gender (female or male, required), height, weight, goal weight, goal (lose weight, build muscle or stay fit), gym or home, and two weekly goals that can be left empty: active minutes and distance walked or run. Left empty, they are 150 minutes, the WHO's weekly minimum of moderate activity for adults, and 10 km (6.2 miles), about 150 minutes of brisk walking at the 2.5 mph the CDC counts as moderate. Switching units changes the numbers already typed. Edit stats on the Profile tab opens the same form with the saved details filled in, titled "Edit your stats", with a Save button and no plan card or skip. It suggests a starter plan and saves the profile on the phone with DataStore. The user can also skip it.
- Home tab (the first tab): today's card with the goal ring, a This week card with three rings (workouts done against the plan's training days, and active minutes and distance against the weekly goals) above the week's days marked done, missed, planned or rest, the workout that is up next, the week plan, the user's workouts (the first five, with Show all when there are more), a "Make your own" section and a card to start a walk or run. A gym or home switch changes the suggested plan. A saved template is a "workout"; one that was done is a "session", listed in the Workout log on Progress. With no plan (setup skipped and no workouts of their own) nothing is suggested.
- Make your own: the big New workout button is the main way to build a plan: name it, then pick its exercises. The ⋮ menu on one of the user's own workouts deletes it. Suggested workouts are a smaller option and follow the plan: Push, Pull and Legs for the muscle-building gym plan, full body and circuits for the other gym plan, bodyweight ones for the home plans. Suggested workouts are only exercise names, matched to whatever catalog the phone has saved, so they work on any phone. Making a routine from the suggested plan keeps the plan's own routines and days.
- Week plan: each day of this week with what was done, what is today, what is coming and the rest days. On the suggested plan the user picks the training days. The user can also make their own plan: "Edit this plan" copies the suggested workouts and days so they can be changed, and "Start with a blank week" makes every day a rest day (with one empty workout to fill in). On their own plan, tapping a day offers to open its workout, switch workout (a page with all their workouts and a search box) or make it a rest day. It repeats every week.
- Workouts: open any workout to add, swap or remove exercises. Hold an exercise and slide it up or down to reorder it (it gets an outline while it moves; the ⋮ menu still has Move up and Move down). New exercises come from the wger catalog. A built-in routine can be reset. Each exercise can have a planned weight, typed when picking it or set later from its menu; the workout screen fills the weight box with it. A saved workout, or a past session with the weights that were lifted, can be shared as text from the share button next to its name.
- Workout session: log weight and reps for each exercise, edit or delete a set, add an exercise at any time, and finish the workout. Bad input shows a message and saves nothing. The rest timer is started by the user, from 30 seconds to 3 minutes, with plus or minus 15 seconds and skip; logging a set does not start it. The info button opens how to do the exercise. The screen shows how long the workout has run and what was lifted last time for each exercise, and marks a new best. If the app closes during a workout, the logged sets are kept: the Home tab offers to resume it, with the timer carrying on, or to save it to history as it was.
- How to do it: two photos of the exercise (start and end position) that fade from one to the other, plus numbered steps, from Free Exercise DB. The photo set is downloaded once and saved on the phone.
- Exercises tab: the wger exercise catalog, downloaded with Ktor, saved in Room and refreshed once a day. Search, filter by category, and open an exercise for its muscles, equipment, picture and description. It works offline from the saved copy, and shows loading, empty and error states with Try again.
- Walk or run: GPS tracking with the fused location provider in a foreground service, so the run keeps going with the screen off. It shows distance, time, pace and calories, and asks for location (and notifications on Android 13 and newer) only when a run starts. Bad GPS fixes are dropped. A finished run is saved with its route. Back or the back arrow leaves the run screen without stopping the run, so the rest of the app can be used during it: a "Walk or run in progress" bar above the tabs shows the distance so far and when it started, and tapping it goes back to the run. While one is recording, the walk or run card on the Home tab says Open instead of Start. Discard is the only way to stop a run without saving it, and it asks first.
- Run page and story: the route drawn on a map (MapLibre with OpenFreeMap tiles) with the run's stats. "Share to story" makes a 1080 × 1920 picture of the run (map, dark or lime style) and opens Instagram's story screen, or the share sheet. It can hide the first and last 200 m of the route.
- Wear OS watch app (the `wear` module): during a workout the watch shows the exercise, the last set, the rest timer as a ring with Skip rest, what is up next and the heart rate from Health Services. During a walk or run it shows the distance, time, pace and calories, and Finish (tap twice) saves the run, even when the run screen on the phone is closed. The phone sends an update over the Wearable Data Layer only when something changes; the watch counts the time itself.
- Progress tab: log weight and see the trend toward the goal weight on a chart, this week's workouts, distance and calories, the workout history and the runs. Tap a workout in the history to see every exercise and set of it, and a run to see its map.
- Profile tab: body stats, goal and gender, the weekly goals, the workouts done this week by name and date, the theme (dark, light or follow the phone), the units (kg or lb, cm or feet and inches, km or miles), and sign in or sign out. Everything is stored in kg, cm and meters; the units only change what is shown and typed.
- Accessibility and layout: every screen is checked with Google's Accessibility Test Framework in dark, light and at the largest font. Tablets get a side navigation rail, and text keeps a readable width.
- Backup: signed-in users can back up workouts, runs with their routes, weigh-ins, stats, their own workouts and the weights planned for each exercise to Cloud Firestore, and restore them on a new phone, from the Backup card on the Profile tab. A new phone gets them back by itself the first time it signs in. A backup also runs by itself, with WorkManager once the phone has a network, a little after something changes. Backup only adds: it never deletes from the cloud, and a restore only adds what the phone is missing, so restoring twice makes no copies. The weekly goals are backed up with the profile. Signing out backs up first (for up to 20 seconds). If that does not work, it asks whether to sign out anyway or stay signed in. Then the account's workouts, runs and routes, weigh-ins, plan and profile are removed from the phone, so the next account to sign in on the phone sees only its own data. The exercise catalog, theme and units stay. Signing in again brings everything back from the backup.
- Known issues: at the largest font the plan card header on the Home tab and the bottom bar labels wrap badly. Some wger matches show odd equipment or muscles. Map tiles need an internet connection.

Work is tracked as GitHub issues on our project board.

## Future work

- Sign in with Google
- Fixes for the known issues above

## Architecture

One activity with a Jetpack Compose UI and Navigation Compose. There are no XML layouts or Fragments. The layers are:

- Compose screens, one package per feature under `ui/`
- ViewModels that expose one StateFlow of UI state each, and keep input in SavedStateHandle so it survives rotation
- Repositories (interfaces) that hide where data comes from, created once in `AppContainer`
- Data sources: Room (workouts, runs and routes, weights, the exercise catalog and plans, database version 8 with eleven tables) and DataStore (profile, theme, units and when the catalog was last downloaded) on the phone, the wger REST API and Free Exercise DB through Ktor, Firebase for accounts, Cloud Firestore for backups (written by a WorkManager job), and the fused location provider for runs

The run map is the only Android View: MapLibre's `MapView` inside `AndroidView`, with the screen's lifecycle passed to it.

A walk or run is recorded and saved by objects created once in `AppContainer` (`RunRecorder` and `RunSession`), not by the run screen, so a run goes on, and the watch keeps showing it, while the user is on other screens.

A second module, `wear`, is the Wear OS app. It keeps no data of its own: it shows what the phone sends over the Wearable Data Layer (`data/watch/` on the phone) and sends back Skip rest and Finish.

## Requirements

- Android Studio, a recent version that supports Android Gradle Plugin 8.13
- JDK 17 or newer (the JDK bundled with Android Studio works)
- Android SDK 36
- An emulator or phone running Android 8.0 (API 26) or newer
- For the watch app: a Wear OS emulator or watch running API 30 or newer, paired with the phone (Device Manager, Pair Wearable on the emulator)

## Setup and run

1. Clone the repo: `git clone https://github.com/pitbull51067/RepTrack.git`
2. Add `app/google-services.json` (see Configuration and secrets below).
3. Open the folder in Android Studio and wait for Gradle sync to finish.
4. Pick an emulator or a phone and press Run.

To build from the command line: `./gradlew assembleDebug`

To try a run on the emulator, start a run, then open Extended controls → Location → Routes and play a route.

To run the watch app, add an Android App run configuration for the `wear` module (Run, Edit Configurations), pick the watch emulator and press Run.

To install on a phone without Android Studio, build with `./gradlew :app:assembleDebug` and open `app/build/outputs/apk/debug/app-debug.apk` on the phone.

## Tests

- Unit tests (572 in the app, 12 in the watch app): `./gradlew testDebugUnitTest`
  - form checks, sign-in checks, starter plan rules, starter routines and weight helpers
  - backup: the repository (back up, restore, failures, per account), the Firestore document mapping, and when a backup is requested (`BackupTriggerTest`)
  - GPS rules (`RunProgressTest`: fuzzy fixes, jumps and standing-still drift add no distance), run maths, polyline encoding and route shapes
  - week plan, own plans and routine edits, weight trend, rest timer and set input checks
  - the weekly rings and the week's done or missed days (`WeekRingsTest`, `WeekActivityTest`), and the weekly goals at setup
  - the run session (`RunSessionTest`): saving a run and Finish on the watch with the run screen closed
  - the watch app's workout and run state and its time, pace and weight text (`wear` module)
  - matching exercises to the wger catalog and to Free Exercise DB
  - every ViewModel, with fake repositories, including errors, empty states and coming back after the app is killed (SavedStateHandle)
  - wger download and the once-a-day refresh (`RoomExerciseRepositoryTest`, with Ktor's mock engine), the DataStore profile repository (temp file) and the saved Free Exercise DB copy (temp folder)
  - fakes for every repository are in `testing/`, so no test talks to real Firebase, wger or GPS
- Compose UI tests and Room tests (280, need a running emulator or a connected phone): `./gradlew connectedDebugAndroidTest`
  - Room repositories for workouts, runs, weights and plans, against an in-memory database
  - the Room side of backup (`RoomLocalBackupStoreTest`): what is read for a backup, and that a restore adds only what is missing
  - every screen: sign in, goal setup and edit stats, Workouts, the workout session (`WorkoutSessionTest` logs a set), week plan, routine, exercise picker, Exercises, exercise detail, how-to, run, run page, story, Progress and Profile
  - tab navigation and back behavior, and the walk or run bar above the tabs
  - the story picture renderer
  - accessibility checks (`AccessibilityChecksTest`, 55 tests): touch targets, text contrast and labels on every screen, in dark, light and at the largest font

GitHub Actions builds the app and runs the unit tests on every push to `main` and on every pull request. The device tests need an emulator, so we run them locally before merging.

## Project structure

```
app/src/main/java/edu/bu/reptrack/
    MainActivity.kt          the only activity
    RepTrackApplication.kt   creates the AppContainer once per app start
    di/                      AppContainer, our simple manual dependency injection
    domain/auth/             sign-in checks (CredentialsValidator) and which screen to open first (FirstScreen)
    domain/profile/          profile model, form checks, starter plan rules, weight helpers (plain Kotlin)
    domain/workout/          starter and suggested routines, planned weights, routine edits, week plan, own plans, sessions and stats
    domain/exercise/         exercise model, catalog matching and how-to photo matching
    domain/run/              GPS rules (RunProgress), run maths, routes and polyline encoding
    domain/weight/           weight entries and the trend chart points
    domain/backup/           what a backup holds, and the results of a backup or restore (plain Kotlin)
    domain/settings/         theme mode
    domain/units/            kg or lb, cm or feet and inches, km or miles
    data/auth/               AuthRepository and its Firebase Authentication version
    data/profile/            ProfileRepository and its DataStore version
    data/workout/            WorkoutRepository, its Room version, the two entities and the DAO
    data/exercise/           ExerciseRepository, the wger API (Ktor), its Room cache and the refresh time
    data/demo/               how-to photos from Free Exercise DB, downloaded once and saved as a file
    data/plan/               PlanRepository: routine edits, training days and own plans in Room
    data/run/                RunRepository, its Room version and the RunRecorder for the run in progress
    data/location/           LocationTracker and its fused location version
    data/weight/             WeightRepository and its Room version
    data/watch/              WatchSync and its Wearable Data Layer version: sends the workout and the run to the watch, gets Skip rest and Finish back
    data/backup/             BackupRepository, the Room and Firestore sides of it, the WorkManager job and the trigger that asks for a backup
    data/db/                 RepTrackDatabase (Room, version 8, file reptrack.db)
    service/                 the foreground service that keeps a run going with the screen off
    ui/RepTrackApp.kt        picks the first screen, bottom bar or side rail, and nav host
    ui/AppViewModel.kt       picks the first screen: sign in, goal setup or the tabs
    ui/auth/                 sign-in screen and its ViewModel
    ui/navigation/           tab destinations and other routes (Workouts is a nested graph)
    ui/setup/                goal setup screen and its ViewModel
    ui/workouts/             Workouts tab, its This week card and its ViewModel
    ui/plan/                 week plan, routine and exercise picker screens and their ViewModels
    ui/session/              workout session screen and its ViewModel, and the picker for adding an exercise to a workout
    ui/howto/                how-to screen and the fading photos
    ui/exercises/            Exercises tab and exercise detail
    ui/run/                  run screen, run page, the route map, the walk or run bar and RunSession, which saves runs and keeps the watch up to date
    ui/run/story/            the story picture and sharing it
    ui/progress/             Progress tab, the weight chart and the past workout screen
    ui/profile/              Profile tab
    ui/components/           shared composables, like the units picker
    ui/units/                the units for the whole UI (LocalUnits) and their text
    ui/theme/                colors, text styles, shapes and theme

wear/src/main/java/edu/bu/reptrack/wear/
    MainActivity.kt          the watch app's only activity
    WatchApp.kt              the watch screens: the workout with its rest ring, and the walk or run
    WatchViewModel.kt        reads what the phone sends, and sends Skip rest and Finish
    WorkoutOnWatch.kt        the workout as the watch shows it
    RunOnWatch.kt            the walk or run as the watch shows it
    HeartRateMonitor.kt      heart rate from Health Services
    WatchFormat.kt           time, pace and weight text
```

## How we work

Each user story is a GitHub issue. Until December 6 we made one branch per feature and merged it through a pull request that the other person reviewed. In the last days before the final we worked on one `dev` branch and merged it into `main`. The presentation slides and most README updates were committed straight to `main`. The scrum master role rotates every week.

## Configuration and secrets

Sign-in uses Firebase Authentication, so the build needs a `google-services.json` file in the `app/` folder. It is listed in `.gitignore` and is never committed. **The build fails without it.**

GitHub Actions gets the file from a repository secret named `GOOGLE_SERVICES_JSON`, which the workflow writes to `app/google-services.json` before building.

The wger API, Free Exercise DB and OpenFreeMap need no API key or account.

Tests never talk to real Firebase: they use `FakeAuthRepository`. Passwords are never saved: the sign-in screen keeps the password in memory only, not in saved state.

Backup uses Cloud Firestore in the same Firebase project, so it needs no extra file. Create the database in the Firebase console (Build, Firestore Database) and publish rules that let each user reach only their own data:

```
rules_version = '2';
service cloud.firestore {
  match /databases/{db}/documents {
    match /users/{uid}/{document=**} {
      allow read, write: if request.auth != null && request.auth.uid == uid;
    }
  }
}
```

Each account's backup lives under `users/{uid}`: `workouts`, `runs`, `weights` and one `profile/main` document. Tests never talk to Firestore: they use fakes.

Run routes are backed up with their run, as an encoded polyline. A story picture leaves the phone only when the user taps Share.

## Outside resources and licenses

- Icons: Material Design icons by Google, Apache License 2.0. The plus, check, flame, play, run and stop icons were drawn for this project.
- Fonts: Archivo by The Archivo Project Authors and Barlow Condensed by The Barlow Project Authors, SIL Open Font License 1.1 (see `licenses/archivo-OFL.txt` and `licenses/barlow-condensed-OFL.txt`). We bundle static weights.
- Exercise catalog: data and pictures from wger (wger.de), Creative Commons Attribution-ShareAlike 4.0. The app shows this credit under the catalog.
- How-to photos and steps: Free Exercise DB by yuhonas (github.com/yuhonas/free-exercise-db), The Unlicense (public domain)
- Maps: MapLibre Android SDK, BSD 2-Clause License. Map tiles from OpenFreeMap (openfreemap.org), with map data © OpenStreetMap contributors (Open Database License) and the OpenMapTiles schema. The app shows this credit under every map.
- Jetpack libraries (Compose, Material 3, Navigation, Lifecycle, Activity, DataStore, Room, WorkManager, Wear Compose and Health Services): Apache License 2.0
- Firebase Authentication and Cloud Firestore (Firebase BoM, `firebase-auth`, `firebase-firestore`) and the Google services Gradle plugin: Apache License 2.0
- Google Play services location (fused location provider) and wearable (Wearable Data Layer): Android Software Development Kit License
- Ktor client, kotlinx.serialization and kotlinx.coroutines (including Play Services `await()` for Firebase tasks): Apache License 2.0
- Coil (image loading) and OkHttp: Apache License 2.0
- Tests only: kotlinx.coroutines test library, Ktor mock engine and Google's Accessibility Test Framework (through Compose UI test accessibility): Apache License 2.0
- The launcher icon was drawn for this project.
