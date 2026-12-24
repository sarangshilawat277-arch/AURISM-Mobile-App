# AURISM Authentication Provider Setup

AURISM currently contains provider-neutral authentication contracts and a validated sign-in/create-account UI. Email/password and Google sign-in are **not connected** until an identity provider is configured.

## Required Firebase project configuration

1. Create or select a Firebase project owned by the app publisher.
2. Register the Android application using the exact application ID from `app/build.gradle.kts` (currently `com.aurism.app`).
3. Download the project's `google-services.json` from the Firebase Console and place it in the Android app module only after confirming the project and package ID.
4. Enable **Email/Password** in Firebase Authentication > Sign-in method.
5. Enable **Google** in the same section and configure the OAuth consent / branding details required by Google.
6. Add the app's signing-certificate SHA-1 and SHA-256 fingerprints in Firebase project settings. Debug and release signing certificates are different; configure each that will be used.
7. The Firebase Authentication SDK dependency has been added using Firebase Android BoM 35.3.0. The Google Services Gradle plugin and `google-services.json` are intentionally not enabled yet: they must match the app owner's verified Firebase project and Android package registration. Add them only after the owner/guardian completes the project setup and confirms the configuration.

## Security and release requirements

- Never commit service-account private keys, OAuth client secrets, signing keystores, passwords, or access tokens.
- Treat `google-services.json` as client configuration, not as a server credential; still review its package/project identifiers before adding it.
- Do not place privileged Firebase Admin credentials in the Android app.
- Enforce appropriate account protections and abuse controls in Firebase Console.
- Configure authorized domains and OAuth consent details for the intended release.
- Test sign-up, sign-in, invalid credentials, duplicate email, offline state, cancellation, sign-out, and expired/revoked sessions.
- Do not mark the user signed in until the provider confirms authentication.
- Map provider errors to safe, user-readable messages; never display tokens or raw credential payloads.
- Keep demo mode visibly separate from authenticated mode.

## AURISM implementation boundary

The current `AuthRepository` interface is the integration boundary. The Firebase Auth SDK dependency is present, but no Firebase project is configured and no Firebase-backed repository is enabled yet:
- `signInWithEmail(email, password)`
- `createAccountWithEmail(email, password)`
- `signInWithGoogle(idToken)`
- `signOut()`

The Compose screen currently validates input and explicitly reports that authentication is not connected. It does not transmit or save passwords. A Firebase-backed repository and lifecycle-aware auth state holder must be implemented and tested before enabling real sign-in buttons.

## Configuration needed before implementation

The app owner must create/select the Firebase project and confirm that it is the intended AURISM project. Do not send passwords, private keys, service-account JSON, OAuth client secrets, or signing keystores in chat. If project setup requires sharing configuration, use the official Firebase/Google console and repository secret/configuration facilities.
