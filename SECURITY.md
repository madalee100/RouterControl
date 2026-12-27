# Security Policy — Router Control

Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.

## Supported Versions

| Version | Supported |
| :--- | :--- |
| `1.x` | ✅ Supported |

## Security Architecture
- All router and Access Point credentials are encrypted locally on-device using **Android Keystore (AES-256-GCM)**.
- No credentials, device lists, or LAN telemetry are ever transmitted to external servers.
- Official APK updates are distributed exclusively via GitHub Releases at `https://github.com/madalee100/RouterControl/releases` with SHA-256 verification.

## Reporting a Vulnerability
Please do **not** open a public GitHub issue for security vulnerabilities. Instead, report it privately via GitHub Security Advisories on `https://github.com/madalee100/RouterControl/security/advisories/new` with steps to reproduce and affected device/router details.
