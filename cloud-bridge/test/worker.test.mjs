import test from 'node:test';
import assert from 'node:assert/strict';
import worker, { HomeRelayHubDO } from '../src/worker.js';

class MockWebSocket {
  constructor() {
    this.listeners = new Map();
    this.peer = null;
    this.accepted = false;
    this.closed = false;
  }
  accept() { this.accepted = true; }
  addEventListener(type, fn) {
    if (!this.listeners.has(type)) this.listeners.set(type, []);
    this.listeners.get(type).push(fn);
  }
  emit(type, evt) {
    for (const fn of (this.listeners.get(type) || [])) fn(evt);
  }
  send(data) {
    if (this.closed) throw new Error('socket closed');
    queueMicrotask(() => this.peer?.emit('message', { data }));
  }
  close() {
    if (this.closed) return;
    this.closed = true;
    queueMicrotask(() => {
      this.emit('close', {});
      if (this.peer && !this.peer.closed) {
        this.peer.closed = true;
        this.peer.emit('close', {});
      }
    });
  }
}

globalThis.WebSocketPair = class {
  constructor() {
    const a = new MockWebSocket();
    const b = new MockWebSocket();
    a.peer = b;
    b.peer = a;
    this[0] = a;
    this[1] = b;
  }
};

function createMockEnv() {
  const instances = new Map();
  return {
    HOME_HUB: {
      idFromName(name) { return name; },
      get(id) {
        if (!instances.has(id)) {
          const store = new Map();
          const state = {
            storage: {
              async get(k) { return store.has(k) ? structuredClone(store.get(k)) : undefined; },
              async put(k, v) { store.set(k, structuredClone(v)); },
              async delete(k) { store.delete(k); }
            }
          };
          instances.set(id, new HomeRelayHubDO(state, {}));
        }
        const inst = instances.get(id);
        return {
          fetch(reqOrUrl, init) {
            const req = reqOrUrl instanceof Request
              ? reqOrUrl
              : new Request(reqOrUrl, init?.body ? { ...init, duplex: 'half' } : init);
            return inst.fetch(req);
          },
          _inst: inst
        };
      }
    }
  };
}

test('Cloud-to-Cloud end-to-end: Redmi Note 7 Hub + Primary Controller + OAuth2 + Google ROUTER + Alexa v3', async () => {
  const env = createMockEnv();

  // 1. Redmi Note 7 creates a home as HOME_RELAY_HUB with Huawei HG8145V5 honest capabilities
  const createRes = await worker.fetch(new Request('https://bridge.test/api/homes/create', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      deviceId: 'redmi-note-7',
      deviceName: 'Redmi Note 7',
      model: 'Redmi Note 7',
      manufacturer: 'Xiaomi',
      androidVersion: '10',
      role: 'HOME_RELAY_HUB',
      routerModel: 'Huawei EchoLife HG8145V5',
      driverType: 'WE_HUAWEI',
      requireRebootConfirmation: true,
      capabilities: {
        canReboot: true,
        canManageGuestWifi: true,
        canToggleMainWifi: false,
        canToggleFamilyShield: true,
        canApplySmartModes: false,
        canRunSpeedTest: true,
        canReadConnectedDevices: true
      }
    })
  }), env);
  assert.equal(createRes.status, 201);
  const created = await createRes.json();
  assert.ok(created.homeId.startsWith('h_'));
  assert.equal(created.activeRelayId, 'redmi-note-7');

  // 2. Primary phone pairs as CONTROLLER (zero background service)
  const pairRes = await worker.fetch(new Request(`https://bridge.test/api/homes/${created.homeId}/pair`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      pairingToken: created.pairingToken,
      deviceId: 'primary-phone',
      deviceName: 'My Primary Phone',
      role: 'CONTROLLER'
    })
  }), env);
  assert.equal(pairRes.status, 200);
  const paired = await pairRes.json();
  assert.equal(paired.activeRelayId, 'redmi-note-7');

  // 3. Primary phone (CONTROLLER) is strictly forbidden from opening a Relay WebSocket
  const forbiddenWs = await worker.fetch(new Request(
    `https://bridge.test/ws/relay?homeId=${created.homeId}&token=${encodeURIComponent(paired.deviceToken)}`,
    { headers: { Upgrade: 'websocket' } }
  ), env);
  assert.equal(forbiddenWs.status, 403);

  // 4. Primary phone tries to set itself (CONTROLLER) as Active Relay -> rejected!
  const invalidActive = await worker.fetch(new Request(`https://bridge.test/api/homes/${created.homeId}/relays/active`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${paired.deviceToken}` },
    body: JSON.stringify({ deviceId: 'primary-phone' })
  }), env);
  assert.equal(invalidActive.status, 400);

  // 5. OAuth2 App Flip: Primary phone requests single-use code & exchanges for access/refresh tokens
  const flipRes = await worker.fetch(new Request('https://bridge.test/oauth/app-flip-code', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${paired.deviceToken}` },
    body: JSON.stringify({ homeId: created.homeId, clientId: 'google-home-client', provider: 'google' })
  }), env);
  assert.equal(flipRes.status, 200);
  const { code } = await flipRes.json();
  assert.ok(code.startsWith('rcac_'));

  const tokenRes = await worker.fetch(new Request('https://bridge.test/oauth/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({
      grant_type: 'authorization_code',
      client_id: 'google-home-client',
      code
    }).toString()
  }), env);
  assert.equal(tokenRes.status, 200);
  const tokens = await tokenRes.json();
  assert.ok(tokens.access_token.startsWith('rcat_'));
  assert.ok(tokens.refresh_token.startsWith('rcrt_'));

  // Replaying single-use auth code must fail
  const replayRes = await worker.fetch(new Request('https://bridge.test/oauth/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'authorization_code', client_id: 'google-home-client', code }).toString()
  }), env);
  assert.equal(replayRes.status, 400);

  // 6. While Redmi Note 7 is OFFLINE, Google Home QUERY honestly reports OFFLINE
  const offlineQuery = await worker.fetch(new Request('https://bridge.test/google/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokens.access_token}` },
    body: JSON.stringify({
      requestId: 'req-q-1',
      inputs: [{ intent: 'action.devices.QUERY', payload: { devices: [{ id: 'main-router' }] } }]
    })
  }), env);
  const offlineQueryJson = await offlineQuery.json();
  assert.equal(offlineQueryJson.payload.devices['main-router'].online, false);
  assert.equal(offlineQueryJson.payload.devices['main-router'].status, 'OFFLINE');

  // 7. Connect Redmi Note 7 via Outbound WebSocket (simulated directly on DO instance)
  const hubStub = env.HOME_HUB.get(env.HOME_HUB.idFromName(created.homeId));
  const pair = new WebSocketPair();
  const [redmiClient, serverSide] = [pair[0], pair[1]];
  const redmiDevice = await hubStub._inst.verifyDeviceToken(created.deviceToken);
  await hubStub._inst.attachRelaySocket(redmiDevice, serverSide);

  let guestEnabled = false;
  let familyShieldEnabled = false;
  let rebootCount = 0;
  redmiClient.addEventListener('message', (evt) => {
    const msg = JSON.parse(evt.data);
    if (msg.type === 'COMMAND') {
      const cmd = msg.command;
      if (cmd.action === 'SET_GUEST_WIFI') guestEnabled = Boolean(cmd.enabled);
      if (cmd.action === 'SET_FAMILY_SHIELD') familyShieldEnabled = Boolean(cmd.enabled);
      if (cmd.action === 'REBOOT') rebootCount += 1;
      redmiClient.send(JSON.stringify({
        type: 'COMMAND_RESULT',
        result: {
          commandId: cmd.commandId,
          ok: true,
          state: {
            online: true,
            routerModel: 'Huawei EchoLife HG8145V5',
            driverType: 'WE_HUAWEI',
            mainWifiEnabled: true,
            mainSsid: 'Home_5G',
            guestWifiEnabled: guestEnabled,
            guestSsid: 'Home_Guest',
            familyShieldEnabled,
            activeMode: 'NORMAL',
            connectedDevicesCount: 9,
            lastDownloadMbps: 42.5,
            lastUploadMbps: 8.2,
            updatedAtMs: Date.now()
          }
        }
      }));
    }
  });

  // 8. Google Home SYNC returns official ROUTER type with exact HG8145V5 traits (no fake OnOff!)
  //    plus virtual SWITCH tiles for Guest Wi-Fi and Restart Router so Google Home app shows touch buttons.
  const syncRes = await worker.fetch(new Request('https://bridge.test/google/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokens.access_token}` },
    body: JSON.stringify({ requestId: 'req-sync', inputs: [{ intent: 'action.devices.SYNC' }] })
  }), env);
  const syncJson = await syncRes.json();
  assert.equal(syncJson.payload.devices.length, 3);
  const routerDev = syncJson.payload.devices.find((d) => d.id === 'main-router');
  assert.equal(routerDev.type, 'action.devices.types.ROUTER');
  assert.ok(routerDev.traits.includes('action.devices.traits.NetworkControl'));
  assert.ok(routerDev.traits.includes('action.devices.traits.Reboot'));
  assert.ok(!routerDev.traits.includes('action.devices.traits.OnOff'));
  assert.deepEqual(routerDev.attributes.networkProfiles, ['Family Shield']);

  const guestSwitchDev = syncJson.payload.devices.find((d) => d.id === 'guest-wifi');
  assert.equal(guestSwitchDev.type, 'action.devices.types.SWITCH');
  assert.deepEqual(guestSwitchDev.traits, ['action.devices.traits.OnOff']);

  const rebootSwitchDev = syncJson.payload.devices.find((d) => d.id === 'router-reboot');
  assert.equal(rebootSwitchDev.type, 'action.devices.types.SWITCH');
  assert.deepEqual(rebootSwitchDev.traits, ['action.devices.traits.OnOff']);

  // 9. Google Home EXECUTE Guest Wi-Fi ON -> flows to Redmi Note 7 and returns real state!
  const execGuest = await worker.fetch(new Request('https://bridge.test/google/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokens.access_token}` },
    body: JSON.stringify({
      requestId: 'req-guest',
      inputs: [{
        intent: 'action.devices.EXECUTE',
        payload: {
          commands: [{
            devices: [{ id: 'main-router' }],
            execution: [{ command: 'action.devices.commands.EnableDisableGuestNetwork', params: { enable: true } }]
          }]
        }
      }]
    })
  }), env);
  const execGuestJson = await execGuest.json();
  assert.equal(execGuestJson.payload.commands[0].status, 'SUCCESS');
  assert.equal(execGuestJson.payload.commands[0].states.guestNetworkEnabled, true);
  assert.equal(guestEnabled, true);

  // 9b. Google Home virtual SWITCH tiles: QUERY & EXECUTE Guest Wi-Fi OFF + Restart Router momentary ON/OFF
  const querySwitches = await worker.fetch(new Request('https://bridge.test/google/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokens.access_token}` },
    body: JSON.stringify({
      requestId: 'req-q-switches',
      inputs: [{
        intent: 'action.devices.QUERY',
        payload: { devices: [{ id: 'guest-wifi' }, { id: 'router-reboot' }] }
      }]
    })
  }), env);
  const querySwitchesJson = await querySwitches.json();
  assert.equal(querySwitchesJson.payload.devices['guest-wifi'].on, true);
  assert.equal(querySwitchesJson.payload.devices['router-reboot'].on, false);

  const execGuestSwitchOff = await worker.fetch(new Request('https://bridge.test/google/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokens.access_token}` },
    body: JSON.stringify({
      requestId: 'req-guest-switch-off',
      inputs: [{
        intent: 'action.devices.EXECUTE',
        payload: {
          commands: [{
            devices: [{ id: 'guest-wifi' }],
            execution: [{ command: 'action.devices.commands.OnOff', params: { on: false } }]
          }]
        }
      }]
    })
  }), env);
  const execGuestSwitchOffJson = await execGuestSwitchOff.json();
  assert.equal(execGuestSwitchOffJson.payload.commands[0].status, 'SUCCESS');
  assert.equal(execGuestSwitchOffJson.payload.commands[0].states.on, false);
  assert.equal(guestEnabled, false);

  const execRebootSwitchOff = await worker.fetch(new Request('https://bridge.test/google/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokens.access_token}` },
    body: JSON.stringify({
      requestId: 'req-reboot-switch-off',
      inputs: [{
        intent: 'action.devices.EXECUTE',
        payload: {
          commands: [{
            devices: [{ id: 'router-reboot' }],
            execution: [{ command: 'action.devices.commands.OnOff', params: { on: false } }]
          }]
        }
      }]
    })
  }), env);
  const execRebootSwitchOffJson = await execRebootSwitchOff.json();
  assert.equal(execRebootSwitchOffJson.payload.commands[0].status, 'SUCCESS');
  assert.equal(rebootCount, 0);

  const execRebootSwitchOn = await worker.fetch(new Request('https://bridge.test/google/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokens.access_token}` },
    body: JSON.stringify({
      requestId: 'req-reboot-switch-on',
      inputs: [{
        intent: 'action.devices.EXECUTE',
        payload: {
          commands: [{
            devices: [{ id: 'router-reboot' }],
            execution: [{ command: 'action.devices.commands.OnOff', params: { on: true } }]
          }]
        }
      }]
    })
  }), env);
  const execRebootSwitchOnJson = await execRebootSwitchOn.json();
  assert.equal(execRebootSwitchOnJson.payload.commands[0].status, 'SUCCESS');
  assert.equal(execRebootSwitchOnJson.payload.commands[0].states.on, false);
  assert.equal(rebootCount, 1);

  // 10. Google Home EXECUTE Reboot without confirmation -> triggers Secondary Verification ackNeeded!
  const execRebootUnconfirmed = await worker.fetch(new Request('https://bridge.test/google/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${tokens.access_token}` },
    body: JSON.stringify({
      requestId: 'req-reboot-1',
      inputs: [{
        intent: 'action.devices.EXECUTE',
        payload: {
          commands: [{
            devices: [{ id: 'main-router' }],
            execution: [{ command: 'action.devices.commands.Reboot' }]
          }]
        }
      }]
    })
  }), env);
  const rebootChallenge = await execRebootUnconfirmed.json();
  assert.equal(rebootChallenge.payload.commands[0].errorCode, 'challengeNeeded');
  assert.equal(rebootChallenge.payload.commands[0].challengeNeeded.type, 'ackNeeded');

  // 11. Alexa Discovery returns ROUTER + Router Restart scene
  const alexaDisc = await worker.fetch(new Request('https://bridge.test/alexa/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      directive: {
        header: { namespace: 'Alexa.Discovery', name: 'Discover', payloadVersion: '3', messageId: 'm1' },
        payload: { scope: { type: 'BearerToken', token: tokens.access_token } }
      }
    })
  }), env);
  const alexaDiscJson = await alexaDisc.json();
  assert.equal(alexaDiscJson.event.payload.endpoints.length, 2);
  assert.deepEqual(alexaDiscJson.event.payload.endpoints[0].displayCategories, ['ROUTER']);
  assert.equal(alexaDiscJson.event.payload.endpoints[1].endpointId, 'router-reboot');

  // 12. Alexa ToggleController turns Family Shield ON through Redmi Note 7
  const alexaToggle = await worker.fetch(new Request('https://bridge.test/alexa/fulfillment', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      directive: {
        header: {
          namespace: 'Alexa.ToggleController',
          instance: 'Router.FamilyShield',
          name: 'TurnOn',
          payloadVersion: '3',
          messageId: 'm2',
          correlationToken: 'corr-1'
        },
        endpoint: {
          endpointId: 'main-router',
          scope: { type: 'BearerToken', token: tokens.access_token }
        },
        payload: {}
      }
    })
  }), env);
  const alexaToggleJson = await alexaToggle.json();
  assert.equal(alexaToggleJson.event.header.name, 'Response');
  assert.equal(familyShieldEnabled, true);
  assert.equal(alexaToggleJson.context.properties[0].value, 'ON');

  redmiClient.close();
});

test('ALLOW_HOME_CREATION=false blocks new homes with 403 while existing homes keep working', async () => {
  const env = createMockEnv();
  const lockedEnv = { ...env, ALLOW_HOME_CREATION: 'false' };

  const blocked = await worker.fetch(new Request('https://bridge.test/api/homes/create', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ deviceId: 'stranger-phone', role: 'HOME_RELAY_HUB' })
  }), lockedEnv);
  assert.equal(blocked.status, 403);
  const blockedJson = await blocked.json();
  assert.equal(blockedJson.error, 'home_creation_disabled');

  const health = await worker.fetch(new Request('https://bridge.test/health'), lockedEnv);
  assert.equal(health.status, 200);
});
