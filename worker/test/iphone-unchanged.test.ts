// What the server sends to Apple and logs for iPhones, recorded on Dec 28, 2026 from
// the code before the Android side was added (#426), and compared since. A difference
// means the published iPhone app gets something else: check that it is meant before
// updating the recording (npx vitest run test/iphone-unchanged.test.ts -u).
import { env, runInDurableObject, SELF } from 'cloudflare:test';
import { afterEach, expect, it, vi } from 'vitest';
import { createTables, signUp } from '../src/notify/devices.ts';
import { refresher, type Refresher } from '../src/refresher.ts';
import { FEED_KEY } from '../src/store.ts';
import type { Feed, FeedArticle } from '../src/types.ts';

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

const NOW = Date.parse('2026-11-10T15:00:00Z'); // 07:00 Pacific
const TOKEN = (n: number) => n.toString(16).padStart(64, '0');

const article = (i: number): FeedArticle => ({
  title: `Headline ${i} with “quotes” & an emoji 🚋`, summary: null, url: `https://news.test/${i}?a=1&b=2`, image_url: null,
  source_id: 'npr-news', source_name: 'NPR News', source_type: 'rss', category: 'general', sentiment: null,
  published_at: '2026-11-10T13:00:00Z', topics: [], coverage: [],
});
const feed: Feed = {
  v: 1, built_at: NOW, articles: [article(0), article(1)], lists: { all: [0, 1], latest: [0, 1] }, brief_at: NOW - 3600e3,
  stories: [{
    key: 'https://news.test/story-0',
    members: ['NPR News', 'Fox News', 'CNBC', 'ABC News', 'DW World'].map((source_name, i) => ({
      url: `https://news.test/story-${i}`, title: `Big story ${i}`, source_name, published_at: '2026-11-10T14:30:00Z', k: 'news', imp: i === 1 ? 5 : 3,
    })),
  }],
} as unknown as Feed;

async function key(): Promise<string> {
  const pair = (await crypto.subtle.generateKey({ name: 'ECDSA', namedCurve: 'P-256' }, true, ['sign', 'verify'])) as CryptoKeyPair;
  const der = new Uint8Array((await crypto.subtle.exportKey('pkcs8', pair.privateKey)) as ArrayBuffer);
  return `-----BEGIN PRIVATE KEY-----\n${btoa(String.fromCharCode(...der))}\n-----END PRIVATE KEY-----`;
}

it('every request to Apple, every log line and every row is as recorded', async () => {
  await env.CACHE.put(FEED_KEY, JSON.stringify(feed));
  const APNS_KEY = await key();
  const answers = [{ status: 200 }, { status: 410, reason: 'Unregistered' }, { status: 503, reason: 'ServiceUnavailable' }];
  const seen: unknown[] = [];
  vi.useFakeTimers({ toFake: ['Date'], now: NOW });
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    const req = new Request(input as RequestInfo, init);
    const headers = Object.fromEntries([...req.headers].filter(([name]) => name !== 'authorization'));
    // The signature differs each time; what it signs doesn't.
    const login = req.headers.get('authorization')!.split('.').slice(0, 2).join('.');
    seen.push({ method: req.method, url: req.url, headers, login, redirect: req.redirect, body: await req.text() });
    const a = answers[(seen.length - 1) % answers.length];
    return new Response(a.status === 200 ? null : JSON.stringify({ reason: a.reason }), { status: a.status });
  });
  const logs: string[] = [];
  vi.spyOn(console, 'log').mockImplementation((line: string) => void logs.push(`log ${line}`));
  vi.spyOn(console, 'error').mockImplementation((line: string) => void logs.push(`error ${line}`));

  const rows = await runInDurableObject(refresher(env), async (it: Refresher, state) => {
    createTables(state.storage);
    const sql = state.storage.sql;
    for (const n of [1, 2, 3]) signUp(sql, { token: TOKEN(n), tz: 'America/Los_Angeles', morning: 420, breaking: true }, NOW - 3600e3);
    const own = (it as unknown as { env: Record<string, unknown> }).env;
    (it as unknown as { env: unknown }).env = { ...own, CACHE: env.CACHE, APNS_KEY, APNS_KEY_ID: 'TESTKEY123', APNS_TEAM_ID: 'TEAM123456', APNS_TOPIC: 'com.nikhilsi.ClearNews' };
    await it.sendMorning();
    await it.sendBreaking();
    (it as unknown as { env: unknown }).env = own;
    return {
      devices: sql.exec('SELECT * FROM devices ORDER BY token').toArray(),
      stories: sql.exec('SELECT * FROM breaking_stories ORDER BY url').toArray(),
    };
  });
  expect(seen).toMatchSnapshot('requests to Apple');
  expect(logs).toMatchSnapshot('log lines');
  expect(rows).toMatchSnapshot('rows');
});

it('an iPhone token is stored in lower case', async () => {
  const token = 'ABCDEF0123456789'.repeat(4);
  const res = await SELF.fetch('https://getclearnews.com/api/v1/notifications', {
    method: 'POST',
    headers: { 'content-type': 'application/json', 'cf-connecting-ip': '10.8.8.8' },
    body: JSON.stringify({ platform: 'ios', token, tz: 'UTC', morning: '07:00' }),
  });
  expect(res.status).toBe(204);
  const stored = await runInDurableObject(refresher(env), (_it, state) => state.storage.sql.exec('SELECT token FROM devices').toArray());
  expect(stored.map((r) => r.token)).toContain(token.toLowerCase());
});
