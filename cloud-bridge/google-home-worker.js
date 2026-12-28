/**
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 *
 * Legacy entrypoint kept for backwards compatibility.
 * Re-exports the unified Cloud-to-Cloud Bridge (Google Home + Amazon Alexa + Outbound WSS Relay)
 * from `./src/worker.js`. Use `wrangler deploy` with `wrangler.toml` to deploy with Durable Objects.
 */
export { default, HomeRelayHubDO } from './src/worker.js';
