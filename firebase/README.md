# FitnessGO Cloud Firestore setup

The app uses **Cloud Firestore Native mode** through the Firebase Android SDK. No server,
Cloud Functions, service-account key, or public data path is required. The local Room database
keeps working when Firebase or the network is unavailable.

## One-time Firebase console setup

1. In the Firebase project `fitnessgo-dc0fa`, open **Build → Firestore Database**, create a
   database in **Native mode**, and choose a region close to your users.
2. Open **Build → Authentication → Sign-in method** and enable **Google**.
3. Add the SHA-1 of every signing certificate used for a build (at least the debug certificate)
   to the matching Android app. Google sign-in must work before sync can be linked.
4. Confirm the Android app ID is `com.example.fitnessgo` and download the refreshed
   `app/google-services.json` into `app/`. That file is gitignored and must not be committed.
5. Deploy the rules from the repository root:

   ```powershell
   npx --yes firebase-tools@latest login
   npx --yes firebase-tools@latest deploy --only firestore:rules --project fitnessgo-dc0fa
   ```

The rules allow only an authenticated user whose uid matches the tree:
`users/{uid}/programs/{uuid}`, `users/{uid}/history/{uuid}`, and
`users/{uid}/state/{profile|currentProgram|activeWorkout}`. Everything else is denied.
The client also always chooses the uid from Firebase Authentication, never from text input.

## Using sync

1. Sign in with Google on the Account tab.
2. Tap **Link and sync this device** and confirm. Existing device data is kept; the first sync
   combines routines/history and uploads local aggregates that have not reached Firestore.
3. Workout data continues to save to Room offline. The account and Progress tabs show pending,
   syncing, up-to-date, and failed states. WorkManager waits for connectivity and retries with
   exponential backoff; the Firestore listener asks for a sync when another device changes data.

The device is linked to one Firebase uid. Signing out leaves local data and stops uploads.
Signing into another uid shows a warning and does not upload or download until the user
explicitly resets local account data for that account.

## What is stored

- One immutable snapshot per completed session, including logged sets. A started workout gets a
  UUID run id; completion reuses it as the history document id, so retries do not duplicate history.
- One document per routine with nested workouts, exercises, and planned sets.
- Profile height/weight, current program selection, and the active workout snapshot.
- Demo rows (`Demo+` on Progress) and the exercise library/GitHub update machinery are local-only.

If Firestore is not enabled or rules deny the user, the UI reports a retryable failure. The
exercise library and offline logging are unaffected. Check `logcat` for `FirestoreSyncGateway`
warnings (document contents and tokens are not logged).

## Limits and conflicts

Each routine is one Firestore document and must stay below the 1 MiB document limit; an
oversized routine is reported as a failed sync, never truncated. Concurrent edits to different
routines sync independently. For the same routine, profile, selection, or active workout, the
last cloud write accepted wins as a whole (no field-level merge). Avoid recording sets for the
same active run on two devices at once.
