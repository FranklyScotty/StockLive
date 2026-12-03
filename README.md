# Stock Live

Android app (12+) that shows stock prices in a live notification, themed with Material You.
Prices come from Yahoo Finance's unofficial chart endpoint.

The app's **Check for update** button installs the APK from the latest GitHub release.
To publish one: raise `versionCode` and `versionName`, build, and create a release tagged
`v<versionName>` with the APK attached. Build on the same computer so the signing key matches.

Build: `./gradlew assembleDebug` (needs the Android SDK, API 37).
