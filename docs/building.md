# Building from source

You need JDK 17 or newer and the Android SDK (platform 36). Point Gradle at the SDK with `ANDROID_HOME`, or with a
`local.properties` file containing `sdk.dir=/path/to/Android/sdk`.

## Debug build

```bash
./gradlew assembleDebug
```

The APKs are in `app/build/outputs/apk/github/debug/` and `app/build/outputs/apk/play/debug/`. After you approve the
sign-in, a debug build shows the **Return to Opensolr Photos** page: tap its button to finish.

## Release build

Create `signing.properties` in the project root (it is git-ignored):

```properties
storeFile=/absolute/path/to/release.jks
storePassword=…
keyAlias=…
keyPassword=…
```

```bash
./gradlew assembleGithubRelease      # the APK for GitHub and sideloading
./gradlew bundlePlayRelease          # the app bundle for Google Play
```

The APK is `app/build/outputs/apk/github/release/app-github-release.apk`, the bundle
`app/build/outputs/bundle/playRelease/app-play-release.aab`. Without `signing.properties` they are built unsigned.

The `github` build updates itself from GitHub releases and can ask for Android's *All files access*, which it needs to
see PDFs saved by other apps. The `play` build does neither.
