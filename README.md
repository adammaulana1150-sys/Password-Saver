<div align="center">

# PassVault

### Your passwords shouldn't need another account.

A fully offline password vault for Android. Save the logins you need, keep the keys on your device, and get on with your day.

<p>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white" alt="Android 8.0 and newer">
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose">
  <img src="https://img.shields.io/badge/Offline-by%20design-17383B" alt="Offline by design">
</p>

<p>
  <a href="app/release/PassVault.apk"><strong>Get the APK</strong></a>
  &nbsp;·&nbsp;
  <a href="#take-a-look">See the app</a>
  &nbsp;·&nbsp;
  <a href="#security-without-the-cloud">How it protects your vault</a>
</p>

</div>

<br>

<div align="center">
  <img src="app%20ss/home%20vault.jpeg" alt="PassVault home screen showing the vault, search, and add-password button" width="270">
</div>

<div align="center">
  <sub>Your vault lives on your phone. No account, sync server, or internet connection required.</sub>
</div>

<br>

## A smaller, more personal vault

PassVault is designed for one device and one person: **you**. Keep the passwords, URLs, and notes you use in everyday life close by, then search and copy what you need without sending your vault to a cloud service.

The interface stays out of the way. The security model stays on the device.

## Take a look

<table>
  <tr>
    <td align="center" width="25%">
      <img src="app%20ss/home%20vault.jpeg" alt="The PassVault home screen and vault search" width="180"><br>
      <strong>Your vault</strong><br>
      <sub>Search and sort saved entries.</sub>
    </td>
    <td align="center" width="25%">
      <img src="app%20ss/add%20entry.jpeg" alt="The form for adding a password entry" width="180"><br>
      <strong>Add an entry</strong><br>
      <sub>Keep a title, URL, notes, and password.</sub>
    </td>
    <td align="center" width="25%">
      <img src="app%20ss/edit%20entry.jpeg" alt="A saved entry with its password hidden" width="180"><br>
      <strong>Entry details</strong><br>
      <sub>Keep passwords hidden until you need them.</sub>
    </td>
    <td align="center" width="25%">
      <img src="app%20ss/settings%20vault.jpeg" alt="PassVault security, backup, restore, and auto-lock settings" width="180"><br>
      <strong>Your settings</strong><br>
      <sub>Manage your lock, backups, and auto-lock.</sub>
    </td>
  </tr>
</table>

## Made for real life

- **Find it fast.** Search by title, URL, or notes, then sort by name, newest, or recently updated.
- **Keep the useful bits together.** Each entry can hold a title, website, notes, and password.
- **Reveal only when you choose.** Passwords start hidden and can be copied when needed.
- **Leave less behind.** Copied passwords are cleared from the clipboard after 30 seconds.
- **Lock it when you leave.** Set an optional PIN and choose an auto-lock timeout.
- **Take your vault with you.** Create an encrypted backup file and restore by merging or replacing entries.

## Security without the cloud

PassVault is offline by design. Its Android app does not request internet access, and automatic cloud backup is disabled. Your vault is stored locally in a SQLCipher-encrypted database.

| Layer | What PassVault does |
| --- | --- |
| **Database** | Generates a random 256-bit key and encrypts the local database with SQLCipher. |
| **Key protection** | Uses Android Keystore to protect the database key. |
| **Optional PIN** | Can wrap the key with a PIN-derived key using PBKDF2-HMAC-SHA256 and a random salt (600,000 iterations). |
| **Recovery** | Offers a one-time recovery code to reset a forgotten PIN without a server or email. |
| **Encrypted backups** | Exports versioned text backups protected with AES-256-GCM. |
| **Screen and clipboard** | Blocks screenshots, hides passwords by default, and clears copied passwords after 30 seconds. |

With the optional PIN enabled, repeated failed attempts trigger an escalating delay. The PIN is optional; the local database remains protected by the Android Keystore either way.

> **A note on backups:** Keep your backup file and its PIN somewhere safe. The recovery code is for resetting your app PIN, not for decrypting an exported backup.

## Get PassVault

Download the APK from this repository:

**[Download PassVault APK](app/release/PassVault.apk)**

PassVault supports Android 8.0 (API 26) and newer. To build it yourself, open the repository in Android Studio or use the Gradle wrapper:

```shell
# Windows
.\gradlew.bat assembleDebug

# macOS / Linux
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Built with

**Kotlin** · **Jetpack Compose** · **Material 3** · **Navigation Compose** · **Room** · **SQLCipher** · **Android Keystore**

PassVault uses a single-activity MVVM architecture and targets Android API 36.

---

<div align="center">
  <sub>A password manager that minds its own business.</sub>
</div>
