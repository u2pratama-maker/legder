# Building Ledgerly

## GitHub Actions

The workflow at `.github/workflows/android-apk.yml` builds a debug APK on pushes to
`main`/`master`, pull requests, and manual workflow dispatches. The generated artifact
is named `Ledgerly-debug-apk`; download it from the completed workflow run's **Artifacts**
section.

Expected APK path in the runner: `app/build/outputs/apk/debug/app-debug.apk`.

## Firebase configuration

The project can compile without `google-services.json`. Google Sign-In will report a
configuration error until the Firebase Android app configuration is supplied. To enable
Firebase-backed authentication and services, add the correct `app/google-services.json`
for application ID `com.aistudio.ledgerly.kpxmrv`. Do not commit private signing keys
or secrets.
