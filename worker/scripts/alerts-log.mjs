#!/usr/bin/env node
// What the server sent to phones in the last 5 days, from its own logs. Read-only.
//   node scripts/alerts-log.mjs
// One line per minute with a morning edition due, and one per breaking story. iPhone and Android.
// Cloudflare keeps these logs for 7 days.

import { readFileSync } from 'node:fs';
import { homedir } from 'node:os';

const file = readFileSync(`${homedir()}/.secrets/cloudflare/clearnews.env`, 'utf8');
const setting = (name) => file.match(new RegExp(`^(?:export\\s+)?${name}=["']?([^"'\\n]+)`, 'm'))[1];
const url = `https://api.cloudflare.com/client/v4/accounts/${setting('CLOUDFLARE_ACCOUNT_ID')}/workers/observability/telemetry/query`;
const to = Date.now();
const lines = [];

for (const msg of ['morning edition', 'breaking story', 'android morning edition', 'android breaking story']) {
  const res = await fetch(url, {
    method: 'POST',
    headers: { authorization: `Bearer ${setting('CLOUDFLARE_API_TOKEN')}`, 'content-type': 'application/json' },
    body: JSON.stringify({
      queryId: 'alerts-log', timeframe: { from: to - 5 * 24 * 3600e3, to }, view: 'events', limit: 200, dry: true,
      parameters: { datasets: ['cloudflare-workers'], filters: [{ key: 'msg', operation: 'eq', type: 'string', value: msg }] },
    }),
  });
  const answer = await res.json();
  if (!answer.success) throw new Error(`${msg}: ${res.status} ${JSON.stringify(answer.errors)}`);
  for (const e of answer.result.events?.events ?? []) lines.push({ at: e.timestamp, ...e.source });
}

for (const e of lines.sort((a, b) => a.at - b.at)) {
  const at = new Date(e.at).toLocaleString('en-US', { timeZone: 'America/Los_Angeles', month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' });
  const phones = e.devices ?? e;
  const what = e.outlets ? `${e.decision ?? 'send'}, ${e.outlets} outlets, ${e.why ?? e.title ?? ''} ` : '';
  console.log(`${at} | ${e.msg} | ${what}due ${phones.due ?? 0} sent ${phones.sent ?? 0} ${phones.skipped ?? ''}${phones.stopped ?? ''}`);
}
