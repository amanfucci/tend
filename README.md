<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" alt="Tend app icon" width="128" />
</p>

<div align="center">
  <h1>Tend</h1> 

<img alt="GitHub Downloads (all assets, all releases)" src="https://img.shields.io/github/downloads/jksalcedo/tend/total">

<img alt="GitHub Release" src="https://img.shields.io/github/v/release/amanfucci/tend?include_prereleases&display_name=release&logo=GitHub&color=green">


A gentle Android app for tending the relationships that matter. Tend helps you remember to check in
with friends, family, and loved ones.
</div>

## Screenshots

|                                                       Dashboard                                                        |                                                         Connection Details                                                         |                                                         Import Contacts                                                          |
|:----------------------------------------------------------------------------------------------------------------------:|:----------------------------------------------------------------------------------------------------------------------------------:|:--------------------------------------------------------------------------------------------------------------------------------:|
|  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/dashboard.png" alt="Dashboard Screen" width="250">  |          <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/details.png" alt="Details Screen" width="250">          | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/import_contacts.png" alt="Import Contacts Screen" width="250"> |
|                                                     **Management**                                                     |                                                        **Share Connection**                                                        |                                                                                                                                  |
| <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/management.png" alt="Management Screen" width="250"> | <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/share_connection.png" alt="Share Connection Screen" width="250"> |                                                                                                                                  |

## Features

- **People** — Add contacts with phone, email, social links, and notes
- **Check-in frequency** — Set weekly, bi-weekly, monthly, or custom reach-out intervals
- **Important dates** — Track birthdays and other events
- **Interaction history** — Log backdated contact and combine methods in a daily record
- **Home dashboard** — See who is due soon and how many connections you are tending
- **Person details** — View contact info and relationship context at a glance
- **Offline-first** — Data stays on your device
- **Automatic daily backup** — Save backups of connections and interaction history to a folder you choose

## Log an interaction

Open a connection and tap **Log interaction**. The date starts at today. You can choose a past date, select any combination of contact methods, and add an optional note.

Tend combines logs for the same connection and local calendar day into one history entry, keeping the selected methods and notes. History shows the date and recorded methods.

## Automatic daily backup

1. On the home screen, open **More options → Data Management → Automatic Daily Backup**.
2. Choose a folder in Android's file picker, turn on **Back up daily**, and save. Use a folder that allows Tend to create, rename, and delete backup files.
3. Set **Backups to keep** to a positive whole number. The default is **7**.

Tend schedules a backup when you enable the feature and repeats it about every 24 hours. Android can delay background work. Tend saves at most one automatic backup per local calendar day in the selected folder. Each successful run removes the oldest automatic backups from this copy of Tend that exceed the limit. If you lower the limit, the next successful run applies it. Turning off the feature keeps existing backups.

See [Android's folder picker documentation](https://developer.android.com/training/data-storage/shared/documents-files#grant-access-directory) and [WorkManager's periodic work reference](https://developer.android.com/reference/androidx/work/PeriodicWorkRequest) for platform behavior.

## Export and restore a backup

Both **Data Management → Export Backup** and automatic daily backup write the same versioned JSON format. It includes all connections, including archived ones, along with every saved interaction's timestamp, methods, and notes.

To restore, open **Data Management → Import Backup**, confirm the replacement, and choose a manual export or an automatic backup. A valid backup with connections replaces the current connections and interaction history together. Empty backups leave app data untouched. Older Tend JSON backups that the app can read still restore connections. Those older files lack interaction history, so restoring one clears the current history.

## Interaction logging preview

Choose **Log interaction** for a connection. Select the date and any contact methods, then optionally add a note. Saving again for the same connection and local day combines the methods into one entry.

The [Issue-25 APK](https://github.com/amanfucci/tend/releases/tag/Issue-25) builds this feature line. This branch's JSON export covers connections. The [automatic daily backup branch](https://github.com/amanfucci/tend/tree/feature/automatic-daily-backup) also saves interaction history.

## Tech stack

- Kotlin
- Jetpack Compose & Material 3
- Koin
- Room
- Navigation Compose
- MVVM

## Community

**Telegram**: https://t.me/tend_community

## Requirements

- Android Studio Panda or newer (recommended)
- JDK 11+
- Android SDK 37.0
- minSdk 26

## Getting started

1. Clone the repository
   ```bash
   git clone https://github.com/jksalcedo/Tend.git
   cd Tend
   ```
2. Open the project in Android Studio
3. Sync Gradle and run the app configuration on a device or emulator


## Fork APK

Download the fork APK from [GitHub Releases](https://github.com/amanfucci/tend/releases). For CI builds, open a successful [Build Debug APK run](https://github.com/amanfucci/tend/actions/workflows/build-my-debug-apk.yml) and download the `tend-debug-*` artifact. Extract the ZIP to get the APK.

Android requires matching signing certificates for an in-place update. If an APK cannot update your installation, export a backup before uninstalling. A previous connection-only backup cannot recover interaction history.
