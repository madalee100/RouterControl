# Supported Routers & Driver Architecture

Router Control uses a modular **RouterDriver Adapter Architecture** with automatic vendor fingerprinting and graceful offline fallbacks.

| Driver | Models / Firmware | Native Capabilities |
| :--- | :--- | :--- |
| **WE / Huawei** | HG630 V2, HG633, DG8045, DN8245V, HG8145V5 | Login, Connected Devices, MAC Filter Block/Unblock, Reboot, Wi-Fi Toggle, Guest Wi-Fi, Family DNS, VDSL SNR/Attenuation |
| **WE / ZTE** | ZXHN H168N (V3.1 / V3.5), H188A, H108N | Login, Connected Devices, MAC Filter Block/Unblock, Reboot, Wi-Fi Toggle, Guest Wi-Fi, Family DNS |
| **TP-Link / Mercusys** | Archer / WR / Deco / Mercusys HTTP API | Login, Devices, MAC Block/Unblock, Reboot, Wi-Fi Toggle, Guest Wi-Fi, QoS |
| **OpenWrt** | LuCI JSON-RPC (`/cgi-bin/luci/rpc`) | Full native Devices, Firewall MAC Block, Reboot, Wi-Fi, Guest Wi-Fi, SQM/CAKE QoS, DNS |
| **MikroTik** | RouterOS v7 REST API | Full native DHCP Leases, Firewall Drop Rules, Reboot, Simple Queue QoS, DNS |
| **Universal (Generic)** | Any Router Worldwide | 100% Offline LAN Scanner (ICMP/ARP/OUI), Intruder Alerts, Multi-AP Placement Radar, Pro Toolkit, Manual DNS Guide |
| **Demo Mode** | Built-in Offline Simulation | Full interactive demo of all 25+ features without connecting to a real router |

## Setting Up Your Router
1. Connect your Android phone to your home Wi-Fi.
2. Open **Settings → Router Connection & Profile**.
3. Tap **Auto** to automatically detect your Gateway IP (e.g., `192.168.1.1`).
4. Select your router brand (or choose **AUTO** for auto-fingerprinting).
5. Enter your router admin username and password and tap **Test & Save** — credentials are encrypted locally with **Android Keystore (AES-256-GCM)**.
