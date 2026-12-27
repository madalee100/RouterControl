# Optional Google Home Native Device Integration ("Works with Google")

Google Home's **Add Device → Works with Google** requires a public HTTPS Cloud-to-Cloud Fulfillment endpoint implementing `action.devices.SYNC`, `QUERY`, and `EXECUTE`.

If you want your Router, Access Points, Smart Modes, Guest Wi-Fi, and Family Shield to appear as **native ON/OFF switches inside the Google Home app** from anywhere:

1. Deploy [`google-home-worker.js`](google-home-worker.js) for free on **Cloudflare Workers**.
2. Set Worker environment variables:
   - `HOME_BRIDGE_URL` = Your private Cloudflare Tunnel / Tailscale Funnel URL pointing to your Android phone's Local Bridge (`http://<phone-ip>:8765`).
   - `BRIDGE_SECRET` = Your private secret token.
3. Open **Google Home Developer Console** → Create Project → **Cloud-to-cloud** → Add Integration:
   - **Fulfillment URL:** `https://<your-worker>.workers.dev/fulfillment`
   - **Authorization URL:** `https://<your-worker>.workers.dev/auth`
   - **Token URL:** `https://<your-worker>.workers.dev/token`
4. Open the **Google Home App** on Android → **Devices → + Add → Works with Google → `[test] Router Control`**.
5. All 8 switches (`Router Restart`, `Home Wi-Fi`, `Guest Wi-Fi`, `Game Mode`, `Streaming Mode`, `Downloading Mode`, `Browsing Mode`, `Family Shield`) appear immediately as real Google Home devices!
