# FAQ & Privacy Architecture

## Is Router Control really 100% offline?
**Yes.** All router API requests, LAN device discovery, OUI vendor matching, security auditing, speed anomaly detection, Access Point placement calculations, QR code generation, and Alexa/Google local voice actions execute **locally on your Android phone**.
- Zero analytics, zero telemetry, zero ads, and zero cloud accounts.
- The only optional external connections are checking **GitHub Releases** (`madalee100/RouterControl`) for in-app APK updates, **Opt-In Remote Access** if manually enabled, and **Opt-In WE (`my.te.eg`) Account Sync** which connects strictly over direct HTTPS from your phone to Telecom Egypt (`te.eg`) with zero cloud intermediaries.

## How are my router, Access Point & ISP credentials stored?
All usernames, passwords, and optional WE (`my.te.eg`) session tokens/cookies (for your main router, every individual Access Point, and linked ISP account) are encrypted on-device using hardware-backed **Android Keystore (`AES-256-GCM`)**. You can also enable **Biometric App Lock** (fingerprint / face unlock) in Settings.

## Can I back up my settings when switching phones?
Yes! Go to **Settings → Encrypted Backup & Restore**, choose a strong passphrase (6+ characters), and export a `PBKDF2WithHmacSHA256 + AES-256-GCM` encrypted backup containing your profiles, Access Points, custom device names, and schedules.

## What license is Router Control released under?
Router Control is free and open-source software copyrighted by **MADA** and licensed under the **GNU General Public License v3.0 (GPL-3.0)**. Anyone redistributing or modifying the project must preserve attribution and keep derivative works open-source under GPLv3.
