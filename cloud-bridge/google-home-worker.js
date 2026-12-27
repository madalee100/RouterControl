/**
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 *
 * Optional Google Home Cloud-to-Cloud Smart Home Fulfillment (Cloudflare Worker).
 * Deploy free on Cloudflare Workers + link in Google Home Developer Console
 * ("Works with Google") so Router Control devices appear as native switches
 * inside the Google Home app from anywhere in the world!
 *
 * Environment Variables required in Cloudflare Worker:
 *  - HOME_BRIDGE_URL : Your secure HTTPS tunnel (e.g. Cloudflare Tunnel / Tailscale Funnel) to the local bridge
 *  - BRIDGE_SECRET   : Shared Bearer token protecting your home bridge
 */

const DEVICES = [
  { id: '1', name: 'Router Restart', room: 'Network' },
  { id: '2', name: 'Home Wi-Fi', room: 'Network' },
  { id: '3', name: 'Guest Wi-Fi', room: 'Network' },
  { id: '4', name: 'Game Mode', room: 'Network' },
  { id: '5', name: 'Streaming Mode', room: 'Network' },
  { id: '6', name: 'Downloading Mode', room: 'Network' },
  { id: '7', name: 'Browsing Mode', room: 'Network' },
  { id: '8', name: 'Family Shield', room: 'Network' }
];

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    // Minimal OAuth2 endpoints for Google Home Developer Console linking
    if (url.pathname === '/auth') {
      const redirectUri = url.searchParams.get('redirect_uri');
      const state = url.searchParams.get('state') || '';
      return Response.redirect(`${redirectUri}?code=rc-auth-code&state=${encodeURIComponent(state)}`, 302);
    }
    if (url.pathname === '/token') {
      return Response.json({
        token_type: 'Bearer',
        access_token: env.BRIDGE_SECRET || 'router-control-token',
        refresh_token: 'rc-refresh-token',
        expires_in: 86400
      });
    }

    // Google Home Smart Home Fulfillment Endpoint (/fulfillment)
    if (request.method === 'POST' && url.pathname === '/fulfillment') {
      const body = await request.json();
      const requestId = body.requestId;
      const input = body.inputs?.[0];
      const intent = input?.intent;

      if (intent === 'action.devices.SYNC') {
        return Response.json({
          requestId,
          payload: {
            agentUserId: 'router-control-owner',
            devices: DEVICES.map((d) => ({
              id: d.id,
              type: 'action.devices.types.SWITCH',
              traits: ['action.devices.traits.OnOff'],
              name: { defaultNames: [d.name], name: d.name, nicknames: [d.name] },
              willReportState: false,
              roomHint: d.room,
              deviceInfo: {
                manufacturer: 'Mohamed Mahfouz',
                model: 'Router Control Android',
                hwVersion: '1.0',
                swVersion: '1.3.0'
              }
            }))
          }
        });
      }

      if (intent === 'action.devices.QUERY') {
        const states = {};
        for (const d of (input.payload?.devices || [])) {
          states[d.id] = { online: true, status: 'SUCCESS', on: false };
        }
        return Response.json({ requestId, payload: { devices: states } });
      }

      if (intent === 'action.devices.EXECUTE') {
        const results = [];
        for (const cmd of (input.payload?.commands || [])) {
          const ids = (cmd.devices || []).map((d) => d.id);
          const turnOn = Boolean(cmd.execution?.[0]?.params?.on);
          if (env.HOME_BRIDGE_URL) {
            for (const id of ids) {
              await fetch(`${env.HOME_BRIDGE_URL.replace(/\/$/, '')}/api/routercontrol/lights/${id}/state`, {
                method: 'PUT',
                headers: {
                  'Content-Type': 'application/json',
                  'Authorization': `Bearer ${env.BRIDGE_SECRET || ''}`
                },
                body: JSON.stringify({ on: turnOn })
              }).catch(() => {});
            }
          }
          results.push({ ids, status: 'SUCCESS', states: { on: turnOn, online: true } });
        }
        return Response.json({ requestId, payload: { commands: results } });
      }
    }

    return new Response('Router Control Google Home Fulfillment Ready', { status: 200 });
  }
};
