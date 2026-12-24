# AURISM Authentication Provider Setup

AURISM now has a Firebase-backed email/password repository and a Compose sign-in/create-account flow. The UI checks for an initialized Firebase project before calling the provider. Until project configuration is completed, the email action clearly reports that credentials were not sent or saved.

## Current implementation

- `AuthRepository` defines email sign-in, account creation, Google token sign-in and sign-out.
- `FirebaseAuthRepository` implements the contract and returns safe user-facing errors.
- `FirebaseAuthRepository.createIfConfigured(context)` returns no repository when Firebase has not been initialized, preventing an unconfigured Firebase lookup from crashing the app.
- The root screen observes Firebase authentication state and restores an existing Firebase session.
- Authenticated workspace exit calls Firebase sign-out; demo access remains separate.
- Google sign-in is not wired to the UI yet. The repository accepts an ID token, but token acquisition through Android Credential Manager and OAuth client setup remain pending.
- Firebase project configuration is intentionally absent from the repository at this stage.

## Required Firebase project configuration

These steps must be completed by the app owner/publisher (with an adult/guardian handling project ownership and release responsibilities):

1. Create or select the intended Firebase project.
2. Register the Android application using the exact application ID from `app/build.gradle.kts` (currently `com.aurism.app`).
3. Obtain the matching `google-services.json` from Firebase Console and place it in the Android app module only after confirming the project and package ID.
4. Enable **Email/Password** in Firebase Authentication > Sign-in method.
5. For a later Google sign-in release, enable **Google**, configure the required OAuth branding/client, and add the app's signing-certificate SHA-1 and SHA-256 fingerprints. Debug and release signing certificates are different.
6. Add and verify the Google Services Gradle plugin/configuration only after the Firebase project details are confirmed. It is intentionally not enabled in the current CI-safe source.

## Security and release requirements

- Never commit service-account private keys, OAuth client secrets, signing keystores, passwords or access tokens.
- Treat `google-services.json` as client configuration, not as a server credential; still verify its package/project identifiers before adding it.
- Never place Firebase Admin credentials in the Android app.
- Configure appropriate account protections and abuse controls in Firebase Console.
- Test sign-up, sign-in, invalid credentials, duplicate email, offline state, cancellation, session restoration and sign-out before release.
- Do not mark a user signed in until Firebase confirms authentication.
- Map provider errors to safe user-readable messages; never display tokens or raw credential payloads.
- Keep demo mode visibly separate from authenticated mode.

## Google sign-in implementation boundary

Google sign-in requires an Android Credential Manager flow that obtains a Google ID token for the configured web client ID, followed by Firebase credential exchange. Do not use the deprecated Google Sign-In API. Do not add a hard-coded client ID or pretend the Google button is functional before the app owner configures the Firebase/Google project.

## Market and product boundary

AURISM is an educational market-analysis workspace. Authentication does not enable brokerage access, order placement, automated execution or real-money trading.
