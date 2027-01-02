# Access Points, Multi-AP Control & Placement Radar

Router Control automatically discovers secondary **Access Points (APs)**, **Repeaters**, and **Mesh Nodes** across your home network.

## Independent Encrypted Credentials Per Access Point
Because secondary Access Points typically have their own IP addresses and admin passwords:
1. Open the **APs** tab and tap **Discover APs**.
2. Tap **Login** (or tap **Reboot AP**) on any newly discovered Access Point.
3. Choose either:
   - **Use main router credentials** (ideal for unified Mesh systems), or
   - Enter a dedicated **Username & Password** for that specific Access Point.
4. Tap **Test & Save** — each AP's credentials are saved independently and encrypted with **Android Keystore (AES-256-GCM)**.

---

## Placement Advisor & Live Placement Radar

Router Control evaluates the wireless signal strength (`RSSI` in `dBm`) between your main router and each Access Point using scientific Wi-Fi thresholds:

| Signal Range (dBm) | Status | Recommendation |
| :--- | :--- | :--- |
| **`-50` to `-67 dBm`** | **Optimal Sweet Spot** | Best balance between high wireless backhaul speed and wide room coverage |
| **Stronger than `-50 dBm`** | **Very Close** | You can move the AP 3–5 meters further toward dead zones to widen coverage |
| **`-68` to `-75 dBm`** | **Too Far** | Move the AP 2–4 meters closer to the main router or away from thick concrete walls |
| **Weaker than `-75 dBm`** | **Critically Weak** | Move halfway toward the main router immediately, or connect via an **Ethernet (LAN) cable** |

### Using the Wi-Fi Coverage Map & Live Placement Radar
1. Open the **Access Points** tab (shown automatically when secondary Access Points are detected; counts exclude the main router).
2. Tap **Explore** next to **Wi-Fi Coverage** to expand the coverage map, then tap **Check this spot**.
3. Walk with your phone between your main router and the target room.
4. Watch the live `dBm` score and color aura until it turns **Emerald Green (`-55` to `-67 dBm`)** — that is the ideal spot to place your Access Point!
