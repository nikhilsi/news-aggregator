#!/usr/bin/env node
// Test alerts for Android from this Mac, with the server's own code (#426 step 10,
// docs/android-spec.md section 11). One phone at a time; production is not involved.
//   node scripts/fcm-test.mjs send <installation id> [morning|breaking] [story address]
//   node scripts/fcm-test.mjs answers <installation id>
// "send" delivers one alert. "answers" delivers nothing: it asks Google to check bad
// messages and prints each answer in full, next to what the server would do with it.
// The service account file: FCM_FILE, or ~/.secrets/firebase/clearnews-sender.json.

import { readFileSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { classifyFcm, FCM_HOST, fcmConfig, fcmLogin, fcmMessage, sendFcm } from '../src/notify/fcm.ts';

const [what, fid, ...rest] = process.argv.slice(2);
if (!['send', 'answers'].includes(what) || !fid) {
  console.error('usage: node scripts/fcm-test.mjs send|answers <installation id> [morning|breaking] [story address]');
  process.exit(2);
}
const file = process.env.FCM_FILE ?? join(homedir(), '.secrets/firebase/clearnews-sender.json');
const cfg = fcmConfig(readFileSync(file, 'utf8'));
if (!cfg) throw new Error(`${file} is not a service account file`);

// The server keeps its login in SQLite; here each run gets a new one.
const noStore = { exec: () => ({ toArray: () => [] }) };
const login = await fcmLogin(noStore, cfg, Date.now());
console.log(`logged in to project ${cfg.projectId}`);

if (what === 'send') {
  const kind = rest.find((r) => r === 'morning' || r === 'breaking') ?? 'morning';
  const url = rest.find((r) => r.startsWith('http')) ?? 'https://getclearnews.com/about';
  const answer = await sendFcm(cfg, login, fcmMessage(fid, kind, { title: 'Test from the Mac', body: `A ${kind} alert, sent by hand.`, url }));
  console.log(`${kind}: ${JSON.stringify(answer)}, so the server would call it "${classifyFcm(answer)}"`);
  process.exit(answer.status === 200 ? 0 : 1);
}

const good = fcmMessage(fid, 'morning', { title: 'Check', body: 'Not delivered.' });
const cases = [
  ['the message as the server sends it', cfg, login, good],
  ['an ID that is no ID', cfg, login, fcmMessage('not-an-installation-id', 'morning', { title: 'Check', body: 'x' })],
  ['an ID with one letter changed', cfg, login, fcmMessage((fid[0] === 'c' ? 'd' : 'c') + fid.slice(1), 'morning', { title: 'Check', body: 'x' })],
  ['a message over 4 KB', cfg, login, fcmMessage(fid, 'morning', { title: 'Check', body: 'x'.repeat(5000) })],
  ['a wrong channel setting', cfg, login, { message: { ...good.message, android: { ttl: 'soon' } } }],
  ['a login that is no login', cfg, 'nonsense', good],
  ['another project', { ...cfg, projectId: `${cfg.projectId}-x` }, login, good],
];
for (const [name, c, token, message] of cases) {
  const checkOnly = { validate_only: true, ...message };
  const res = await fetch(`${FCM_HOST}/v1/projects/${c.projectId}/messages:send`, {
    method: 'POST',
    headers: { authorization: `Bearer ${token}`, 'content-type': 'application/json' },
    body: JSON.stringify(checkOnly),
  });
  const answer = await sendFcm(c, token, checkOnly);
  console.log(`\n== ${name}: ${res.status}, so the server would call it "${classifyFcm(answer)}"\n${await res.text()}`);
}
console.log('\nAlso needed, by hand: turn both switches off on the phone (or remove the app), then run "answers" again for UNREGISTERED.');
