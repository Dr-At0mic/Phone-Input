# Publishing on F-Droid

The `fdroid` build has no Google Play services (QR codes are read with the open-source
zxing-android-embedded) and no self-updater: F-Droid builds the app from source and delivers updates.

    ./gradlew :composeApp:assembleFdroidRelease

To get listed:

1. Fork https://gitlab.com/fdroid/fdroiddata and add `app.phoneinput.yml` from this folder as
   `metadata/app.phoneinput.yml` (update the version, versionCode and the full commit hash of the release tag).
2. Open a merge request; F-Droid's maintainers build it and may ask for changes.
3. The store listing (title, descriptions, icon, screenshots) comes from `fastlane/metadata/android`
   in this repository, and F-Droid picks up new releases from `v*` tags automatically.

F-Droid signs the app with its own key, so the F-Droid, GitHub and Play versions can't update each other.
