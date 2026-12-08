# RepTrack

RepTrack is an Android workout app for the gym and for home. You set a goal, plan your week, log your sets quickly, track walks and runs with GPS, and see your progress toward your goal weight.

Team project for CS 501 Mobile Application Development, Fall 2026, Boston University.

## Team

- Aayush Kumar
- Patrick Kola

## Status

Feature-complete beta (Project Update 2, November 24, 2026).

- Sign in: the app opens on a sign-in screen with Firebase email and password (sign in or create an account). The user can also choose "Use without an account", and that choice is remembered. After that the app opens on goal setup, or on the tabs if setup is done.
- Goal setup: after sign in the app asks for gender (female or male, required), height, weight, goal weight, goal (lose weight, build muscle or stay fit) and gym or home. Edit stats on the Profile tab opens the same form with the saved details filled in, titled "Edit your stats", with a Save button and no plan card or skip. It suggests a starter plan and saves the profile on the phone with DataStore. The user can also skip it.
- Home tab (the first tab): today's card with the goal ring and the week strip, the workout that is up next, the week plan, the user's workouts (the first five, with Show all when there are more), a "Make your own" section and a card to start a walk or run. A gym or home switch changes the suggested plan. A saved template is a "workout"; one that was done is a "session", listed in the Workout log on Progress. With no plan (setup skipped and no workouts of their own) nothing is suggested.
- Make your own: the big New workout button is the main way to build a plan: name it, then pick its exercises. The ⋮ menu on one of the user's own workouts deletes it. Suggested workouts are a smaller option and follow the plan: Push, Pull and Legs for the muscle-building gym plan, full body and circuits for the other gym plan, bodyweight ones for the home plans. Suggested workouts are only exercise names, matched to whatever catalog the phone has saved, so they work on any phone. Making a routine from the suggested plan keeps the plan's own routines and days.
- Week plan: each day of this week with what was done, what is today, what is coming and the rest days. On the suggested plan the user picks the training days. The user can also make their own plan: "Edit this plan" copies the suggested workouts and days so they can be changed, and "Start with a blank week" makes every day a rest day (with one empty workout to fill in). On their own plan, tapping a day offers to open its workout, switch workout (a page with all their workouts and a search box) or make it a rest day. It repeats every week.
- Workouts: open any workout to add, swap or remove exercises. Hold an exercise and slide it up or down to reorder it (it gets an outline while it moves; the ⋮ menu still has Move up and Move down). New exercises come from the wger catalog. A built-in routine can be reset. Each exercise can have a planned weight, typed when picking it or set later from its menu; the workout screen fills the weight box with it. A saved workout, or a past session with the weights that were lifted, can be shared as text from the share button next to its name.
- Workout session: log weight and reps for each exercise, edit or delete a set, add an exercise at any time, and finish the workout. Bad input shows a message and saves nothing. The rest timer is started by the user, from 30 seconds to 3 minutes, with plus or minus 15 seconds and skip; logging a set does not start it. The info button opens how to do the exercise.
- How to do it: two photos of the exercise (start and end position) that fade from one to the other, plus numbered steps, from Free Exercise DB. The photo set is downloaded once and saved on the phone.
- Exercises tab: the wger exercise catalog, downloaded with Ktor, saved in Room and refreshed once a day. Search, filter by category, and open an exercise for its muscles, equipment, picture and description. It works offline from the saved copy, and shows loading, empty and error states with Try again.
- Walk or run: GPS tracking with the fused location provider in a foreground service, so the run keeps going with the screen off. It shows distance, time, pace and calories, and asks for location (and notifications on Android 13 and newer) only when a run starts. Bad GPS fixes are dropped. A finished run is saved with its route. Back or the close button leaves the run screen without stopping the run: a "Run in progress" bar with the time and distance shows over the rest of the app, and tapping it returns to the run. Discard is the only way to stop a run without saving it.
- Run page and story: the route drawn on a map (MapLibre with OpenFreeMap tiles) with the run's stats. "Share to story" makes a 1080 × 1920 picture of the run (map, dark or lime style) and opens Instagram's story screen, or the share sheet. It can hide the first and last 200 m of the route.
- Progress tab: log weight and see the trend toward the goal weight on a chart, this week's workouts, distance and calories, the workout history and the runs. Tap a workout in the history to see every exercise and set of it, and a run to see its map.
- Profile tab: body stats and goal (with gender), the workouts done this week by name and date, the theme (dark, light or follow the phone), the units (kg or lb, cm or feet and inches, km or miles), and sign in or sign out. Everything is stored in kg, cm and meters; the units only change what is shown and typed.
- Accessibility and layout: every screen is checked with Google's Accessibility Test Framework in dark, light and at the largest font. Tablets get a side navigation rail, and text keeps a readable width.
- Backup: signed-in users can back up workouts, runs with their routes, weigh-ins, stats, their own workouts and the weights planned for each exercise to Cloud Firestore, and restore them on a new phone, from the Backup card on the Profile tab. A new phone gets them back by itself the first time it signs in. A backup also runs by itself, with WorkManager once the phone has a network, a little after something changes. Backup only adds: it never deletes from the cloud, and a restore only adds what the phone is missing, so restoring twice makes no copies. Signing out tries one last backup (for up to five seconds), and asks to confirm if it did not work. Workouts stay on the phone after sign-out, and the phone remembers which account owns them. When a different account signs in, the phone's workouts, runs, weigh-ins, plan and profile are deleted, then the new account's own backup is restored, so accounts never see each other's data. Choosing "Use without an account" on a phone an account owns deletes that account's data from the phone the same way. An account with no saved profile is asked to set up its goal and plan. When someone who used the app without an account signs in, the sign-in screen says the workouts on the phone will be added to the account.
- Known issues: at the largest font the plan card header on the Home tab and the bottom bar labels wrap badly. Some wger matches show odd equipment or muscles. Map tiles need an internet connection.

Work is tracked as GitHub issues on our project board.

## Planned features (final, December 8)

- Sign in with Google
- Fixes for the known issues above, and a full outdoor run test on a phone

## Architecture

One activity with a Jetpack Compose UI and Navigation Compose. There are no XML layouts or Fragments. The layers are:

- Compose screens, one package per feature under `ui/`
- ViewModels that expose one StateFlow of UI state each, and keep input in SavedStateHandle so it survives rotation
- Repositories (interfaces) that hide where data comes from, created once in `AppContainer`
- Data sources: Room (workouts, runs and routes, weights, the exercise catalog and plans, database version 8 with eleven tables) and DataStore (profile, theme, units and when the catalog was last downloaded) on the phone, the wger REST API and Free Exercise DB through Ktor, Firebase for accounts, Cloud Firestore for backups (written by a WorkManager job), and the fused location provider for runs

The run map is the only Android View: MapLibre's `MapView` inside `AndroidView`, with the screen's lifecycle passed to it.

## Requirements

- Android Studio, a recent version that supports Android Gradle Plugin 8.13
- JDK 17 or newer (the JDK bundled with Android Studio works)
- Android SDK 36
- An emulator or phone running Android 8.0 (API 26) or newer

## Setup and run

1. Clone the repo: `git clone https://github.com/pitbull51067/RepTrack.git`
2. Add `app/google-services.json` (see Configuration and secrets below).
3. Open the folder in Android Studio and wait for Gradle sync to finish.
4. Pick an emulator or a phone and press Run.

To build from the command line: `./gradlew assembleDebug`

To try a run on the emulator, start a run, then open Extended controls → Location → Routes and play a route.

## Tests

- Unit tests (421): `./gradlew testDebugUnitTest`
  - form checks, sign-in checks, starter plan rules, starter routines and weight helpers
  - backup: the repository (back up, restore, failures, per account), the Firestore document mapping, and when a backup is requested (`BackupTriggerTest`)
  - GPS rules (`RunProgressTest`: fuzzy fixes, jumps and standing-still drift add no distance), run maths, polyline encoding and route shapes
  - week plan, own plans and routine edits, weight trend, rest timer and set input checks
  - matching exercises to the wger catalog and to Free Exercise DB
  - every ViewModel, with fake repositories, including errors, empty states and coming back after the app is killed (SavedStateHandle)
  - wger download and the once-a-day refresh (`RoomExerciseRepositoryTest`, with Ktor's mock engine), the DataStore profile repository (temp file) and the saved Free Exercise DB copy (temp folder)
  - fakes for every repository are in `testing/`, so no test talks to real Firebase, wger or GPS
- Compose UI tests and Room tests (235, need a running emulator or a connected phone): `./gradlew connectedDebugAndroidTest`
  - Room repositories for workouts, runs, weights and plans, against an in-memory database
  - the Room side of backup (`RoomLocalBackupStoreTest`): what is read for a backup, and that a restore adds only what is missing
  - every screen: sign in, goal setup, Workouts, the workout session (`WorkoutSessionTest` logs a set), week plan, routine, exercise picker, Exercises, exercise detail, how-to, run, run page, story, Progress and Profile
  - tab navigation and back behavior
  - the story picture renderer
  - accessibility checks (`AccessibilityChecksTest`, 47 tests): touch targets, text contrast and labels on every screen, in dark, light and at the largest font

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
    data/backup/             BackupRepository, the Room and Firestore sides of it, the WorkManager job and the trigger that asks for a backup
    data/db/                 RepTrackDatabase (Room, version 8, file reptrack.db)
    service/                 the foreground service that keeps a run going with the screen off
    ui/RepTrackApp.kt        picks the first screen, bottom bar or side rail, and nav host
    ui/AppViewModel.kt       picks the first screen: sign in, goal setup or the tabs
    ui/auth/                 sign-in screen and its ViewModel
    ui/navigation/           tab destinations and other routes (Workouts is a nested graph)
    ui/setup/                goal setup screen and its ViewModel
    ui/workouts/             Workouts tab and its ViewModel
    ui/plan/                 week plan, routine and exercise picker screens and their ViewModels
    ui/session/              workout session screen and its ViewModel, and the picker for adding an exercise to a workout
    ui/howto/                how-to screen and the fading photos
    ui/exercises/            Exercises tab and exercise detail
    ui/run/                  run screen, run page and the route map
    ui/run/story/            the story picture and sharing it
    ui/progress/             Progress tab, the weight chart and the past workout screen
    ui/profile/              Profile tab
    ui/components/           shared composables
    ui/theme/                colors, text styles, shapes and theme
```

## How we work

Each user story is a GitHub issue. We make one branch per feature and merge it through a pull request that the other person reviews. All code goes through pull requests; only the presentation slides and README updates were committed straight to `main`. The scrum master role rotates every week.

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
- Jetpack libraries (Compose, Material 3, Navigation, Lifecycle, Activity, DataStore, Room): Apache License 2.0
- Firebase Authentication (Firebase BoM, `firebase-auth`) and the Google services Gradle plugin: Apache License 2.0
- Google Play services location (fused location provider): Android Software Development Kit License
- Ktor client, kotlinx.serialization and kotlinx.coroutines (including Play Services `await()` for Firebase tasks): Apache License 2.0
- Coil (image loading) and OkHttp: Apache License 2.0
- Tests only: kotlinx.coroutines test library, Ktor mock engine and Google's Accessibility Test Framework (through Compose UI test accessibility): Apache License 2.0
- The launcher icon was drawn for this project.
