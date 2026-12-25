# Firebase authentication setup

AURISM includes Firebase Authentication for email/password and Google sign-in. Google sign-in uses Android Credential Manager to obtain a Google ID token and exchanges it through Firebase Authentication. The Google Services Gradle plugin is applied when the private `app/google-services.json` file is supplied.

The GitHub Actions workflow writes this file from the repository Actions secret `GOOGLE_SERVICES_JSON` during CI only; it is never committed. Push builds on `main` require the secret and validate its JSON plus the `com.aurism.app` package identifier. Pull-request builds without access to secrets skip private Firebase configuration.

## Required project configuration

These steps belong to the app owner/publisher, with an adult/guardian handling project ownership and release responsibilities:

1. Confirm the Firebase project and Android app registration use the exact application ID `com.aurism.app`.
2. Keep the matching `google-services.json` in a private, access-controlled environment. The repository ignores this path; never commit it to the public repository.
3. Confirm the Google Services Gradle plugin generates the default Firebase resources, including `default_web_client_id`.
4. Enable **Email/Password** and **Google** under Firebase Authentication sign-in providers if both methods are intended.
5. Add the correct SHA-1 and SHA-256 fingerprints for each Android signing certificate used. Debug and release signing certificates differ.
6. Complete Google's OAuth branding/consent configuration as required.
7. Use controlled test accounts for end-to-end checks.

## Password reset behavior

The sign-in screen includes a password-reset mode that validates the email address without requesting a password. When Firebase is configured, it calls Firebase Authentication's password-reset email operation. The success message is intentionally generic to avoid revealing whether an account exists. Before release, configure the Firebase email template/action URL and test delivery, expiration and completion using a controlled test account.

## Google sign-in behavior

The Android UI now launches Credential Manager with a Google ID-token option. It reads the OAuth web client ID from Firebase-generated resources, validates the returned credential type, and exchanges the ID token through Firebase Authentication.

Google sign-in still depends on owner-side configuration: the Google provider must be enabled, the expected web client ID must exist, and Android signing fingerprints must be registered where required. Cancellation and setup failures are mapped to generic user-facing messages. A successful CI build does not prove that Google sign-in works on a device.

## Security and release checks

- Never commit service-account JSON, private keys, signing keys, passwords or OAuth client secrets.
- Use Firebase Authentication and platform identity APIs; do not store raw passwords or ID tokens in app storage.
- Configure Firebase account protections and abuse controls.
- Add App Check and review Firebase Security Rules before introducing Firebase-backed user data.
- Review account deletion, privacy disclosures, password-reset delivery, sign-out, session restoration and error handling before release.
- Do not place personal credentials in source code, chat, issue trackers or CI logs.
- Email/password sign-in and Google sign-in were successfully verified on a physical Android device using the Build #440 debug APK (2026-12-25). Repeat these checks with the final release-signed build before publication.

## Current implementation status

- Firebase Auth SDK and conditional Google Services Gradle plugin wiring: present.
- Private Firebase configuration: supplied to CI through `GOOGLE_SERVICES_JSON`; main builds validate JSON and the `com.aurism.app` package.
- Email/password UI and repository: implemented; provider enablement confirmed and sign-in successfully device-tested on Build #440.
- Password-reset flow: implemented; email template and end-to-end delivery testing remain.
- Android Google identity UI/token acquisition: implemented using Credential Manager.
- Firebase Google token exchange: implemented; end-to-end Google sign-in succeeded on Build #440.
- Firebase Email/Password and Google providers: enabled; both sign-in methods passed a physical-device test on Build #440.
- Production/release-signed authentication validation: not completed. Build #440 is a debug build; release signing fingerprints and final-build regression testing remain required.

Use current official Firebase Android setup and Authentication documentation for console and Gradle steps; provider requirements can change.
