/**
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 *
 * Router Control — Production Cloud-to-Cloud Smart Home Bridge
 * Runs on Cloudflare Workers + Durable Objects (zero external DB required).
 *
 * Supports:
 *  - Google Home Cloud-to-Cloud (`action.devices.types.ROUTER`, `NetworkControl`, `Reboot`, `OnOff`)
 *    + Google Home App Flip for Android + Standard OAuth 2.0 (Auth Code + Refresh Token)
 *  - Amazon Alexa Smart Home Skill v3 (`ROUTER`, `ToggleController`, `ModeController`, `EndpointHealth`)
 *    + App-to-App Account Linking
 *  - Multi-Device Home Relay Registry (e.g. dedicated old Redmi Note 7 as 24/7 Active Relay Hub
 *    + Primary Phone as zero-background Controller that picks/switches the Active Relay)
 *  - Encrypted Outbound WebSocket (`wss://.../ws/relay`) — zero router ports opened, CGNAT-safe,
 *    and router admin credentials NEVER leave the home LAN.
 */

const TOKEN_PREFIX_ACCESS = 'rcat_';
const TOKEN_PREFIX_REFRESH = 'rcrt_';
const TOKEN_PREFIX_CODE = 'rcac_';
const PAIRING_TTL_MS = 10 * 60 * 1000;
const AUTH_CODE_TTL_MS = 5 * 60 * 1000;
const ACCESS_TOKEN_TTL_SEC = 3600;
const RELAY_COMMAND_TIMEOUT_MS = 9500;

function randomToken(bytes = 24) {
  const arr = new Uint8Array(bytes);
  crypto.getRandomValues(arr);
  return Array.from(arr, (b) => b.toString(16).padStart(2, '0')).join('');
}

function randomShortCode(length = 8) {
  const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  const arr = new Uint8Array(length);
  crypto.getRandomValues(arr);
  return Array.from(arr, (b) => alphabet[b % alphabet.length]).join('');
}

async function sha256Hex(value) {
  const data = new TextEncoder().encode(String(value));
  const digest = await crypto.subtle.digest('SHA-256', data);
  return Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, '0')).join('');
}

function parseScopedToken(token, expectedPrefix) {
  if (!token || typeof token !== 'string' || !token.startsWith(expectedPrefix)) return null;
  const body = token.slice(expectedPrefix.length);
  const dot = body.indexOf('.');
  if (dot <= 0 || dot >= body.length - 1) return null;
  return { homeId: body.slice(0, dot), secret: body.slice(dot + 1) };
}

function parseBearerHeader(request) {
  const auth = request.headers.get('Authorization') || '';
  if (!auth.toLowerCase().startsWith('bearer ')) return null;
  return auth.slice(7).trim();
}

function jsonResponse(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      'Content-Type': 'application/json; charset=utf-8',
      'Cache-Control': 'no-store',
      ...extraHeaders
    }
  });
}

function htmlResponse(html, status = 200) {
  return new Response(html, {
    status,
    headers: {
      'Content-Type': 'text/html; charset=utf-8',
      'Cache-Control': 'no-store'
    }
  });
}

function escapeHtml(str) {
  return String(str || '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function getHubStub(env, homeId) {
  const id = env.HOME_HUB.idFromName(homeId);
  return env.HOME_HUB.get(id);
}

function isClientAllowed(env, clientId) {
  const raw = (env?.ALLOWED_OAUTH_CLIENTS || '').trim();
  if (!raw) return Boolean(clientId && clientId.length >= 3);
  const allowed = raw.split(',').map((s) => s.trim()).filter(Boolean);
  return allowed.includes(clientId);
}

function isValidRedirectUri(uri) {
  if (!uri || typeof uri !== 'string') return false;
  try {
    const parsed = new URL(uri);
    return parsed.protocol === 'https:' ||
      parsed.protocol === 'routercontrol:' ||
      (parsed.protocol === 'http:' && (parsed.hostname === 'localhost' || parsed.hostname === '127.0.0.1'));
  } catch {
    return false;
  }
}

async function parseFormOrJsonBody(request) {
  const ct = (request.headers.get('Content-Type') || '').toLowerCase();
  if (ct.includes('application/json')) {
    return (await request.json().catch(() => ({}))) || {};
  }
  const text = await request.text();
  const params = new URLSearchParams(text);
  const out = {};
  for (const [k, v] of params.entries()) out[k] = v;
  return out;
}

function extractOAuthClientCredentials(request, body) {
  let clientId = body.client_id || '';
  let clientSecret = body.client_secret || '';
  const auth = request.headers.get('Authorization') || '';
  if (auth.toLowerCase().startsWith('basic ')) {
    try {
      const decoded = atob(auth.slice(6).trim());
      const idx = decoded.indexOf(':');
      if (idx > 0) {
        clientId = clientId || decoded.slice(0, idx);
        clientSecret = clientSecret || decoded.slice(idx + 1);
      }
    } catch {
      // Ignore malformed basic auth
    }
  }
  return { clientId, clientSecret };
}

function renderOAuthConsentPage({ clientId, redirectUri, state, scope, error = '' }) {
  return `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>Link Router Control</title>
  <style>
    :root { color-scheme: dark; }
    body { margin:0; font-family: system-ui, -apple-system, sans-serif; background:#0d131a; color:#edf2f7; display:grid; place-items:center; min-height:100vh; padding:20px; }
    .card { width:100%; max-width:420px; background:#151f2b; border:1px solid #263649; border-radius:20px; padding:24px; box-shadow:0 20px 50px rgba(0,0,0,.4); }
    h1 { margin:0 0 8px; font-size:22px; }
    p { margin:0 0 16px; color:#9fb0c3; font-size:14px; line-height:1.5; }
    label { display:block; font-size:13px; color:#c8d6e5; margin:12px 0 6px; font-weight:600; }
    input { width:100%; box-sizing:border-box; padding:12px 14px; border-radius:12px; border:1px solid #30445b; background:#0d141d; color:#fff; font-size:15px; }
    .err { background:#3a1920; border:1px solid #8a2b3d; color:#ffb4c2; padding:10px 12px; border-radius:12px; margin-bottom:14px; font-size:13px; }
    .actions { display:flex; gap:10px; margin-top:20px; }
    button { flex:1; padding:12px; border-radius:12px; border:none; font-size:15px; font-weight:700; cursor:pointer; }
    .primary { background:#38a169; color:#fff; }
    .cancel { background:#243344; color:#cbd5e0; }
  </style>
</head>
<body>
  <form class="card" method="POST" action="/oauth/authorize">
    <h1>Link Router Control</h1>
    <p>Once linked, your voice assistant will have permission to control the router features you enabled on your Home Relay Hub. Your router admin password stays strictly on your local network.</p>
    ${error ? `<div class="err">${escapeHtml(error)}</div>` : ''}
    <input type="hidden" name="client_id" value="${escapeHtml(clientId)}" />
    <input type="hidden" name="redirect_uri" value="${escapeHtml(redirectUri)}" />
    <input type="hidden" name="state" value="${escapeHtml(state)}" />
    <input type="hidden" name="scope" value="${escapeHtml(scope)}" />
    <label for="home_id">Home ID (from Router Control app)</label>
    <input id="home_id" name="home_id" required placeholder="e.g. h_7f3a9c..." autocomplete="off" />
    <label for="pairing_token">Link / Pairing Code (from Smart Home screen)</label>
    <input id="pairing_token" name="pairing_token" required placeholder="8-character pairing code" autocomplete="off" />
    <div class="actions">
      <button type="submit" name="decision" value="cancel" class="cancel" formnovalidate>Cancel</button>
      <button type="submit" name="decision" value="approve" class="primary">Agree and link</button>
    </div>
  </form>
</body>
</html>`;
}

/**
 * Durable Object representing one home's Smart Home Relay Hub, device registry,
 * OAuth2 token store, live router state cache, and active WebSocket relay connections.
 */
export class HomeRelayHubDO {
  constructor(state, env) {
    this.state = state;
    this.env = env;
    /** @type {Map<string, WebSocket>} */
    this.sockets = new Map();
    /** @type {Map<string, {resolve: Function, reject: Function, timer: any}>} */
    this.pendingCommands = new Map();
  }

  async loadMeta() {
    return (await this.state.storage.get('meta')) || null;
  }

  async saveMeta(meta) {
    await this.state.storage.put('meta', meta);
  }

  async loadRelays() {
    return (await this.state.storage.get('relays')) || {};
  }

  async saveRelays(relays) {
    await this.state.storage.put('relays', relays);
  }

  async loadLastState() {
    return (await this.state.storage.get('lastState')) || {
      online: false,
      routerModel: 'Home Router',
      driverType: 'GENERIC',
      mainWifiEnabled: true,
      mainSsid: '',
      guestWifiEnabled: false,
      guestSsid: '',
      familyShieldEnabled: false,
      activeMode: 'NORMAL',
      connectedDevicesCount: 0,
      lastDownloadMbps: 0,
      lastUploadMbps: 0,
      updatedAtMs: 0
    };
  }

  async saveLastState(snapshot) {
    await this.state.storage.put('lastState', snapshot);
  }

  async verifyDeviceToken(token) {
    if (!token) return null;
    const tokenHash = await sha256Hex(token);
    const relays = await this.loadRelays();
    for (const dev of Object.values(relays)) {
      if (dev.tokenHash === tokenHash) return dev;
    }
    return null;
  }

  async verifyAccessToken(rawToken) {
    const parsed = parseScopedToken(rawToken, TOKEN_PREFIX_ACCESS);
    if (!parsed) return null;
    const tokenHash = await sha256Hex(rawToken);
    const record = await this.state.storage.get(`access:${tokenHash}`);
    if (!record) return null;
    if (record.expiresAtMs && Date.now() > record.expiresAtMs) {
      await this.state.storage.delete(`access:${tokenHash}`);
      return null;
    }
    return record;
  }

  getActiveRelayRecord(meta, relays) {
    const activeId = meta?.activeRelayId;
    if (activeId && relays[activeId]) return relays[activeId];
    // Fall back only to a registered HOME_RELAY_HUB (never a primary phone CONTROLLER)
    const hubs = Object.values(relays).filter((r) => r.role === 'HOME_RELAY_HUB');
    return hubs.find((h) => this.sockets.has(h.deviceId)) || hubs[0] || null;
  }

  formatRelayPublic(dev, activeRelayId) {
    const connected = this.sockets.has(dev.deviceId);
    return {
      deviceId: dev.deviceId,
      deviceName: dev.deviceName,
      model: dev.model || '',
      manufacturer: dev.manufacturer || '',
      androidVersion: dev.androidVersion || '',
      role: dev.role || 'CONTROLLER',
      isOnline: connected,
      isActivePrimary: dev.deviceId === activeRelayId,
      batteryPercent: dev.batteryPercent ?? -1,
      isCharging: Boolean(dev.isCharging),
      batteryTempC: dev.batteryTempC ?? 0,
      lastSeenMs: dev.lastSeenMs || 0,
      routerModel: dev.routerModel || '',
      driverType: dev.driverType || 'GENERIC',
      capabilities: dev.capabilities || {},
      requireRebootConfirmation: dev.requireRebootConfirmation !== false
    };
  }

  async sendCommandToActiveRelay(command, timeoutMs = RELAY_COMMAND_TIMEOUT_MS) {
    const meta = await this.loadMeta();
    const relays = await this.loadRelays();
    const active = this.getActiveRelayRecord(meta, relays);
    if (!active) {
      return { ok: false, errorCode: 'deviceOffline', message: 'No dedicated Home Relay Hub is configured.' };
    }
    const ws = this.sockets.get(active.deviceId);
    if (!ws) {
      return { ok: false, errorCode: 'deviceOffline', message: `Active relay "${active.deviceName}" is currently offline.` };
    }

    const commandId = command.commandId || `cmd_${randomToken(8)}`;
    const envelope = {
      type: 'COMMAND',
      command: { ...command, commandId },
      timestampMs: Date.now()
    };

    return new Promise((resolve) => {
      const timer = setTimeout(() => {
        this.pendingCommands.delete(commandId);
        resolve({
          ok: false,
          commandId,
          errorCode: 'transientError',
          message: 'Active Home Relay Hub timed out while talking to the router.'
        });
      }, timeoutMs);

      this.pendingCommands.set(commandId, {
        resolve: (res) => {
          clearTimeout(timer);
          resolve(res);
        },
        timer
      });

      try {
        ws.send(JSON.stringify(envelope));
      } catch (err) {
        clearTimeout(timer);
        this.pendingCommands.delete(commandId);
        this.sockets.delete(active.deviceId);
        resolve({
          ok: false,
          commandId,
          errorCode: 'deviceOffline',
          message: `Relay WebSocket closed: ${err?.message || 'disconnected'}`
        });
      }
    });
  }

  async attachRelaySocket(device, ws) {
    const existing = this.sockets.get(device.deviceId);
    if (existing && existing !== ws) {
      try { existing.close(1000, 'Replaced by newer connection'); } catch {}
    }
    this.sockets.set(device.deviceId, ws);

    const meta = await this.loadMeta();
    const relays = await this.loadRelays();
    if (relays[device.deviceId]) {
      relays[device.deviceId].lastSeenMs = Date.now();
      await this.saveRelays(relays);
    }

    ws.accept();
    ws.send(JSON.stringify({
      type: 'HELLO_ACK',
      isActivePrimary: meta?.activeRelayId === device.deviceId,
      timestampMs: Date.now()
    }));

    ws.addEventListener('message', async (event) => {
      try {
        const msg = JSON.parse(typeof event.data === 'string' ? event.data : '');
        if (!msg || !msg.type) return;

        if (msg.type === 'PING') {
          const currentRelays = await this.loadRelays();
          if (currentRelays[device.deviceId]) {
            currentRelays[device.deviceId].lastSeenMs = Date.now();
            if (msg.device) {
              Object.assign(currentRelays[device.deviceId], {
                batteryPercent: msg.device.batteryPercent ?? currentRelays[device.deviceId].batteryPercent,
                isCharging: msg.device.isCharging ?? currentRelays[device.deviceId].isCharging,
                batteryTempC: msg.device.batteryTempC ?? currentRelays[device.deviceId].batteryTempC
              });
            }
            await this.saveRelays(currentRelays);
          }
          ws.send(JSON.stringify({ type: 'PONG', timestampMs: Date.now() }));
          return;
        }

        if (msg.type === 'HELLO' || msg.type === 'STATE_PUSH') {
          const currentRelays = await this.loadRelays();
          const currentMeta = await this.loadMeta();
          const rec = currentRelays[device.deviceId];
          if (rec) {
            rec.lastSeenMs = Date.now();
            if (msg.device) {
              rec.deviceName = msg.device.deviceName || rec.deviceName;
              rec.model = msg.device.model || rec.model;
              rec.manufacturer = msg.device.manufacturer || rec.manufacturer;
              rec.androidVersion = msg.device.androidVersion || rec.androidVersion;
              rec.role = msg.device.role || rec.role;
              rec.batteryPercent = msg.device.batteryPercent ?? rec.batteryPercent;
              rec.isCharging = msg.device.isCharging ?? rec.isCharging;
              rec.batteryTempC = msg.device.batteryTempC ?? rec.batteryTempC;
              rec.routerModel = msg.device.routerModel || rec.routerModel;
              rec.driverType = msg.device.driverType || rec.driverType;
              rec.requireRebootConfirmation = msg.device.requireRebootConfirmation !== false;
              if (msg.device.capabilities) rec.capabilities = msg.device.capabilities;
            }
            await this.saveRelays(currentRelays);
          }
          if (msg.state && (!currentMeta?.activeRelayId || currentMeta.activeRelayId === device.deviceId)) {
            await this.saveLastState({ ...msg.state, online: true, updatedAtMs: Date.now() });
          }
          return;
        }

        if (msg.type === 'COMMAND_RESULT' && msg.result?.commandId) {
          const pending = this.pendingCommands.get(msg.result.commandId);
          if (msg.result.state) {
            await this.saveLastState({ ...msg.result.state, updatedAtMs: Date.now() });
          }
          if (msg.result.capabilities) {
            const currentRelays = await this.loadRelays();
            if (currentRelays[device.deviceId]) {
              currentRelays[device.deviceId].capabilities = msg.result.capabilities;
              await this.saveRelays(currentRelays);
            }
          }
          if (pending) {
            this.pendingCommands.delete(msg.result.commandId);
            pending.resolve(msg.result);
          }
        }
      } catch {
        // Ignore malformed frame
      }
    });

    const cleanup = () => {
      if (this.sockets.get(device.deviceId) === ws) {
        this.sockets.delete(device.deviceId);
      }
    };
    ws.addEventListener('close', cleanup);
    ws.addEventListener('error', cleanup);
  }

  async issueAuthCode(homeId, clientId, redirectUri, provider = 'generic') {
    const code = `${TOKEN_PREFIX_CODE}${homeId}.${randomToken(20)}`;
    const codeHash = await sha256Hex(code);
    await this.state.storage.put(`code:${codeHash}`, {
      homeId,
      clientId,
      redirectUri,
      provider,
      expiresAtMs: Date.now() + AUTH_CODE_TTL_MS
    });
    return code;
  }

  async issueTokenPair(homeId, clientId, provider = 'generic') {
    const accessToken = `${TOKEN_PREFIX_ACCESS}${homeId}.${randomToken(24)}`;
    const refreshToken = `${TOKEN_PREFIX_REFRESH}${homeId}.${randomToken(28)}`;
    const accessHash = await sha256Hex(accessToken);
    const refreshHash = await sha256Hex(refreshToken);

    await this.state.storage.put(`access:${accessHash}`, {
      homeId,
      clientId,
      provider,
      expiresAtMs: Date.now() + ACCESS_TOKEN_TTL_SEC * 1000
    });
    await this.state.storage.put(`refresh:${refreshHash}`, {
      homeId,
      clientId,
      provider,
      createdAtMs: Date.now()
    });

    const meta = await this.loadMeta();
    if (meta) {
      if (provider === 'google' || clientId.toLowerCase().includes('google')) meta.googleLinked = true;
      if (provider === 'alexa' || clientId.toLowerCase().includes('alexa') || clientId.toLowerCase().includes('amazon')) meta.alexaLinked = true;
      await this.saveMeta(meta);
    }

    return {
      token_type: 'Bearer',
      access_token: accessToken,
      refresh_token: refreshToken,
      expires_in: ACCESS_TOKEN_TTL_SEC
    };
  }

  async buildGoogleSyncPayload(homeId) {
    const meta = await this.loadMeta();
    const relays = await this.loadRelays();
    const active = this.getActiveRelayRecord(meta, relays);
    const caps = active?.capabilities || {};
    const routerModel = active?.routerModel || 'Home Router';

    const traits = ['action.devices.traits.NetworkControl'];
    if (caps.canReboot) traits.push('action.devices.traits.Reboot');
    if (caps.canToggleMainWifi) traits.push('action.devices.traits.OnOff');

    const networkProfiles = [];
    if (caps.canToggleFamilyShield) networkProfiles.push('Family Shield');
    if (caps.canApplySmartModes) {
      networkProfiles.push('Game Mode', 'Streaming Mode', 'Downloading Mode', 'Browsing Mode');
    }

    const attributes = {
      supportsEnablingGuestNetwork: Boolean(caps.canManageGuestWifi),
      supportsDisablingGuestNetwork: Boolean(caps.canManageGuestWifi),
      supportsGettingGuestNetworkPassword: false,
      supportsNetworkDownloadSpeedTest: Boolean(caps.canRunSpeedTest),
      supportsNetworkUploadSpeedTest: Boolean(caps.canRunSpeedTest),
      supportsEnablingNetworkProfile: networkProfiles.length > 0,
      supportsDisablingNetworkProfile: networkProfiles.length > 0,
      networkProfiles
    };

    const devices = [
      {
        id: 'main-router',
        type: 'action.devices.types.ROUTER',
        traits,
        name: {
          defaultNames: [routerModel],
          name: 'Home Router',
          nicknames: ['Router', 'Wi-Fi Router', routerModel]
        },
        willReportState: false,
        roomHint: 'Network',
        attributes,
        deviceInfo: {
          manufacturer: 'Router Control',
          model: routerModel,
          hwVersion: active?.driverType || 'GENERIC',
          swVersion: '2.0.0'
        }
      }
    ];

    if (caps.canManageGuestWifi) {
      devices.push({
        id: 'guest-wifi',
        type: 'action.devices.types.SWITCH',
        traits: ['action.devices.traits.OnOff'],
        name: {
          defaultNames: ['Guest Wi-Fi'],
          name: 'Guest Wi-Fi',
          nicknames: ['Guest WiFi', 'Guest Network']
        },
        willReportState: false,
        roomHint: 'Network',
        deviceInfo: {
          manufacturer: 'Router Control',
          model: routerModel,
          hwVersion: active?.driverType || 'GENERIC',
          swVersion: '2.0.0'
        }
      });
    }

    if (caps.canReboot) {
      devices.push({
        id: 'router-reboot',
        type: 'action.devices.types.SWITCH',
        traits: ['action.devices.traits.OnOff'],
        name: {
          defaultNames: ['Restart Router'],
          name: 'Restart Router',
          nicknames: ['Reboot Router', 'Router Restart', 'Restart Wi-Fi']
        },
        willReportState: false,
        roomHint: 'Network',
        deviceInfo: {
          manufacturer: 'Router Control',
          model: routerModel,
          hwVersion: active?.driverType || 'GENERIC',
          swVersion: '2.0.0'
        }
      });
    }

    return {
      agentUserId: homeId,
      devices
    };
  }

  buildGoogleVirtualSwitchState(deviceId, liveState, isOnline) {
    if (!isOnline) {
      return { status: 'OFFLINE', online: false };
    }
    if (deviceId === 'guest-wifi') {
      return {
        status: 'SUCCESS',
        online: true,
        on: Boolean(liveState.guestWifiEnabled)
      };
    }
    if (deviceId === 'router-reboot') {
      return {
        status: 'SUCCESS',
        online: true,
        on: false
      };
    }
    return null;
  }

  buildGoogleDeviceState(liveState, caps, isOnline) {
    if (!isOnline) {
      return { status: 'OFFLINE', online: false };
    }
    const stateObj = {
      status: 'SUCCESS',
      online: true,
      networkEnabled: Boolean(liveState.mainWifiEnabled),
      networkSettings: { ssid: liveState.mainSsid || 'Home Wi-Fi' },
      guestNetworkEnabled: Boolean(liveState.guestWifiEnabled),
      guestNetworkSettings: { ssid: liveState.guestSsid || 'Guest Wi-Fi' },
      numConnectedDevices: Number(liveState.connectedDevicesCount || 0)
    };
    if (caps?.canToggleMainWifi) {
      stateObj.on = Boolean(liveState.mainWifiEnabled);
    }
    const profileState = {};
    if (caps?.canToggleFamilyShield) {
      profileState['Family Shield'] = { enabled: Boolean(liveState.familyShieldEnabled) };
    }
    if (caps?.canApplySmartModes) {
      const mode = String(liveState.activeMode || 'NORMAL').toUpperCase();
      profileState['Game Mode'] = { enabled: mode === 'GAME' };
      profileState['Streaming Mode'] = { enabled: mode === 'STREAMING' };
      profileState['Downloading Mode'] = { enabled: mode === 'DOWNLOADING' };
      profileState['Browsing Mode'] = { enabled: mode === 'BROWSING' };
    }
    if (Object.keys(profileState).length > 0) {
      stateObj.networkProfileState = profileState;
    }
    if (liveState.lastDownloadMbps > 0) {
      stateObj.lastNetworkDownloadSpeedTest = {
        downloadSpeedMbps: Number(liveState.lastDownloadMbps),
        unixTimestampSec: Math.floor((liveState.updatedAtMs || Date.now()) / 1000),
        status: 'SUCCESS'
      };
    }
    if (liveState.lastUploadMbps > 0) {
      stateObj.lastNetworkUploadSpeedTest = {
        uploadSpeedMbps: Number(liveState.lastUploadMbps),
        unixTimestampSec: Math.floor((liveState.updatedAtMs || Date.now()) / 1000),
        status: 'SUCCESS'
      };
    }
    return stateObj;
  }

  async handleGoogleFulfillment(request) {
    const token = parseBearerHeader(request);
    const auth = await this.verifyAccessToken(token);
    if (!auth) return jsonResponse({ error: 'unauthorized' }, 401);

    const body = await request.json();
    const requestId = body.requestId || randomToken(8);
    const input = body.inputs?.[0];
    const intent = input?.intent;

    const meta = await this.loadMeta();
    if (meta && !meta.googleLinked) {
      meta.googleLinked = true;
      await this.saveMeta(meta);
    }

    if (intent === 'action.devices.SYNC') {
      // Best-effort refresh capabilities from Active Relay if online
      await this.sendCommandToActiveRelay({ action: 'SYNC', source: 'google_home' }, 3500);
      return jsonResponse({ requestId, payload: await this.buildGoogleSyncPayload(auth.homeId) });
    }

    if (intent === 'action.devices.QUERY') {
      const relays = await this.loadRelays();
      const active = this.getActiveRelayRecord(meta, relays);
      const isOnline = Boolean(active && this.sockets.has(active.deviceId));
      let liveState = await this.loadLastState();
      if (isOnline) {
        const q = await this.sendCommandToActiveRelay({ action: 'QUERY', source: 'google_home' }, 4500);
        if (q.ok && q.state) liveState = q.state;
      }
      const devices = {};
      for (const d of (input.payload?.devices || [{ id: 'main-router' }])) {
        const virtualState = this.buildGoogleVirtualSwitchState(d.id, liveState, isOnline);
        devices[d.id] = virtualState || this.buildGoogleDeviceState(liveState, active?.capabilities, isOnline);
      }
      return jsonResponse({ requestId, payload: { devices } });
    }

    if (intent === 'action.devices.EXECUTE') {
      const relays = await this.loadRelays();
      const active = this.getActiveRelayRecord(meta, relays);
      const caps = active?.capabilities || {};
      const results = [];

      for (const cmd of (input.payload?.commands || [])) {
        const exec = cmd.execution?.[0];
        if (!exec) continue;

        const targetIds = (cmd.devices || []).map((d) => d.id);
        if (!active || !this.sockets.has(active.deviceId)) {
          results.push({ ids: targetIds, status: 'OFFLINE', errorCode: 'deviceOffline' });
          continue;
        }

        const commandName = exec.command;
        const params = exec.params || {};
        const challenge = exec.challenge || {};

        for (const id of targetIds) {
          const ids = [id];
          if (id === 'guest-wifi') {
            if (commandName !== 'action.devices.commands.OnOff') {
              results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
              continue;
            }
            if (!caps.canManageGuestWifi) {
              results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
              continue;
            }
            const res = await this.sendCommandToActiveRelay({
              action: 'SET_GUEST_WIFI',
              source: 'google_home',
              enabled: Boolean(params.on)
            });
            if (res.ok) {
              const stateSnapshot = res.state || (await this.loadLastState());
              results.push({
                ids,
                status: 'SUCCESS',
                states: { online: true, on: Boolean(stateSnapshot.guestWifiEnabled) }
              });
            } else if (res.errorCode === 'deviceOffline') {
              results.push({ ids, status: 'OFFLINE', errorCode: 'deviceOffline' });
            } else {
              results.push({ ids, status: 'ERROR', errorCode: res.errorCode || 'transientError' });
            }
            continue;
          }

          if (id === 'router-reboot') {
            if (commandName !== 'action.devices.commands.OnOff') {
              results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
              continue;
            }
            if (!caps.canReboot) {
              results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
              continue;
            }
            if (!params.on) {
              results.push({ ids, status: 'SUCCESS', states: { online: true, on: false } });
              continue;
            }
            const res = await this.sendCommandToActiveRelay({
              action: 'REBOOT',
              source: 'google_home',
              confirmed: true,
              pin: challenge.pin || null
            });
            if (res.ok) {
              results.push({ ids, status: 'SUCCESS', states: { online: true, on: false } });
            } else if (res.errorCode === 'deviceOffline') {
              results.push({ ids, status: 'OFFLINE', errorCode: 'deviceOffline' });
            } else if (res.errorCode === 'pinIncorrect') {
              results.push({ ids, status: 'ERROR', errorCode: 'challengeNeeded', challengeNeeded: { type: 'challengeFailedPinNeeded' } });
            } else {
              results.push({ ids, status: 'ERROR', errorCode: res.errorCode || 'transientError' });
            }
            continue;
          }

          let relayCmd = null;
          if (commandName === 'action.devices.commands.Reboot') {
            if (!caps.canReboot) {
              results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
              continue;
            }
            if (active.requireRebootConfirmation && !challenge.ack && !challenge.pin) {
              results.push({
                ids,
                status: 'ERROR',
                errorCode: 'challengeNeeded',
                challengeNeeded: { type: 'ackNeeded' }
              });
              continue;
            }
            relayCmd = {
              action: 'REBOOT',
              source: 'google_home',
              confirmed: Boolean(challenge.ack),
              pin: challenge.pin || null
            };
          } else if (commandName === 'action.devices.commands.EnableDisableGuestNetwork') {
            if (!caps.canManageGuestWifi) {
              results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
              continue;
            }
            relayCmd = { action: 'SET_GUEST_WIFI', source: 'google_home', enabled: Boolean(params.enable) };
          } else if (commandName === 'action.devices.commands.EnableDisableNetworkProfile') {
            const profileName = String(params.profile || '').toLowerCase();
            if (profileName.includes('family') || profileName.includes('shield')) {
              if (!caps.canToggleFamilyShield) {
                results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
                continue;
              }
              relayCmd = { action: 'SET_FAMILY_SHIELD', source: 'google_home', enabled: Boolean(params.enable) };
            } else if (caps.canApplySmartModes) {
              const modeMap = {
                'game mode': 'GAME',
                'streaming mode': 'STREAMING',
                'downloading mode': 'DOWNLOADING',
                'browsing mode': 'BROWSING'
              };
              const targetMode = params.enable ? (modeMap[profileName] || 'NORMAL') : 'NORMAL';
              relayCmd = { action: 'SET_SMART_MODE', source: 'google_home', mode: targetMode, enabled: Boolean(params.enable) };
            } else {
              results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
              continue;
            }
          } else if (commandName === 'action.devices.commands.TestNetworkSpeed') {
            relayCmd = { action: 'RUN_SPEED_TEST', source: 'google_home' };
          } else if (commandName === 'action.devices.commands.OnOff') {
            if (!caps.canToggleMainWifi) {
              results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
              continue;
            }
            relayCmd = { action: 'SET_MAIN_WIFI', source: 'google_home', enabled: Boolean(params.on) };
          } else {
            results.push({ ids, status: 'ERROR', errorCode: 'functionNotSupported' });
            continue;
          }

          const res = await this.sendCommandToActiveRelay(relayCmd);
          if (res.ok) {
            const stateSnapshot = res.state || (await this.loadLastState());
            const states = this.buildGoogleDeviceState(stateSnapshot, caps, true);
            delete states.status;
            results.push({ ids, status: 'SUCCESS', states });
          } else if (res.errorCode === 'deviceOffline') {
            results.push({ ids, status: 'OFFLINE', errorCode: 'deviceOffline' });
          } else if (res.errorCode === 'pinIncorrect') {
            results.push({ ids, status: 'ERROR', errorCode: 'challengeNeeded', challengeNeeded: { type: 'challengeFailedPinNeeded' } });
          } else {
            results.push({ ids, status: 'ERROR', errorCode: res.errorCode || 'transientError' });
          }
        }
      }

      return jsonResponse({ requestId, payload: { commands: results } });
    }

    if (intent === 'action.devices.DISCONNECT') {
      if (meta) {
        meta.googleLinked = false;
        await this.saveMeta(meta);
      }
      return jsonResponse({});
    }

    return jsonResponse({ requestId, payload: { errorCode: 'notSupported' } }, 400);
  }

  buildAlexaDiscoveryEndpoints(active) {
    const caps = active?.capabilities || {};
    const routerModel = active?.routerModel || 'Home Router';

    const capabilities = [
      { type: 'AlexaInterface', interface: 'Alexa', version: '3' },
      {
        type: 'AlexaInterface',
        interface: 'Alexa.EndpointHealth',
        version: '3.1',
        properties: { supported: [{ name: 'connectivity' }], proactivelyReported: false, retrievable: true }
      }
    ];

    if (caps.canManageGuestWifi) {
      capabilities.push({
        type: 'AlexaInterface',
        interface: 'Alexa.ToggleController',
        instance: 'Router.GuestWifi',
        version: '3',
        properties: { supported: [{ name: 'toggleState' }], proactivelyReported: false, retrievable: true },
        capabilityResources: {
          friendlyNames: [
            { '@type': 'text', value: { text: 'Guest Wi-Fi', locale: 'en-US' } },
            { '@type': 'text', value: { text: 'Guest Network', locale: 'en-US' } }
          ]
        }
      });
    }

    if (caps.canToggleFamilyShield) {
      capabilities.push({
        type: 'AlexaInterface',
        interface: 'Alexa.ToggleController',
        instance: 'Router.FamilyShield',
        version: '3',
        properties: { supported: [{ name: 'toggleState' }], proactivelyReported: false, retrievable: true },
        capabilityResources: {
          friendlyNames: [
            { '@type': 'text', value: { text: 'Family Shield', locale: 'en-US' } },
            { '@type': 'text', value: { text: 'Parental Filter', locale: 'en-US' } }
          ]
        }
      });
    }

    if (caps.canToggleMainWifi) {
      capabilities.push({
        type: 'AlexaInterface',
        interface: 'Alexa.ToggleController',
        instance: 'Router.MainWifi',
        version: '3',
        properties: { supported: [{ name: 'toggleState' }], proactivelyReported: false, retrievable: true },
        capabilityResources: {
          friendlyNames: [
            { '@type': 'text', value: { text: 'Home Wi-Fi', locale: 'en-US' } }
          ]
        }
      });
    }

    if (caps.canApplySmartModes) {
      capabilities.push({
        type: 'AlexaInterface',
        interface: 'Alexa.ModeController',
        instance: 'Router.SmartMode',
        version: '3',
        properties: { supported: [{ name: 'mode' }], proactivelyReported: false, retrievable: true },
        capabilityResources: {
          friendlyNames: [{ '@type': 'text', value: { text: 'Network Mode', locale: 'en-US' } }]
        },
        configuration: {
          ordered: false,
          supportedModes: ['NORMAL', 'GAME', 'STREAMING', 'DOWNLOADING', 'BROWSING'].map((m) => ({
            value: `SmartMode.${m}`,
            modeResources: {
              friendlyNames: [{ '@type': 'text', value: { text: m.toLowerCase(), locale: 'en-US' } }]
            }
          }))
        }
      });
    }

    const endpoints = [
      {
        endpointId: 'main-router',
        manufacturerName: 'Router Control',
        friendlyName: 'Home Router',
        description: `${routerModel} managed via Router Control Home Relay`,
        displayCategories: ['ROUTER'],
        capabilities
      }
    ];

    if (caps.canReboot) {
      endpoints.push({
        endpointId: 'router-reboot',
        manufacturerName: 'Router Control',
        friendlyName: 'Router Restart',
        description: `Restart ${routerModel}`,
        displayCategories: ['SCENE_TRIGGER'],
        capabilities: [
          { type: 'AlexaInterface', interface: 'Alexa', version: '3' },
          {
            type: 'AlexaInterface',
            interface: 'Alexa.SceneController',
            version: '3',
            supportsDeactivation: false
          }
        ]
      });
    }

    return endpoints;
  }

  async handleAlexaFulfillment(request) {
    const body = await request.json();
    const directive = body.directive;
    if (!directive?.header) return jsonResponse({ error: 'invalid_directive' }, 400);

    const ns = directive.header.namespace;
    const name = directive.header.name;
    const correlationToken = directive.header.correlationToken;
    const token =
      directive.endpoint?.scope?.token ||
      directive.payload?.scope?.token ||
      directive.payload?.grantee?.token ||
      parseBearerHeader(request);

    const auth = await this.verifyAccessToken(token);
    if (!auth) {
      return jsonResponse({
        event: {
          header: {
            namespace: 'Alexa',
            name: 'ErrorResponse',
            messageId: randomToken(12),
            payloadVersion: '3'
          },
          payload: { type: 'INVALID_AUTHORIZATION_CREDENTIAL', message: 'Invalid or expired access token.' }
        }
      }, 401);
    }

    const meta = await this.loadMeta();
    if (meta && !meta.alexaLinked) {
      meta.alexaLinked = true;
      await this.saveMeta(meta);
    }

    if (ns === 'Alexa.Authorization' && name === 'AcceptGrant') {
      return jsonResponse({
        event: {
          header: {
            namespace: 'Alexa.Authorization',
            name: 'AcceptGrant.Response',
            messageId: randomToken(12),
            payloadVersion: '3'
          },
          payload: {}
        }
      });
    }

    const relays = await this.loadRelays();
    const active = this.getActiveRelayRecord(meta, relays);
    const caps = active?.capabilities || {};
    const nowIso = new Date().toISOString();

    if (ns === 'Alexa.Discovery' && name === 'Discover') {
      await this.sendCommandToActiveRelay({ action: 'SYNC', source: 'alexa' }, 3500);
      const freshRelays = await this.loadRelays();
      const freshActive = this.getActiveRelayRecord(meta, freshRelays);
      return jsonResponse({
        event: {
          header: {
            namespace: 'Alexa.Discovery',
            name: 'Discover.Response',
            messageId: randomToken(12),
            payloadVersion: '3'
          },
          payload: { endpoints: this.buildAlexaDiscoveryEndpoints(freshActive) }
        }
      });
    }

    const endpointId = directive.endpoint?.endpointId || 'main-router';
    const isOnline = Boolean(active && this.sockets.has(active.deviceId));

    if (ns === 'Alexa' && name === 'ReportState') {
      let liveState = await this.loadLastState();
      if (isOnline) {
        const q = await this.sendCommandToActiveRelay({ action: 'QUERY', source: 'alexa' }, 4500);
        if (q.ok && q.state) liveState = q.state;
      }
      const properties = [
        {
          namespace: 'Alexa.EndpointHealth',
          name: 'connectivity',
          value: { value: isOnline ? 'OK' : 'UNREACHABLE' },
          timeOfSample: nowIso,
          uncertaintyInMilliseconds: 500
        }
      ];
      if (caps.canManageGuestWifi) {
        properties.push({
          namespace: 'Alexa.ToggleController',
          instance: 'Router.GuestWifi',
          name: 'toggleState',
          value: liveState.guestWifiEnabled ? 'ON' : 'OFF',
          timeOfSample: nowIso,
          uncertaintyInMilliseconds: 500
        });
      }
      if (caps.canToggleFamilyShield) {
        properties.push({
          namespace: 'Alexa.ToggleController',
          instance: 'Router.FamilyShield',
          name: 'toggleState',
          value: liveState.familyShieldEnabled ? 'ON' : 'OFF',
          timeOfSample: nowIso,
          uncertaintyInMilliseconds: 500
        });
      }
      if (caps.canToggleMainWifi) {
        properties.push({
          namespace: 'Alexa.ToggleController',
          instance: 'Router.MainWifi',
          name: 'toggleState',
          value: liveState.mainWifiEnabled ? 'ON' : 'OFF',
          timeOfSample: nowIso,
          uncertaintyInMilliseconds: 500
        });
      }
      if (caps.canApplySmartModes) {
        properties.push({
          namespace: 'Alexa.ModeController',
          instance: 'Router.SmartMode',
          name: 'mode',
          value: `SmartMode.${String(liveState.activeMode || 'NORMAL').toUpperCase()}`,
          timeOfSample: nowIso,
          uncertaintyInMilliseconds: 500
        });
      }
      return jsonResponse({
        event: {
          header: {
            namespace: 'Alexa',
            name: 'StateReport',
            messageId: randomToken(12),
            correlationToken,
            payloadVersion: '3'
          },
          endpoint: { endpointId },
          payload: {}
        },
        context: { properties }
      });
    }

    if (!isOnline) {
      return jsonResponse({
        event: {
          header: {
            namespace: 'Alexa',
            name: 'ErrorResponse',
            messageId: randomToken(12),
            correlationToken,
            payloadVersion: '3'
          },
          endpoint: { endpointId },
          payload: { type: 'ENDPOINT_UNREACHABLE', message: 'Active Home Relay Hub is offline.' }
        }
      });
    }

    if (ns === 'Alexa.ToggleController') {
      const instance = directive.header.instance;
      const turnOn = name === 'TurnOn';
      const actionMap = {
        'Router.GuestWifi': 'SET_GUEST_WIFI',
        'Router.FamilyShield': 'SET_FAMILY_SHIELD',
        'Router.MainWifi': 'SET_MAIN_WIFI'
      };
      const action = actionMap[instance];
      if (!action) {
        return jsonResponse({
          event: {
            header: { namespace: 'Alexa', name: 'ErrorResponse', messageId: randomToken(12), correlationToken, payloadVersion: '3' },
            endpoint: { endpointId },
            payload: { type: 'INVALID_DIRECTIVE', message: `Unsupported toggle instance: ${instance}` }
          }
        });
      }
      const res = await this.sendCommandToActiveRelay({ action, source: 'alexa', enabled: turnOn });
      if (!res.ok) {
        return jsonResponse({
          event: {
            header: { namespace: 'Alexa', name: 'ErrorResponse', messageId: randomToken(12), correlationToken, payloadVersion: '3' },
            endpoint: { endpointId },
            payload: {
              type: res.errorCode === 'deviceOffline' ? 'ENDPOINT_UNREACHABLE' : 'INTERNAL_ERROR',
              message: res.message || 'Router command failed'
            }
          }
        });
      }
      return jsonResponse({
        event: {
          header: { namespace: 'Alexa', name: 'Response', messageId: randomToken(12), correlationToken, payloadVersion: '3' },
          endpoint: { endpointId },
          payload: {}
        },
        context: {
          properties: [
            {
              namespace: 'Alexa.ToggleController',
              instance,
              name: 'toggleState',
              value: turnOn ? 'ON' : 'OFF',
              timeOfSample: nowIso,
              uncertaintyInMilliseconds: 500
            }
          ]
        }
      });
    }

    if (ns === 'Alexa.ModeController' && name === 'SetMode') {
      const rawMode = String(directive.payload?.mode || 'SmartMode.NORMAL');
      const mode = rawMode.replace(/^SmartMode\./i, '').toUpperCase();
      const res = await this.sendCommandToActiveRelay({ action: 'SET_SMART_MODE', source: 'alexa', mode, enabled: mode !== 'NORMAL' });
      if (!res.ok) {
        return jsonResponse({
          event: {
            header: { namespace: 'Alexa', name: 'ErrorResponse', messageId: randomToken(12), correlationToken, payloadVersion: '3' },
            endpoint: { endpointId },
            payload: { type: 'INTERNAL_ERROR', message: res.message || 'Mode change failed' }
          }
        });
      }
      return jsonResponse({
        event: {
          header: { namespace: 'Alexa', name: 'Response', messageId: randomToken(12), correlationToken, payloadVersion: '3' },
          endpoint: { endpointId },
          payload: {}
        },
        context: {
          properties: [
            {
              namespace: 'Alexa.ModeController',
              instance: 'Router.SmartMode',
              name: 'mode',
              value: `SmartMode.${mode}`,
              timeOfSample: nowIso,
              uncertaintyInMilliseconds: 500
            }
          ]
        }
      });
    }

    if (ns === 'Alexa.SceneController' && name === 'Activate' && endpointId === 'router-reboot') {
      const res = await this.sendCommandToActiveRelay({ action: 'REBOOT', source: 'alexa', confirmed: true });
      if (!res.ok) {
        return jsonResponse({
          event: {
            header: { namespace: 'Alexa', name: 'ErrorResponse', messageId: randomToken(12), correlationToken, payloadVersion: '3' },
            endpoint: { endpointId },
            payload: { type: 'INTERNAL_ERROR', message: res.message || 'Reboot failed' }
          }
        });
      }
      return jsonResponse({
        event: {
          header: { namespace: 'Alexa.SceneController', name: 'ActivationStarted', messageId: randomToken(12), correlationToken, payloadVersion: '3' },
          endpoint: { endpointId },
          payload: { cause: { type: 'VOICE_INTERACTION' }, timestamp: nowIso }
        }
      });
    }

    return jsonResponse({
      event: {
        header: { namespace: 'Alexa', name: 'ErrorResponse', messageId: randomToken(12), correlationToken, payloadVersion: '3' },
        endpoint: { endpointId },
        payload: { type: 'INVALID_DIRECTIVE', message: `Unsupported directive ${ns}/${name}` }
      }
    });
  }

  async fetch(request) {
    const url = new URL(request.url);
    const path = url.pathname;

    // 1. Bootstrap a new Home + first device
    if (request.method === 'POST' && path === '/internal/bootstrap') {
      const body = await request.json();
      const homeId = body.homeId;
      const existing = await this.loadMeta();
      if (existing) return jsonResponse({ error: 'home_already_exists' }, 409);

      const deviceId = body.deviceId || `dev_${randomToken(8)}`;
      const role = body.role === 'HOME_RELAY_HUB' ? 'HOME_RELAY_HUB' : 'CONTROLLER';
      const deviceToken = `rcdt_${homeId}.${randomToken(24)}`;
      const pairingToken = randomShortCode(8);

      const meta = {
        homeId,
        createdAtMs: Date.now(),
        activeRelayId: role === 'HOME_RELAY_HUB' ? deviceId : null,
        googleLinked: false,
        alexaLinked: false,
        pairingTokenHash: await sha256Hex(pairingToken),
        pairingExpiresAtMs: Date.now() + PAIRING_TTL_MS
      };
      const relays = {
        [deviceId]: {
          deviceId,
          deviceName: body.deviceName || 'Router Control Device',
          model: body.model || '',
          manufacturer: body.manufacturer || '',
          androidVersion: body.androidVersion || '',
          role,
          tokenHash: await sha256Hex(deviceToken),
          lastSeenMs: Date.now(),
          routerModel: body.routerModel || '',
          driverType: body.driverType || 'GENERIC',
          capabilities: body.capabilities || {},
          requireRebootConfirmation: body.requireRebootConfirmation !== false
        }
      };
      await this.saveMeta(meta);
      await this.saveRelays(relays);
      return jsonResponse({
        homeId,
        deviceId,
        deviceToken,
        pairingToken,
        pairingExpiresAtMs: meta.pairingExpiresAtMs,
        activeRelayId: meta.activeRelayId
      }, 201);
    }

    // 2. Pair a second device (e.g., Primary Phone scanning Redmi Note 7's QR code)
    if (request.method === 'POST' && path === '/internal/pair') {
      const meta = await this.loadMeta();
      if (!meta) return jsonResponse({ error: 'home_not_found' }, 404);
      const body = await request.json();
      const tokenHash = await sha256Hex(String(body.pairingToken || '').trim().toUpperCase());
      if (!meta.pairingTokenHash || tokenHash !== meta.pairingTokenHash || Date.now() > (meta.pairingExpiresAtMs || 0)) {
        return jsonResponse({ error: 'invalid_or_expired_pairing_token' }, 401);
      }

      const relays = await this.loadRelays();
      const deviceId = body.deviceId || `dev_${randomToken(8)}`;
      const role = body.role === 'HOME_RELAY_HUB' ? 'HOME_RELAY_HUB' : 'CONTROLLER';
      const deviceToken = `rcdt_${meta.homeId}.${randomToken(24)}`;

      relays[deviceId] = {
        deviceId,
        deviceName: body.deviceName || 'Router Control Device',
        model: body.model || '',
        manufacturer: body.manufacturer || '',
        androidVersion: body.androidVersion || '',
        role,
        tokenHash: await sha256Hex(deviceToken),
        lastSeenMs: Date.now(),
        routerModel: body.routerModel || '',
        driverType: body.driverType || 'GENERIC',
        capabilities: body.capabilities || {},
        requireRebootConfirmation: body.requireRebootConfirmation !== false
      };

      // If no Active Relay Hub is chosen yet and this device is a HOME_RELAY_HUB, select it automatically.
      if (role === 'HOME_RELAY_HUB' && !meta.activeRelayId) {
        meta.activeRelayId = deviceId;
      }
      await this.saveMeta(meta);
      await this.saveRelays(relays);

      return jsonResponse({
        homeId: meta.homeId,
        deviceId,
        deviceToken,
        activeRelayId: meta.activeRelayId,
        relays: Object.values(relays).map((r) => this.formatRelayPublic(r, meta.activeRelayId))
      });
    }

    // 3. Generate a fresh pairing token (QR code) from an authenticated device
    if (request.method === 'POST' && path === '/internal/pairing-code') {
      const caller = await this.verifyDeviceToken(parseBearerHeader(request));
      if (!caller) return jsonResponse({ error: 'unauthorized' }, 401);
      const meta = await this.loadMeta();
      const pairingToken = randomShortCode(8);
      meta.pairingTokenHash = await sha256Hex(pairingToken);
      meta.pairingExpiresAtMs = Date.now() + PAIRING_TTL_MS;
      await this.saveMeta(meta);
      return jsonResponse({ homeId: meta.homeId, pairingToken, pairingExpiresAtMs: meta.pairingExpiresAtMs });
    }

    // 4. List registered devices + Active Relay status + Voice link status
    if (request.method === 'GET' && path === '/internal/relays') {
      const caller = await this.verifyDeviceToken(parseBearerHeader(request));
      if (!caller) return jsonResponse({ error: 'unauthorized' }, 401);
      const meta = await this.loadMeta();
      const relays = await this.loadRelays();
      const lastState = await this.loadLastState();
      return jsonResponse({
        homeId: meta.homeId,
        activeRelayId: meta.activeRelayId,
        googleLinked: Boolean(meta.googleLinked),
        alexaLinked: Boolean(meta.alexaLinked),
        relays: Object.values(relays).map((r) => this.formatRelayPublic(r, meta.activeRelayId)),
        lastState
      });
    }

    // 5. Update this device's role/metadata (e.g. switching between CONTROLLER and HOME_RELAY_HUB)
    if (request.method === 'POST' && path === '/internal/relays/self') {
      const caller = await this.verifyDeviceToken(parseBearerHeader(request));
      if (!caller) return jsonResponse({ error: 'unauthorized' }, 401);
      const body = await request.json();
      const meta = await this.loadMeta();
      const relays = await this.loadRelays();
      const rec = relays[caller.deviceId];
      if (!rec) return jsonResponse({ error: 'device_not_found' }, 404);

      if (body.role === 'CONTROLLER' || body.role === 'HOME_RELAY_HUB') {
        rec.role = body.role;
        if (body.role === 'CONTROLLER') {
          // Primary phone switched to Controller -> close any relay socket and step down if active
          const ws = this.sockets.get(rec.deviceId);
          if (ws) {
            try { ws.close(1000, 'Switched to Controller'); } catch {}
            this.sockets.delete(rec.deviceId);
          }
          if (meta.activeRelayId === rec.deviceId) {
            const fallbackHub = Object.values(relays).find((r) => r.deviceId !== rec.deviceId && r.role === 'HOME_RELAY_HUB');
            meta.activeRelayId = fallbackHub ? fallbackHub.deviceId : null;
          }
        } else if (!meta.activeRelayId) {
          meta.activeRelayId = rec.deviceId;
        }
      }
      if (body.deviceName) rec.deviceName = body.deviceName;
      if (body.routerModel) rec.routerModel = body.routerModel;
      if (body.driverType) rec.driverType = body.driverType;
      if (body.capabilities) rec.capabilities = body.capabilities;
      if (typeof body.requireRebootConfirmation === 'boolean') {
        rec.requireRebootConfirmation = body.requireRebootConfirmation;
      }
      rec.lastSeenMs = Date.now();
      await this.saveMeta(meta);
      await this.saveRelays(relays);
      return jsonResponse({
        activeRelayId: meta.activeRelayId,
        relays: Object.values(relays).map((r) => this.formatRelayPublic(r, meta.activeRelayId))
      });
    }

    // 6. Pick which dedicated device is the Active Relay Hub (called by Primary Phone Controller!)
    if (request.method === 'POST' && path === '/internal/relays/active') {
      const caller = await this.verifyDeviceToken(parseBearerHeader(request));
      if (!caller) return jsonResponse({ error: 'unauthorized' }, 401);
      const body = await request.json();
      const targetId = body.deviceId;
      const meta = await this.loadMeta();
      const relays = await this.loadRelays();
      const target = relays[targetId];
      if (!target) return jsonResponse({ error: 'target_device_not_found' }, 404);
      if (target.role !== 'HOME_RELAY_HUB') {
        return jsonResponse({ error: 'target_must_be_relay_hub', message: 'Enable Home Relay Hub mode on that device first.' }, 400);
      }

      meta.activeRelayId = targetId;
      await this.saveMeta(meta);

      // Notify all connected relays of their active/standby status
      for (const [devId, ws] of this.sockets.entries()) {
        try {
          ws.send(JSON.stringify({
            type: 'ACTIVE_STATUS',
            isActivePrimary: devId === targetId,
            timestampMs: Date.now()
          }));
        } catch {}
      }

      return jsonResponse({
        activeRelayId: meta.activeRelayId,
        relays: Object.values(relays).map((r) => this.formatRelayPublic(r, meta.activeRelayId))
      });
    }

    // 7. Revoke / unlink a device
    if (request.method === 'DELETE' && path.startsWith('/internal/relays/')) {
      const caller = await this.verifyDeviceToken(parseBearerHeader(request));
      if (!caller) return jsonResponse({ error: 'unauthorized' }, 401);
      const targetId = decodeURIComponent(path.slice('/internal/relays/'.length));
      const meta = await this.loadMeta();
      const relays = await this.loadRelays();
      if (!relays[targetId]) return jsonResponse({ error: 'not_found' }, 404);

      const ws = this.sockets.get(targetId);
      if (ws) {
        try { ws.close(1000, 'Device revoked'); } catch {}
        this.sockets.delete(targetId);
      }
      delete relays[targetId];
      if (meta.activeRelayId === targetId) {
        const nextHub = Object.values(relays).find((r) => r.role === 'HOME_RELAY_HUB');
        meta.activeRelayId = nextHub ? nextHub.deviceId : null;
      }
      await this.saveMeta(meta);
      await this.saveRelays(relays);
      return jsonResponse({
        activeRelayId: meta.activeRelayId,
        relays: Object.values(relays).map((r) => this.formatRelayPublic(r, meta.activeRelayId))
      });
    }

    // 8. Controller sends a remote command through the Active Relay (no background work on Primary Phone!)
    if (request.method === 'POST' && path === '/internal/command') {
      const caller = await this.verifyDeviceToken(parseBearerHeader(request));
      if (!caller) return jsonResponse({ error: 'unauthorized' }, 401);
      const cmd = await request.json();
      const res = await this.sendCommandToActiveRelay({ ...cmd, source: 'controller' });
      return jsonResponse(res, res.ok ? 200 : 503);
    }

    // 9. Outbound WebSocket connection from the dedicated Home Relay Hub (e.g., Redmi Note 7)
    if (path === '/internal/ws') {
      const token = url.searchParams.get('token') || parseBearerHeader(request);
      const device = await this.verifyDeviceToken(token);
      if (!device) return jsonResponse({ error: 'unauthorized' }, 401);
      if (device.role !== 'HOME_RELAY_HUB') {
        return jsonResponse({ error: 'controller_cannot_open_relay_ws' }, 403);
      }
      const upgrade = request.headers.get('Upgrade');
      if (!upgrade || upgrade.toLowerCase() !== 'websocket') {
        return new Response('Expected WebSocket upgrade', { status: 426 });
      }
      const pair = new WebSocketPair();
      const [client, server] = Object.values(pair);
      await this.attachRelaySocket(device, server);
      return new Response(null, { status: 101, webSocket: client });
    }

    // 10. OAuth2: Issue auth code via Pairing Token (Web consent) or Device Token (Android App Flip / Alexa App-to-App)
    if (request.method === 'POST' && path === '/internal/oauth/issue-code') {
      const meta = await this.loadMeta();
      if (!meta) return jsonResponse({ error: 'home_not_found' }, 404);
      const body = await request.json();
      let authorized = false;

      const bearer = parseBearerHeader(request);
      if (bearer && (await this.verifyDeviceToken(bearer))) {
        authorized = true;
      } else if (body.pairingToken) {
        const hash = await sha256Hex(String(body.pairingToken).trim().toUpperCase());
        if (meta.pairingTokenHash && hash === meta.pairingTokenHash && Date.now() <= (meta.pairingExpiresAtMs || 0)) {
          authorized = true;
        }
      }
      if (!authorized) return jsonResponse({ error: 'invalid_credentials' }, 401);

      const code = await this.issueAuthCode(meta.homeId, body.clientId || '', body.redirectUri || '', body.provider || 'generic');
      return jsonResponse({ code });
    }

    // 11. OAuth2: Exchange authorization_code or refresh_token
    if (request.method === 'POST' && path === '/internal/oauth/token') {
      const body = await request.json();
      const grantType = body.grantType;
      if (grantType === 'authorization_code') {
        const codeHash = await sha256Hex(body.code || '');
        const rec = await this.state.storage.get(`code:${codeHash}`);
        if (!rec || Date.now() > rec.expiresAtMs) {
          return jsonResponse({ error: 'invalid_grant' }, 400);
        }
        if (rec.clientId && body.clientId && rec.clientId !== body.clientId) {
          return jsonResponse({ error: 'invalid_client' }, 401);
        }
        // Single-use authorization code
        await this.state.storage.delete(`code:${codeHash}`);
        const tokens = await this.issueTokenPair(rec.homeId, rec.clientId || body.clientId || '', rec.provider);
        return jsonResponse(tokens);
      }

      if (grantType === 'refresh_token') {
        const refreshHash = await sha256Hex(body.refreshToken || '');
        const rec = await this.state.storage.get(`refresh:${refreshHash}`);
        if (!rec) return jsonResponse({ error: 'invalid_grant' }, 400);
        const tokens = await this.issueTokenPair(rec.homeId, rec.clientId || body.clientId || '', rec.provider);
        return jsonResponse(tokens);
      }

      return jsonResponse({ error: 'unsupported_grant_type' }, 400);
    }

    // 12. OAuth2: Revoke token
    if (request.method === 'POST' && path === '/internal/oauth/revoke') {
      const body = await request.json();
      const token = body.token || '';
      const hash = await sha256Hex(token);
      await this.state.storage.delete(`access:${hash}`);
      await this.state.storage.delete(`refresh:${hash}`);
      return jsonResponse({ revoked: true });
    }

    // 13. Google Home Fulfillment
    if (request.method === 'POST' && path === '/internal/google/fulfillment') {
      return this.handleGoogleFulfillment(request);
    }

    // 14. Amazon Alexa Smart Home Skill v3 Fulfillment
    if (request.method === 'POST' && path === '/internal/alexa/fulfillment') {
      return this.handleAlexaFulfillment(request);
    }

    return jsonResponse({ error: 'not_found' }, 404);
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const path = url.pathname;

    if (request.method === 'GET' && (path === '/' || path === '/health')) {
      return jsonResponse({
        service: 'Router Control Cloud-to-Cloud Smart Home Bridge',
        version: '2.0.0',
        protocols: ['google-home-router-c2c', 'alexa-smart-home-v3', 'outbound-wss-relay'],
        status: 'ok'
      });
    }

    // --- Home & Multi-Relay Management API ---
    if (request.method === 'POST' && path === '/api/homes/create') {
      const allowCreation = String(env?.ALLOW_HOME_CREATION ?? 'true').trim().toLowerCase();
      if (allowCreation === 'false' || allowCreation === '0' || allowCreation === 'no') {
        return jsonResponse(
          {
            error: 'home_creation_disabled',
            message: 'New home creation is disabled on this private Cloud Bridge.'
          },
          403
        );
      }
      const body = await request.json().catch(() => ({}));
      const homeId = `h_${randomToken(8)}`;
      const stub = getHubStub(env, homeId);
      return stub.fetch('https://hub.internal/internal/bootstrap', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ ...body, homeId })
      });
    }

    const homeMatch = path.match(/^\/api\/homes\/([^/]+)(\/.*)$/);
    if (homeMatch) {
      const homeId = decodeURIComponent(homeMatch[1]);
      const subpath = homeMatch[2];
      const stub = getHubStub(env, homeId);
      const headers = new Headers(request.headers);

      if (request.method === 'POST' && subpath === '/pair') {
        return stub.fetch('https://hub.internal/internal/pair', { method: 'POST', headers, body: request.body });
      }
      if (request.method === 'POST' && subpath === '/pairing-code') {
        return stub.fetch('https://hub.internal/internal/pairing-code', { method: 'POST', headers });
      }
      if (request.method === 'GET' && subpath === '/relays') {
        return stub.fetch('https://hub.internal/internal/relays', { method: 'GET', headers });
      }
      if (request.method === 'POST' && subpath === '/relays/self') {
        return stub.fetch('https://hub.internal/internal/relays/self', { method: 'POST', headers, body: request.body });
      }
      if (request.method === 'POST' && subpath === '/relays/active') {
        return stub.fetch('https://hub.internal/internal/relays/active', { method: 'POST', headers, body: request.body });
      }
      if (request.method === 'DELETE' && subpath.startsWith('/relays/')) {
        return stub.fetch(`https://hub.internal/internal${subpath}`, { method: 'DELETE', headers });
      }
      if (request.method === 'POST' && subpath === '/command') {
        return stub.fetch('https://hub.internal/internal/command', { method: 'POST', headers, body: request.body });
      }
    }

    // --- Outbound WebSocket for Dedicated Home Relay Hub (e.g., Redmi Note 7) ---
    if (path === '/ws/relay') {
      const homeId = url.searchParams.get('homeId') || '';
      if (!homeId) return jsonResponse({ error: 'missing_home_id' }, 400);
      const stub = getHubStub(env, homeId);
      const targetUrl = new URL('https://hub.internal/internal/ws');
      targetUrl.search = url.search;
      return stub.fetch(new Request(targetUrl.toString(), request));
    }

    // --- OAuth 2.0 Authorization Endpoint (Standard Web Flow for Google Home & Alexa) ---
    if ((path === '/oauth/authorize' || path === '/auth') && request.method === 'GET') {
      const clientId = url.searchParams.get('client_id') || '';
      const redirectUri = url.searchParams.get('redirect_uri') || '';
      const state = url.searchParams.get('state') || '';
      const scope = url.searchParams.get('scope') || '';
      if (!isClientAllowed(env, clientId) || !isValidRedirectUri(redirectUri)) {
        return htmlResponse('<h1>Invalid OAuth client or redirect_uri</h1>', 400);
      }
      return htmlResponse(renderOAuthConsentPage({ clientId, redirectUri, state, scope }));
    }

    if ((path === '/oauth/authorize' || path === '/auth') && request.method === 'POST') {
      const body = await parseFormOrJsonBody(request);
      const clientId = body.client_id || '';
      const redirectUri = body.redirect_uri || '';
      const state = body.state || '';
      const scope = body.scope || '';
      if (!isClientAllowed(env, clientId) || !isValidRedirectUri(redirectUri)) {
        return htmlResponse('<h1>Invalid OAuth request</h1>', 400);
      }
      if (body.decision === 'cancel') {
        const sep = redirectUri.includes('?') ? '&' : '?';
        return Response.redirect(`${redirectUri}${sep}error=access_denied&state=${encodeURIComponent(state)}`, 302);
      }

      const homeId = String(body.home_id || '').trim();
      const pairingToken = String(body.pairing_token || '').trim().toUpperCase();
      if (!homeId || !pairingToken) {
        return htmlResponse(renderOAuthConsentPage({
          clientId, redirectUri, state, scope,
          error: 'Please enter both your Home ID and Pairing Code from the Router Control app.'
        }), 400);
      }

      const provider = redirectUri.includes('google') ? 'google' : (redirectUri.includes('amazon') || redirectUri.includes('alexa') ? 'alexa' : 'generic');
      const stub = getHubStub(env, homeId);
      const res = await stub.fetch('https://hub.internal/internal/oauth/issue-code', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ clientId, redirectUri, pairingToken, provider })
      });
      if (!res.ok) {
        return htmlResponse(renderOAuthConsentPage({
          clientId, redirectUri, state, scope,
          error: 'Invalid Home ID or expired Pairing Code. Generate a fresh code in Router Control.'
        }), 401);
      }
      const { code } = await res.json();
      const sep = redirectUri.includes('?') ? '&' : '?';
      return Response.redirect(`${redirectUri}${sep}code=${encodeURIComponent(code)}&state=${encodeURIComponent(state)}`, 302);
    }

    // --- Android App Flip & Alexa App-to-App Direct Code Issuance ---
    if (request.method === 'POST' && path === '/oauth/app-flip-code') {
      const body = await request.json().catch(() => ({}));
      const homeId = String(body.homeId || '').trim();
      if (!homeId) return jsonResponse({ error: 'missing_home_id' }, 400);
      const stub = getHubStub(env, homeId);
      return stub.fetch('https://hub.internal/internal/oauth/issue-code', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          'Authorization': request.headers.get('Authorization') || ''
        },
        body: JSON.stringify({
          clientId: body.clientId || '',
          redirectUri: body.redirectUri || '',
          provider: body.provider || 'google'
        })
      });
    }

    // --- OAuth 2.0 Token Exchange ---
    if (request.method === 'POST' && (path === '/oauth/token' || path === '/token')) {
      const body = await parseFormOrJsonBody(request);
      const { clientId } = extractOAuthClientCredentials(request, body);
      const grantType = body.grant_type || '';
      const scoped = grantType === 'authorization_code'
        ? parseScopedToken(body.code, TOKEN_PREFIX_CODE)
        : parseScopedToken(body.refresh_token, TOKEN_PREFIX_REFRESH);

      if (!scoped) return jsonResponse({ error: 'invalid_grant' }, 400);
      const stub = getHubStub(env, scoped.homeId);
      return stub.fetch('https://hub.internal/internal/oauth/token', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          grantType,
          clientId,
          code: body.code || '',
          refreshToken: body.refresh_token || ''
        })
      });
    }

    // --- OAuth 2.0 Revoke ---
    if (request.method === 'POST' && path === '/oauth/revoke') {
      const body = await parseFormOrJsonBody(request);
      const token = body.token || '';
      const scoped = parseScopedToken(token, TOKEN_PREFIX_ACCESS) || parseScopedToken(token, TOKEN_PREFIX_REFRESH);
      if (!scoped) return jsonResponse({ revoked: true });
      const stub = getHubStub(env, scoped.homeId);
      return stub.fetch('https://hub.internal/internal/oauth/revoke', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ token })
      });
    }

    // --- Google Home Cloud-to-Cloud Fulfillment ---
    if (request.method === 'POST' && (path === '/google/fulfillment' || path === '/fulfillment')) {
      const token = parseBearerHeader(request);
      const scoped = parseScopedToken(token, TOKEN_PREFIX_ACCESS);
      if (!scoped) return jsonResponse({ error: 'unauthorized' }, 401);
      const stub = getHubStub(env, scoped.homeId);
      return stub.fetch('https://hub.internal/internal/google/fulfillment', {
        method: 'POST',
        headers: request.headers,
        body: request.body
      });
    }

    // --- Amazon Alexa Smart Home Skill v3 Fulfillment ---
    if (request.method === 'POST' && path === '/alexa/fulfillment') {
      const rawBody = await request.text();
      const parsed = JSON.parse(rawBody || '{}');
      const token =
        parsed.directive?.endpoint?.scope?.token ||
        parsed.directive?.payload?.scope?.token ||
        parsed.directive?.payload?.grantee?.token ||
        parseBearerHeader(request);
      const scoped = parseScopedToken(token, TOKEN_PREFIX_ACCESS);
      if (!scoped) {
        return jsonResponse({
          event: {
            header: { namespace: 'Alexa', name: 'ErrorResponse', messageId: randomToken(12), payloadVersion: '3' },
            payload: { type: 'INVALID_AUTHORIZATION_CREDENTIAL', message: 'Invalid access token.' }
          }
        }, 401);
      }
      const stub = getHubStub(env, scoped.homeId);
      return stub.fetch('https://hub.internal/internal/alexa/fulfillment', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', 'Authorization': request.headers.get('Authorization') || '' },
        body: rawBody
      });
    }

    return jsonResponse({ error: 'not_found' }, 404);
  }
};
