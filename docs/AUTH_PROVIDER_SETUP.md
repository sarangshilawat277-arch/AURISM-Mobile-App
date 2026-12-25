# AURISM Authentication Provider Setup

AURISM has a Firebase-backed email/password repository and a Jetpack Compose sign-in/create-account flow. The UI checks for an initialized Firebase project before calling the provider. If Firebase is not configured, authentication actions fail safely without storing credentials.

## Current implementation

- `AuthRepository` defines email sign-in, account creation, Google ID-token sign-in, password reset and sign-out.
- `FirebaseAuthRepository` implements the contract and maps provider errors to safe user-facing messages.
- `FirebaseAuthRepository.createIfConfigured(context)` returns no repository when Firebase has not been initialized, preventing an unconfigured Firebase lookup from crashing the app.
- The root screen observes Firebase authentication state and restores an existing Firebase session.
- Authenticated workspace exit calls Firebase sign-out; guest access remains separate.
- Google sign-in is now connected to Android Credential Manager. The app requests a Google ID token using the Firebase-generated `default_web_client_id` resource and exchanges it through Firebase Authentication.
- The private Firebase configuration is supplied to GitHub Actions through the `GOOGLE_SERVICES_JSON` secret; the JSON file is generated during CI and is not committed.

## Required Firebase project configuration

These steps must be completed by the app owner/publisher, with an adult/guardian handling project ownership and release responsibilities:

1. Confirm the intended Firebase project and registered Android application ID: `com.aurism.app`.
2. Keep the matching `google-services.json` in a private, access-controlled configuration channel. Never commit it to the public repository.
3. Enable **Email/Password** in Firebase Authentication > Sign-in method if email authentication is required.
4. Enable **Google** in Firebase Authentication > Sign-in method.
5. Confirm that the Firebase configuration contains the generated OAuth web client ID used by `default_web_client_id`.
6. Register the appropriate Android signing-certificate SHA-1 and SHA-256 fingerprints in Firebase/Google project settings. Debug and release certificates differ.
7. Verify OAuth consent/branding and provider configuration according to Google's current requirements.

## Security and release requirements

- Never commit service-account private keys, OAuth client secrets, signing keystores, passwords or access tokens.
- Treat `google-services.json` as client configuration, not as a server credential; still verify its project and package identifiers.
- Never place Firebase Admin credentials in the Android app.
- Configure appropriate account protections and abuse controls in Firebase Console.
- Test sign-up, sign-in, invalid credentials, duplicate email, offline state, Google account selection/cancellation, session restoration, password reset and sign-out using controlled test accounts.
- Do not mark a user signed in until Firebase confirms authentication.
- Never display tokens or raw credential payloads.
- Keep guest access visibly separate from authenticated access.
- End-to-end authentication and device testing remain release gates; a successful CI build proves compilation and unit tests, not provider configuration or successful sign-in.

## Google sign-in flow

The current flow uses Android Credential Manager and Google Identity's `GetGoogleIdOption`; it does not use the deprecated Google Sign-In API. The generated web client ID is read from Firebase resources rather than hard-coded. The returned ID token is exchanged using Firebase `GoogleAuthProvider`.

If the web client ID is missing or Google is not enabled/configured, sign-in will not complete. The UI reports a safe setup/cancellation message. The app owner must complete provider setup and test on a physical Android device before describing Google sign-in as verified.

## Market and product boundary

AURISM is an educational market-analysis workspace. Authentication does not enable brokerage access, order placement, automated execution or real-money trading.
