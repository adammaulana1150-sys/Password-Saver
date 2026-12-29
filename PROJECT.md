# PasswordSaver - Project Overview & Development Guidelines

## Project Rules
- **Language & Tech Stack**: Kotlin, Jetpack Compose, Material 3, Single Activity architecture, MVVM pattern.
- **Privacy & Connectivity**: Fully offline. No `INTERNET` permission in `AndroidManifest.xml`, no remote servers, no analytics.
- **Data & Backups**: Android automatic cloud backup and device-to-device transfer are disabled (`android:allowBackup="false"` + `data_extraction_rules.xml` + `backup_rules.xml`). Manual encrypted backup/export & restore supported via Android SAF file picker. Note: **Part 8 asks for a backup PIN (8+ digits) when app lock is off, or current PIN when app lock is on.**
- **Security & Authentication**:
  - PIN only (minimum 8 digits, digits only).
  - No biometric (fingerprint/face) unlock allowed.
  - Initial setup: No PIN on first install; user creates it in Settings (Vault shows a "Create PIN" banner with a "Not now" dismiss button).
  - Database Key Protection: Derived from PIN using PBKDF2-HMAC-SHA256 (600,000 iterations) with a random salt, wrapped with Android Keystore. Safe switchover verifies decryption before removing legacy key. SQLCipher optimized with `PRAGMA kdf_iter = 1;` to avoid redundant KDF overhead.
  - Optional App Lock: Users can turn off app lock in Settings (requires PIN confirmation and warns that anyone using the unlocked phone can see all passwords), safely switching back to a Keystore-protected database key and removing PIN/recovery code copies.
  - Recovery Code: Random 130+ bit recovery code generated using Crockford's Base32 alphabet (no ambiguous characters `0`, `O`, `I`, `1`). Shown once and requires typing it back for confirmation. Stored as a second encrypted key wrap. Used via "Forgot PIN?" on the lock screen.
  - Rate Limiting: After 5 wrong PINs, exponential lockout delay enforced using monotonic `SystemClock.elapsedRealtime()` and persisted UTC timestamps (survives app restart, reboots, and phone clock changes).
  - Screenshot Protection: `FLAG_SECURE` applied to all screens.
- **UI & Localization**: Light theme only (hardcoded light palette), English language only.
- **Login Entry Rule (Permanent)**: The username/email field is permanently removed and will NOT be added in any future part. No copy-username feature will ever be added.
- **Navigation Rule**: Favorites tab/screen and star buttons removed. Bottom navigation contains only Vault and Settings.

---

## Folder Structure
```text
passwordsaver/
├── PROJECT.md
├── build.gradle.kts
├── gradle/
│   └── libs.versions.toml
└── app/
    ├── build.gradle.kts
    ├── schemas/
    │   └── com.personal.passwordsaver.data.db.AppDatabase/
    │       ├── 1.json
    │       ├── 2.json
    │       └── 3.json
    └── src/
        └── main/
            ├── AndroidManifest.xml
            ├── keepRules/
            │   └── rules.keep
            ├── res/
            │   ├── font/
            │   │   └── manrope.ttf
            │   └── xml/
            │       ├── backup_rules.xml
            │       └── data_extraction_rules.xml
            └── java/com/personal/passwordsaver/
                ├── MainActivity.kt
                ├── PasswordSaverApplication.kt
                ├── data/
                │   ├── backup/
                │   │   └── BackupRestoreManager.kt
                │   ├── db/
                │   │   ├── AppDatabase.kt
                │   │   ├── dao/
                │   │   │   └── PasswordEntryDao.kt
                │   │   └── entity/
                │   │       ├── Category.kt
                │   │       ├── PasswordEntry.kt
                │   │       └── PasswordHistory.kt
                │   ├── repository/
                │   │   └── PasswordRepository.kt
                │   └── security/
                │       ├── DatabaseKeyException.kt
                │       └── KeyManager.kt
                ├── ui/
                │   ├── navigation/
                │   │   ├── Screen.kt
                │   │   └── AppNavigation.kt
                │   ├── screens/
                │   │   ├── SettingsScreen.kt
                │   │   ├── EntryDetailScreen.kt
                │   │   ├── AddEditEntryScreen.kt
                │   │   ├── LockScreen.kt
                │   │   └── RecoveryCodeScreen.kt
                │   ├── theme/
                │   │   ├── Color.kt
                │   │   ├── Theme.kt
                │   │   └── Type.kt
                │   └── viewmodel/
                │       ├── AddEditViewModel.kt
                │       ├── BackupRestoreViewModel.kt
                │       ├── EntryDetailViewModel.kt
                │       ├── PinViewModel.kt
                │       └── VaultViewModel.kt
                │       └── ViewModelFactory.kt
                └── util/
                    └── ClipboardManagerHelper.kt
```

---

## Theme & Styling Specs
- **Primary / Main Button**: `#F2B441`
- **Background**: `#F1F6F5`
- **Text Primary**: `#10343A`
- **Font Family**: Manrope (bundled variable font in `res/font/manrope.ttf` with explicit `FontVariation` weights 400, 600, 700).

---

## Progress & Roadmap

### [x] Part 1: Foundation
- Initial project structure, package configuration (`minSdk 26`, `targetSdk 36`, `compileSdk 37`).
- Automatic backup disabled & internet permission restricted.
- Theme implementation (Light mode only with custom colors and Manrope typography).
- Bottom Navigation (Vault, Settings).
- Placeholder screens with inter-screen navigation buttons.

### [x] Part 2: Security & Database Setup (Completed)
- Room (`androidx.room`) + SQLCipher (`net.zetetic:sqlcipher-android`) integration.
- 256-bit random database key generated on first run, encrypted with Android KeyStore (AES-GCM-256) and saved in private storage.
- Key isolation in `KeyManager` with explicit `DatabaseKeyException` error protection (no overwrite or data deletion on key error).
- Data model `PasswordEntry` (id, title, website/URL, notes, password, createdAt, updatedAt) — username field removed.
- Non-destructive Room Migration (1 -> 2) preserving existing user data.
- Full CRUD operations with Repository and ViewModels off main thread (`Dispatchers.IO`).
- Vault screen with empty state & title-only entry listing, Add/Edit entry screen with title validation & URL/Notes/Password fields, Entry detail screen with delete confirmation dialog.
- Device-to-device transfer and cloud backup exclusions in `data_extraction_rules.xml` & `backup_rules.xml`.
- Exported Room database schemas (1.json, 2.json).

### [x] Part 3: Show/Hide, Copy, Clipboard Clearing, Search, Sorting (Completed)
- Password hidden by default on Detail and Add/Edit screens; auto-hidden on screen dispose (`DisposableEffect`).
- Copy buttons for password and URL with short "Copied" Toast feedback.
- Copied passwords marked sensitive via `ClipDescription.EXTRA_IS_SENSITIVE` (API 33+).
- Automatic clipboard clearing after 30 seconds (restarting timer on new copy, clearing only if content matches).
- Vault search by title, URL, and notes (never password), with "No results" empty state.
- Vault sorting by Name A-Z, Name Z-A, Newest, and Recently Updated with persistence across app sessions via `SharedPreferences`. Ephemeral search text is never saved to disk.

### [x] Part 4: PIN, Lock, Auto-lock, Attempt Delay, Screenshot Blocking (Completed)
- Create and change PIN in Settings (digits only, minimum 8 digits, entered twice with current PIN verification on change).
- No PIN on first install; app opens normally and Vault shows a "Create PIN" banner with a "Not now" dismiss button.
- PBKDF2-HMAC-SHA256 slow KDF (600,000 iterations) + random salt protecting the database key, with Android Keystore as outer layer. Safe switchover verifies decryption before removing legacy key. Automatic upgrading of existing PINs on unlock.
- Lock screen with numeric keypad (0-9, backspace) on fresh start and after auto-lock timeout. Requires explicit tap on Unlock button (no auto-submit at 8 digits). Back button is intercepted and cannot bypass the lock.
- Rate limiting after 5 wrong PINs with exponential lockout delay using monotonic `SystemClock.elapsedRealtime()` and wall-clock time (survives reboots and clock changes). Never wipes data.
- `FLAG_SECURE` applied on all screens for screenshot and recording protection.
- Optimized performance: Key derivation, database opening (`PRAGMA kdf_iter = 1;`), and first list load times measured and executed off the main thread with progress indicator and double-tap blocking.

### [x] Part 5: Recovery Code (Completed)
- Random recovery code generated using Crockford's Base32 alphabet (>= 128 bits entropy).
- Shown once in `RecoveryCodeScreen` with no copy button and required type-back confirmation.
- Second encrypted database key copy stored in SharedPreferences wrapper slot 1.
- "Forgot PIN?" on lock screen allows entering the recovery code to reset PIN and generate a new recovery code safely.
- Settings provides options to create or view/regenerate recovery codes with PIN verification.
- Added "Turn off app lock" in Settings (requires PIN confirmation and warns that anyone using the unlocked phone can see all passwords), safely switching back to a Keystore-protected database key and removing PIN/recovery code copies.

### [x] Part 8: Manual Encrypted .txt Backup and Restore (Completed)
- Export encrypted `.txt` backup file using Android SAF file picker (`CreateDocument`), securing the payload with AES-GCM and PBKDF2-HMAC-SHA256 (600,000 iterations).
- Automatically prompts for current PIN when app lock is on, or a new 8+ digit backup PIN when app lock is off, with optional recovery code verification.
- Import backup file using SAF file picker (`OpenDocument`), validating the entire file first before making changes.
- Choice of **Merge** (no exact duplicates) or **Replace** (overwrite all).
- Restoring preserves existing PIN/lock settings. SAF file picker activity state is preserved against auto-lock interruption.
- Favorites tab/screen and star buttons removed; bottom navigation contains only Vault and Settings.

### [x] Part 9: Testing and Release (Completed)
- Reviewed codebase for data loss risks, crashes, logged secrets, unused code, Favorites, and username leftovers.
- Confirmed zero `INTERNET` permission in release build, automatic backup disabled (`allowBackup="false"` + `data_extraction_rules.xml` + `backup_rules.xml`), screenshots blocked (`FLAG_SECURE`), and release build optimized with R8 code shrinking and ProGuard keep rules for Room and SQLCipher.
- Version code set to `1`, version name set to `1.0`.
- Manual test checklist and signing guide provided.
