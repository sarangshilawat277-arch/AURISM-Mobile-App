# Firebase authentication setup

AURISM includes Firebase Authentication dependencies and an email/password repository. The Google Services Gradle plugin is declared and is automatically applied when the private `app/google-services.json` file is supplied. The GitHub Actions workflow writes this file from the repository Actions secret `GOOGLE_SERVICES_JSON` during CI only; it is never committed. Push builds on `main` require the secret and validate its JSON plus the `com.aurism.app` package identifier. Pull-request builds without access to secrets skip Firebase configuration. Google sign-in is unavailable until its Android identity flow is implemented and configured. Do not treat the current authentication UI as production-ready.

## Required project configuration

1. An eligible project owner creates or selects the Firebase project and registers the Android app using the exact application ID `com.aurism.app`.
2. Download the project's `google-services.json` from Firebase Console and place it in `app/google-services.json`. The repository ignores this exact path; never commit this file to a public repository. Keep it in a private, access-controlled build environment or local developer setup.
3. The repository declares the Google Services Gradle plugin and applies it automatically when `app/google-services.json` exists. Verify that Gradle generates the default Firebase resources in that configured build.
4. Enable Email/Password in Firebase Authentication.
5. Add authorized SHA fingerprints for the Android signing certificates where required by the chosen identity providers.
6. Run the Android unit tests and assemble a debug APK. Then perform a controlled sign-in, account-creation, sign-out and app-restart test on a test account before calling authentication integrated.


## Password reset behavior

The sign-in screen includes a password-reset mode that validates the email address without requesting a password. When Firebase is configured, it calls Firebase Authentication's password-reset email operation. The success message is intentionally generic ("If an account exists...") to avoid exposing whether an email address has a registered account. When Firebase is not configured, no reset request is sent and the UI says so. Before release, configure the Firebase email template/action URL and test delivery, expiration, and completion using a controlled test account.

## Google sign-in remains a separate task

The current `signInWithGoogle(idToken)` repository method accepts a credential token, but the app does not yet launch the Android Credential Manager / Google identity flow or obtain that token. Before enabling the button, implement the supported Android identity flow, configure the Firebase project's web client ID and authorized SHA fingerprints, exchange the returned ID token through Firebase Auth, and test cancellation and error cases. Do not enable a button that cannot complete the full flow.

## Security and release checks

- Never commit service-account JSON, private keys, signing keys, passwords, or OAuth client secrets.
- Use Firebase Authentication and platform identity APIs; do not store raw passwords.
- Configure Firebase Authentication authorized domains and account policies as appropriate.
- Add App Check and review Firebase Security Rules for any future Firebase data services before production.
- Verify that password-reset email delivery, account deletion, sign-out, session restoration and error handling meet the app's privacy requirements.
- Use test accounts and do not place personal credentials in source code, chat, issue trackers or CI logs.

## Current implementation status

- Firebase Auth SDK and conditional Google Services Gradle plugin wiring: present.
- Private Firebase configuration: supplied to CI through `GOOGLE_SERVICES_JSON`; main builds validate JSON and the `com.aurism.app` package. End-to-end provider authentication remains untested.
- Email/password UI: present; blocked safely when Firebase is not configured.
- Password-reset flow: repository method and email-only UI flow implemented; requires Firebase Email/Password setup and end-to-end delivery testing.
- Google token exchange method: present.
- Android Google identity UI/token acquisition: not implemented.
- Production authentication validation: not completed.

Use the official Firebase Android setup and Authentication documentation for current console and Gradle steps; plugin versions and provider requirements can change.
