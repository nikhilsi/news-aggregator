// Alerts for Android phones (#426): sign-up, the login, the messages, and what each of
// Google's answers does. Google is made up here. Design: docs/android-spec.md section 11.2.
import { createExecutionContext, createScheduledController, env, runInDurableObject, SELF, waitOnExecutionContext } from 'cloudflare:test';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import worker from '../src/index.ts';
import { createAndroidTables, runAndroidBreaking, runAndroidMorning, signUpAndroid } from '../src/notify/android.ts';
import type { BreakingRule } from '../src/notify/breaking.ts';
import { createTables, type Device } from '../src/notify/devices.ts';
import { classifyFcm, fcmConfig, fcmLogin, type FcmConfig } from '../src/notify/fcm.ts';
import { refresher, type Refresher } from '../src/refresher.ts';
import type { Feed, FeedArticle, FeedStory } from '../src/types.ts';

afterEach(() => vi.restoreAllMocks());

const MIN = 60e3;
const HOUR = 60 * MIN;
const NOW = Date.parse('2026-11-10T15:00:00Z'); // 07:00 Pacific
const RULE: BreakingRule = { minOutlets: 5, minImportance: 4 };
/** Like a Firebase installation ID: 22 characters, upper and lower case. */
const FID = (n: number) => `cPhone_ID-${String(n).padStart(12, '0')}`;

const inStore = <T>(fn: (sql: SqlStorage) => T | Promise<T>) =>
  runInDurableObject(refresher(env), (_it, state) => {
    createTables(state.storage);
    createAndroidTables(state.storage.sql);
    return fn(state.storage.sql);
  });
const table = (name: string) => inStore((sql) => sql.exec(`SELECT * FROM ${name}`).toArray());
const phones = async () => (await inStore((sql) => sql.exec('SELECT * FROM android_devices ORDER BY token').toArray())) as unknown as Device[];

beforeEach(() =>
  inStore((sql) => {
    for (const t of ['devices', 'android_devices', 'android_breaking_stories', 'android_login', 'breaking_stories']) sql.exec(`DELETE FROM ${t}`);
  }),
);

const add = (n: number | number[], o: { morning?: number | null; breaking?: boolean; delivered?: boolean } = {}) =>
  inStore((sql) => {
    for (const i of [n].flat()) {
      signUpAndroid(sql, { token: FID(i), tz: 'America/Los_Angeles', morning: o.morning === undefined ? 420 : o.morning, breaking: o.breaking }, NOW - HOUR);
      if (o.delivered) sql.exec('UPDATE android_devices SET delivered_at = 1 WHERE token = ?', FID(i));
    }
  });

let pair: CryptoKeyPair;
async function config(): Promise<FcmConfig> {
  pair ??= (await crypto.subtle.generateKey(
    { name: 'RSASSA-PKCS1-v1_5', modulusLength: 2048, publicExponent: new Uint8Array([1, 0, 1]), hash: 'SHA-256' }, true, ['sign', 'verify'],
  )) as CryptoKeyPair;
  const der = new Uint8Array((await crypto.subtle.exportKey('pkcs8', pair.privateKey)) as ArrayBuffer);
  let bin = '';
  for (const b of der) bin += String.fromCharCode(b);
  const private_key = `-----BEGIN PRIVATE KEY-----\n${btoa(bin).match(/.{1,64}/g)!.join('\n')}\n-----END PRIVATE KEY-----\n`;
  return fcmConfig(JSON.stringify({ project_id: 'clearnews-test', client_email: 'sender@clearnews-test.example', private_key, private_key_id: 'k1' }))!;
}

interface Reply { status: number; code?: string; google?: string; field?: string; hang?: boolean; wait?: number }
const errorBody = (r: Reply) => ({
  error: {
    code: r.status, message: 'made up', status: r.google ?? 'INVALID_ARGUMENT',
    details: [
      ...(r.code ? [{ '@type': 'type.googleapis.com/google.firebase.fcm.v1.FcmError', errorCode: r.code }] : []),
      ...(r.field ? [{ '@type': 'type.googleapis.com/google.rpc.BadRequest', fieldViolations: [{ field: r.field, description: 'made up' }] }] : []),
    ],
  },
});
const GONE: Reply = { status: 404, google: 'NOT_FOUND', code: 'UNREGISTERED' };
const BAD_ID: Reply = { status: 400, code: 'INVALID_ARGUMENT', field: 'message.fid' };

/** Google: logins are numbered, and each phone gets its replies in order (the last one repeats). */
function mockGoogle(replies: Record<string, Reply[]> = {}, login: Reply = { status: 200 }) {
  const seen = { login, onSend: () => {}, logins: [] as URLSearchParams[], sends: [] as { fid: string; url: string; auth: string; message: Record<string, unknown> }[], most: 0 };
  let open = 0;
  vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    const req = new Request(input as RequestInfo, init);
    if (req.url === 'https://oauth2.googleapis.com/token') {
      seen.logins.push(new URLSearchParams(await req.text()));
      await new Promise((done) => setTimeout(done, seen.login.wait ?? 0));
      return seen.login.status === 200
        ? Response.json({ access_token: `login-${seen.logins.length}`, expires_in: 3599, token_type: 'Bearer' })
        : Response.json({ error: 'invalid_grant' }, { status: seen.login.status });
    }
    seen.most = Math.max(seen.most, ++open);
    const { message } = (await req.json()) as { message: { fid: string } };
    seen.sends.push({ fid: message.fid, url: req.url, auth: req.headers.get('authorization')!, message });
    seen.onSend();
    const list = replies[message.fid] ?? replies['*'] ?? [{ status: 200 }];
    const r = list.length > 1 ? list.shift()! : list[0];
    await new Promise((done) => setTimeout(done, r.wait ?? 1));
    open--;
    if (r.hang) throw new DOMException('The operation timed out', 'TimeoutError');
    return r.status === 200 ? Response.json({ name: 'projects/clearnews-test/messages/1' }) : Response.json(errorBody(r), { status: r.status });
  });
  return seen;
}

const article = (i: number, o: Partial<FeedArticle> = {}): FeedArticle => ({
  title: `Headline ${i}`, summary: null, url: `https://www.npr.org/${i}`, image_url: null, source_id: 'npr-news', source_name: 'NPR News',
  source_type: 'rss', category: 'general', sentiment: null, published_at: '2026-11-10T13:00:00Z', topics: [], coverage: [], ...o,
});
const story = (n: number, o: { imp?: number; at?: string; labeled?: boolean; key?: string } = {}): FeedStory =>
  ({
    key: o.key ?? 'https://news.test/0',
    members: ['NPR News', 'Fox News', 'CNBC', 'ABC News', 'DW World', 'The Verge'].slice(0, n).map((source_name, i) => ({
      url: `https://news.test/${i}`, title: `Story ${i}`, source_name, published_at: o.at ?? '2026-11-10T14:30:00Z',
      ...(o.labeled === false ? {} : { k: 'news', imp: i === 1 ? (o.imp ?? 5) : 3 }),
    })),
  }) as unknown as FeedStory;
const feed = (o: { briefAt?: number | null; stories?: FeedStory[]; top?: Partial<FeedArticle> } = {}): Feed => ({
  v: 1, built_at: NOW, articles: [article(0, o.top), article(1)], lists: { all: [0, 1], latest: [0, 1] },
  brief_at: o.briefAt === undefined ? NOW - HOUR : o.briefAt, stories: o.stories ?? [],
});
const morning = (cfg: FcmConfig | null, f: Feed | null = feed(), now = NOW, budget?: number) =>
  inStore((sql) => runAndroidMorning(sql, cfg, async () => f, now, budget));
const breaking = (cfg: FcmConfig | null, f = feed({ stories: [story(5)] }), now = NOW) => inStore((sql) => runAndroidBreaking(sql, cfg, f, RULE, now));

describe('sign-up', () => {
  const post = (body: object) =>
    SELF.fetch('https://getclearnews.com/api/v1/notifications', {
      method: 'POST',
      headers: { 'content-type': 'application/json', 'cf-connecting-ip': `10.7.${Math.floor(Math.random() * 250)}.${Math.floor(Math.random() * 250)}` },
      body: JSON.stringify(body),
    });
  const good = { platform: 'android', token: FID(1), tz: 'America/Los_Angeles', morning: '07:00', breaking: true };

  it('keeps the ID exactly as sent, in its own list; both off removes it', async () => {
    expect((await post(good)).status).toBe(204);
    expect((await phones()).map((p) => [p.token, p.tz, p.morning, p.breaking])).toEqual([[FID(1), 'America/Los_Angeles', 420, 1]]);
    expect(await table('devices')).toEqual([]);
    expect((await post({ ...good, morning: null })).status).toBe(204);
    expect((await phones()).map((p) => p.morning)).toEqual([null]);
    expect((await post({ ...good, morning: null, breaking: false })).status).toBe(204);
    expect(await phones()).toEqual([]);
  });
  it('takes only what looks like an installation ID, and the iPhone keeps its own rule', async () => {
    for (const token of ['x'.repeat(15), 'x'.repeat(65), `${'x'.repeat(20)} y`, `${'x'.repeat(20)}é`, `${'x'.repeat(20)}/y`, 7]) expect((await post({ ...good, token })).status, String(token)).toBe(422);
    for (const token of ['x'.repeat(16), 'c1_Phone-IDof22letters', 'x'.repeat(64)]) expect((await post({ ...good, token })).status).toBe(204);
    expect((await post({ ...good, platform: 'ios' })).status).toBe(422);
  });
});

describe('the login', () => {
  it('is signed with the key as Google asks, kept, and renewed 5 minutes before its end', async () => {
    const cfg = await config();
    const seen = mockGoogle();
    const get = (now: number) => inStore((sql) => fcmLogin(sql, cfg, now));
    expect([await get(NOW), await get(NOW + 54 * MIN), await get(NOW + 55 * MIN)]).toEqual(['login-1', 'login-1', 'login-2']);
    expect(seen.logins[0].get('grant_type')).toBe('urn:ietf:params:oauth:grant-type:jwt-bearer');
    const [head, claims, sig] = seen.logins[0].get('assertion')!.split('.');
    const bytes = (s: string) => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));
    const read = (s: string) => JSON.parse(new TextDecoder().decode(bytes(s)));
    expect(read(head)).toEqual({ alg: 'RS256', typ: 'JWT', kid: 'k1' });
    expect(read(claims)).toEqual({
      iss: 'sender@clearnews-test.example', scope: 'https://www.googleapis.com/auth/firebase.messaging',
      aud: 'https://oauth2.googleapis.com/token', iat: NOW / 1000, exp: NOW / 1000 + 3600,
    });
    expect(await crypto.subtle.verify('RSASSA-PKCS1-v1_5', pair.publicKey, bytes(sig), new TextEncoder().encode(`${head}.${claims}`))).toBe(true);
  });
  it('a new key gets a new login; a secret that is not the file counts as none', async () => {
    const cfg = await config();
    mockGoogle();
    await inStore((sql) => fcmLogin(sql, cfg, NOW));
    expect(await inStore((sql) => fcmLogin(sql, { ...cfg, keyId: 'k2' }, NOW))).toBe('login-2');
    for (const bad of [undefined, '', 'not json', '{}', '{"project_id":"x"}']) expect(fcmConfig(bad), bad).toBeNull();
  });
  it('without one no phone is marked, so the next minute tries again', async () => {
    const cfg = await config();
    await add(1);
    const seen = mockGoogle({}, { status: 400 });
    const s = await morning(cfg);
    expect(s!.stopped).toBe('setup: Error: login 400 invalid_grant');
    expect(seen.sends).toEqual([]);
    expect((await phones())[0]).toMatchObject({ sent_at: null, retry_at: null });
  });
});

describe('the morning edition', () => {
  it('sends the iPhone wording in the shape Firebase expects, once a day', async () => {
    const cfg = await config();
    await add(1);
    const seen = mockGoogle();
    expect(await morning(cfg)).toMatchObject({ due: 1, sent: 1, removed: 0, retry: 0, failures: [] });
    expect(seen.sends).toEqual([
      {
        fid: FID(1),
        url: 'https://fcm.googleapis.com/v1/projects/clearnews-test/messages:send',
        auth: 'Bearer login-1',
        message: {
          fid: FID(1),
          notification: { title: 'Today: 2 stories', body: 'NPR News: Headline 0' },
          data: { kind: 'morning', url: 'https://www.npr.org/0' },
          android: { priority: 'HIGH', ttl: '7200s', notification: { channel_id: 'morning', tag: 'morning' } },
        },
      },
    ]);
    expect((await phones())[0]).toMatchObject({ sent_at: NOW, delivered_at: NOW });
    expect(await morning(cfg, feed(), NOW + MIN)).toBeNull();
    expect(await morning(cfg, feed({ briefAt: NOW + 23 * HOUR }), NOW + 24 * HOUR)).toMatchObject({ sent: 1 });
  });
  it('drops an address that would make the message too long', async () => {
    const cfg = await config();
    await add(1);
    const seen = mockGoogle();
    await morning(cfg, feed({ top: { url: `https://www.npr.org/${'x'.repeat(3500)}` } }));
    expect(seen.sends[0].message.data).toEqual({ kind: 'morning' });
  });
  it('sends nothing without the key or a fresh edition, and says so', async () => {
    const cfg = await config();
    expect(await morning(null)).toBeNull();
    await add(1);
    const seen = mockGoogle();
    expect((await morning(null))!.skipped).toBe('fcm not configured');
    expect((await morning(cfg, feed({ briefAt: NOW - 7 * HOUR })))!.skipped).toBe('no fresh brief');
    expect((await morning(cfg, null))!.skipped).toBe('no fresh brief');
    expect(seen.sends).toEqual([]);
    expect((await phones())[0].sent_at).toBeNull();
  });
  it('five at a time, each phone once, and none after the time is up', async () => {
    const cfg = await config();
    const many = Array.from({ length: 23 }, (_, i) => i);
    await add(many);
    const seen = mockGoogle();
    expect(await morning(cfg, feed(), NOW, 0)).toMatchObject({ sent: 0, stopped: 'time budget' });
    expect((await phones()).every((p) => p.sent_at === null)).toBe(true);
    expect(await morning(cfg)).toMatchObject({ due: 23, sent: 23 });
    expect(seen.most).toBe(5);
    expect(new Set(seen.sends.map((s) => s.fid)).size).toBe(23);
  });
  it('two runs at once send each phone one alert', async () => {
    const cfg = await config();
    await add([1, 2, 3, 4, 5, 6, 7]);
    const seen = mockGoogle();
    await inStore((sql) => Promise.all([0, 1].map(() => runAndroidMorning(sql, cfg, async () => feed(), NOW))));
    expect(seen.sends).toHaveLength(7);
  });
  it('a reader who turns it off during the run gets nothing more', async () => {
    const cfg = await config();
    await add([1, 2, 3, 4, 5, 6], { breaking: true });
    const seen = mockGoogle();
    const to = () => seen.sends.map((s) => s.fid);
    await inStore(async (sql) => {
      const phone = { token: FID(6), tz: 'America/Los_Angeles' };
      // Only the kind being sent goes off; the phone stays on the list for the other.
      seen.onSend = () => void signUpAndroid(sql, { ...phone, morning: null, breaking: true }, NOW);
      await runAndroidMorning(sql, cfg, async () => feed(), NOW);
      expect(to()).toEqual([1, 2, 3, 4, 5].map(FID));
      seen.onSend = () => void signUpAndroid(sql, { ...phone, morning: 420, breaking: false }, NOW);
      await runAndroidBreaking(sql, cfg, feed({ stories: [story(5)] }), RULE, NOW);
    });
    expect(to()).toEqual([1, 2, 3, 4, 5, 1, 2, 3, 4, 5].map(FID));
  });
});

describe("Google's answers", () => {
  it('each one means what the table in the spec says', () => {
    const c = (status: number, reason: string | null = null, o = {}) => classifyFcm({ status, reason, ...o });
    expect(c(200)).toBe('delivered');
    expect(c(404, 'UNREGISTERED')).toBe('gone');
    // A wrong project in the address is a 404 too, and says nothing about the phone.
    expect(c(404, 'NOT_FOUND')).toBe('setup');
    expect(c(403, 'SENDER_ID_MISMATCH')).toBe('bad id');
    expect(c(403, 'PERMISSION_DENIED')).toBe('setup');
    expect(c(400, 'INVALID_ARGUMENT', { fields: ['message.fid'] })).toBe('bad id');
    expect(c(400, 'INVALID_ARGUMENT', { fields: ['message.android.ttl'] })).toBe('setup');
    // A message over 4 KB, as Google answered it on Dec 30, 2026: ours to fix, and no phone goes for it.
    expect(c(400, 'INVALID_ARGUMENT', { fields: [] })).toBe('setup');
    expect(c(401, 'UNAUTHENTICATED')).toBe('relogin');
    expect([c(429), c(500), c(503)]).toEqual(['retry', 'retry', 'retry']);
    expect([c(302), c(413)]).toEqual(['setup', 'setup']);
    expect(c(0, 'TimeoutError')).toBe('unknown');
  });
  it("Google's answer to a message that is too long deletes no one", async () => {
    const cfg = await config();
    await add(1, { delivered: true });
    mockGoogle({ '*': [{ status: 400, code: 'INVALID_ARGUMENT' }] });
    expect(await morning(cfg)).toMatchObject({ removed: 0, retry: 1, stopped: 'setup: 400 INVALID_ARGUMENT' });
    expect(await phones()).toHaveLength(1);
  });
  it('a phone without the app is deleted, however many there are', async () => {
    const cfg = await config();
    await add([1, 2, 3], { delivered: true });
    mockGoogle({ '*': [GONE] });
    expect(await morning(cfg)).toMatchObject({ removed: 3, sent: 0 });
    expect(await phones()).toEqual([]);
  });
  it('one bad ID is deleted; when most of a run fail alike, all are kept, new phones too', async () => {
    const cfg = await config();
    await add([1, 2, 3, 4], { delivered: true });
    mockGoogle({ [FID(1)]: [BAD_ID] });
    expect(await morning(cfg)).toMatchObject({ sent: 3, removed: 1 });
    await add([5, 6]);
    mockGoogle({ '*': [{ status: 403, google: 'PERMISSION_DENIED', code: 'SENDER_ID_MISMATCH' }] });
    const s = await morning(cfg, feed({ briefAt: NOW + 23 * HOUR }), NOW + 24 * HOUR);
    expect(s!.removed).toBe(0);
    expect(s!.stopped).toBe('most failed alike: 403 SENDER_ID_MISMATCH; phones kept');
    expect((await phones()).map((p) => p.token)).toEqual([2, 3, 4, 5, 6].map(FID));
  });
  it('one phone alone with a bad ID is deleted', async () => {
    const cfg = await config();
    await add(1, { delivered: true });
    mockGoogle({ '*': [BAD_ID] });
    expect(await morning(cfg)).toMatchObject({ removed: 1 });
  });
  it('a third of the phones with bad IDs are deleted', async () => {
    const cfg = await config();
    await add([1, 2, 3, 4, 5, 6], { delivered: true });
    mockGoogle({ [FID(1)]: [BAD_ID], [FID(2)]: [BAD_ID] });
    expect(await morning(cfg)).toMatchObject({ sent: 4, removed: 2 });
  });
  it('a phone that signs up again during its send is not deleted', async () => {
    const cfg = await config();
    await add([1, 2, 3]);
    const seen = mockGoogle({ [FID(1)]: [GONE], [FID(2)]: [BAD_ID] });
    await inStore((sql) => {
      seen.onSend = () => [1, 2].forEach((n) => signUpAndroid(sql, { token: FID(n), tz: 'America/Los_Angeles', morning: 420 }, NOW + 1));
      return runAndroidMorning(sql, cfg, async () => feed(), NOW);
    });
    expect(await phones()).toHaveLength(3);
  });
  it('phones without the app say nothing about our setup: they stay out of the share', async () => {
    const cfg = await config();
    await add([1, 2, 3, 4, 5], { delivered: true });
    mockGoogle({ [FID(1)]: [GONE], [FID(2)]: [GONE], [FID(3)]: [GONE], '*': [BAD_ID] });
    expect((await morning(cfg))!.stopped).toContain('most failed alike');
    expect((await phones()).map((p) => p.token)).toEqual([4, 5].map(FID));
  });
  it('a setup problem stops the run and deletes no one; phones wait 15 minutes, inside their hour', async () => {
    const cfg = await config();
    const many = Array.from({ length: 12 }, (_, i) => i);
    await add(many);
    const seen = mockGoogle({ '*': [{ status: 403, google: 'PERMISSION_DENIED' }] });
    const s = await morning(cfg);
    expect(s).toMatchObject({ sent: 0, removed: 0, stopped: 'setup: 403 PERMISSION_DENIED' });
    // The five that were out, and no more.
    expect(seen.sends.length).toBeLessThanOrEqual(5);
    const after = await phones();
    expect(after).toHaveLength(12);
    expect(after.every((p) => p.sent_at === null)).toBe(true);
    expect(after.filter((p) => p.retry_at === NOW + 15 * MIN)).toHaveLength(seen.sends.length);
  });
  it('a busy Google is tried again in 15 minutes, but not past the hour', async () => {
    const cfg = await config();
    await add([1, 2]);
    mockGoogle({ [FID(1)]: [{ status: 503, google: 'UNAVAILABLE', code: 'UNAVAILABLE' }, { status: 200 }] });
    expect(await morning(cfg)).toMatchObject({ sent: 1, retry: 1 });
    expect(await morning(cfg, feed(), NOW + 14 * MIN)).toBeNull();
    expect(await morning(cfg, feed(), NOW + 15 * MIN)).toMatchObject({ sent: 1 });
    await inStore((sql) => sql.exec('UPDATE android_devices SET sent_at = NULL'));
    mockGoogle({ '*': [{ status: 429, code: 'QUOTA_EXCEEDED' }] });
    expect(await morning(cfg, feed(), NOW + 50 * MIN)).toMatchObject({ retry: 0 });
    expect((await phones())[0].sent_at).toBe(NOW + 50 * MIN);
  });
  it('a refused login is renewed once for the run, then it is a setup problem', async () => {
    const cfg = await config();
    await add([1, 2, 3, 4]);
    let seen = mockGoogle(Object.fromEntries([1, 2, 3, 4].map((n) => [FID(n), [{ status: 401, google: 'UNAUTHENTICATED' }, { status: 200 }]])));
    expect(await morning(cfg)).toMatchObject({ sent: 4 });
    expect(seen.logins).toHaveLength(2);
    seen = mockGoogle({ '*': [{ status: 401, google: 'UNAUTHENTICATED' }] });
    const s = await morning(cfg, feed({ briefAt: NOW + 23 * HOUR }), NOW + 24 * HOUR);
    expect(s).toMatchObject({ sent: 0, removed: 0, stopped: 'setup: 401 UNAUTHENTICATED' });
    expect(seen.logins).toHaveLength(2);
  });
  it('a renewal that fails uses up no phone that got nothing', async () => {
    const cfg = await config();
    await add([1, 2, 3, 4, 5, 6, 7, 8]);
    // The refusal comes while the other four are still out, and they then want the next phones.
    const seen = mockGoogle({ [FID(1)]: [{ status: 401, google: 'UNAUTHENTICATED' }], '*': [{ status: 200, wait: 30 }] });
    await inStore((sql) => fcmLogin(sql, cfg, NOW));
    seen.login = { status: 500, wait: 60 };
    const s = await morning(cfg);
    expect(s!.stopped).toContain('login 500');
    const got = new Set(seen.sends.map((x) => x.fid));
    got.delete(FID(1));
    expect((await phones()).filter((p) => p.sent_at !== null).map((p) => p.token)).toEqual([...got].sort());
    expect(got.size).toBeLessThan(7);
  });
  it('no answer counts as sent and starts no new sends', async () => {
    const cfg = await config();
    await add(Array.from({ length: 12 }, (_, i) => i));
    const seen = mockGoogle({ '*': [{ status: 0, hang: true }] });
    expect((await morning(cfg))!.stopped).toContain('connection');
    expect(seen.sends.length).toBeLessThanOrEqual(5);
    expect((await phones()).filter((p) => p.sent_at === NOW && p.delivered_at === null)).toHaveLength(seen.sends.length);
  });
});

describe('breaking news', () => {
  it('goes once to a phone that has it on, and leaves the iPhone record alone', async () => {
    const cfg = await config();
    await add(1, { morning: null, breaking: true });
    await add(2);
    const seen = mockGoogle();
    expect(await breaking(cfg)).toMatchObject([{ outlets: 5, source: 'Fox News', title: 'Story 1', due: 1, sent: 1 }]);
    expect(seen.sends.map((s) => s.message)).toEqual([
      {
        fid: FID(1),
        notification: { title: 'Breaking: covered by 5 outlets', body: 'Fox News: Story 1' },
        data: { kind: 'breaking', url: 'https://news.test/1' },
        android: { priority: 'HIGH', ttl: '7200s', notification: { channel_id: 'breaking', tag: 'breaking' } },
      },
    ]);
    expect(await table('breaking_stories')).toEqual([]);
    // Not again tomorrow either, under a new key.
    expect(await breaking(cfg, feed({ stories: [story(6, { key: 'https://news.test/new', at: '2026-11-11T14:30:00Z' })] }), NOW + 24 * HOUR)).toEqual([]);
  });
  it('a phone that is off after 10 PM gets nothing then: Google drops the alert at 10', async () => {
    const cfg = await config();
    await add(1, { morning: null, breaking: true });
    const seen = mockGoogle();
    const late = NOW + 14 * HOUR + 30 * MIN; // 21:30
    await breaking(cfg, feed({ stories: [story(5, { at: new Date(late - HOUR).toISOString() })] }), late);
    expect(seen.sends.map((s) => (s.message as { android: { ttl: string } }).android.ttl)).toEqual(['1800s']);
  });
  it('quiet hours and one a day', async () => {
    const cfg = await config();
    await add(1, { morning: null, breaking: true });
    const seen = mockGoogle();
    await breaking(cfg, feed({ stories: [story(5, { at: new Date(NOW - 90 * MIN).toISOString() })] }), NOW - HOUR); // 06:00
    expect(seen.sends).toEqual([]);
    await inStore((sql) => sql.exec('DELETE FROM android_breaking_stories'));
    await breaking(cfg);
    await inStore((sql) => sql.exec('DELETE FROM android_breaking_stories'));
    await breaking(cfg, feed({ stories: [story(5)] }), NOW + 5 * HOUR);
    expect(seen.sends).toHaveLength(1);
  });
  it('waits for labels; an old, small or unimportant story sends nothing', async () => {
    const cfg = await config();
    await add(1, { morning: null, breaking: true });
    const seen = mockGoogle();
    await breaking(cfg, feed({ stories: [story(5, { labeled: false })] }));
    await breaking(cfg, feed({ stories: [story(4)] }));
    expect(await table('android_breaking_stories')).toEqual([]);
    expect(await breaking(cfg, undefined, NOW + MIN)).toHaveLength(1);
    await inStore((sql) => sql.exec('DELETE FROM android_breaking_stories'));
    await inStore((sql) => sql.exec('UPDATE android_devices SET breaking_at = NULL'));
    await breaking(cfg, feed({ stories: [story(5, { imp: 3 })] }));
    await inStore((sql) => sql.exec('DELETE FROM android_breaking_stories'));
    await breaking(cfg, feed({ stories: [story(5, { at: '2026-11-10T08:00:00Z' })] }));
    expect(seen.sends).toHaveLength(1);
  });
  it('a failed login loses nothing: the next minute sends the story', async () => {
    const cfg = await config();
    await add([1, 2], { morning: null, breaking: true });
    const seen = mockGoogle({}, { status: 503 });
    expect(await breaking(cfg)).toMatchObject([{ due: 2, sent: 0, stopped: 'setup: Error: login 503 invalid_grant' }]);
    seen.login = { status: 200 };
    expect(await breaking(cfg, undefined, NOW + MIN)).toMatchObject([{ sent: 2 }]);
  });
  it('without the key a story is said once and not sent later', async () => {
    const cfg = await config();
    await add(1, { morning: null, breaking: true });
    expect(await breaking(null)).toMatchObject([{ due: 1, skipped: 'fcm not configured' }]);
    expect(await breaking(cfg, undefined, NOW + MIN)).toEqual([]);
  });
  it('a silent Google stops the run: the second story waits for the next minute', async () => {
    const cfg = await config();
    await add(1, { morning: null, breaking: true });
    const second = { ...story(5, { key: 'https://other.test/0' }) };
    second.members = second.members.map((m) => ({ ...m, url: m.url.replace('news.test', 'other.test') }));
    await add(2, { morning: null, breaking: true });
    const seen = mockGoogle({ '*': [{ status: 0, hang: true }] });
    expect(await breaking(cfg, feed({ stories: [story(6), second] }))).toHaveLength(1);
    expect((await table('android_breaking_stories')).some((r) => String(r.url).includes('other.test'))).toBe(false);
    expect(seen.sends).toHaveLength(2);
  });
  it("a busy Google gives the day's alert back", async () => {
    const cfg = await config();
    await add(1, { morning: null, breaking: true });
    mockGoogle({ '*': [{ status: 503 }] });
    expect(await breaking(cfg)).toMatchObject([{ sent: 0, retry: 0 }]);
    expect((await phones())[0].breaking_at).toBeNull();
  });
});

describe('in the Refresher', () => {
  /** Runs the real calls with a secret and a stored feed, and gives back what they logged. */
  const run = async (secret: string | undefined, calls: (it: Refresher) => Promise<unknown>) => {
    const logs: string[] = [];
    vi.useFakeTimers({ toFake: ['Date'], now: NOW });
    for (const level of ['log', 'warn', 'error'] as const) vi.spyOn(console, level).mockImplementation((line: string) => void logs.push(`${level} ${line}`));
    await env.CACHE.put('feed', JSON.stringify(feed({ stories: [story(5)] })));
    try {
      await runInDurableObject(refresher(env), async (it: Refresher) => {
        const it_ = it as unknown as { env: unknown };
        const own = it_.env;
        it_.env = { ...env, FCM_SERVICE_ACCOUNT: secret };
        await calls(it).finally(() => (it_.env = own));
      });
    } finally {
      vi.useRealTimers();
    }
    return logs.map((l) => [l.split(' ')[0], JSON.parse(l.slice(l.indexOf(' '))) as Record<string, unknown>] as const);
  };
  const both = async (it: Refresher) => {
    await it.sendAndroidMorning();
    await it.sendAndroidBreaking();
  };

  it('uses the secret, and logs under its own names with short IDs', async () => {
    const cfg = await config();
    const secret = JSON.stringify({ project_id: cfg.projectId, client_email: cfg.email, private_key: cfg.key, private_key_id: cfg.keyId });
    await add([1, 2], { breaking: true });
    const timeouts = vi.spyOn(AbortSignal, 'timeout');
    mockGoogle({ [FID(2)]: [GONE] });
    const logs = await run(secret, both);
    expect(logs.map(([level, l]) => [level, l.msg, l.sent])).toEqual([['log', 'android morning edition', 1], ['log', 'android breaking story', 1]]);
    expect(JSON.stringify(logs)).not.toContain(FID(2));
    expect(logs[0][1].failures).toEqual([{ token: FID(2).slice(0, 8), status: 404, reason: 'UNREGISTERED' }]);
    expect(timeouts.mock.calls.map(([ms]) => ms)).toEqual([10_000, 10_000, 10_000, 10_000]);
  });
  it('without the secret says so as an error, and only when a phone is due', async () => {
    expect(await run(undefined, both)).toEqual([]);
    await add(1);
    expect(await run(undefined, both)).toEqual([['error', { msg: 'android morning edition', due: 1, sent: 0, removed: 0, retry: 0, failures: [], skipped: 'fcm not configured' }]]);
  });
  it('a run that sends nothing is an error', async () => {
    const cfg = await config();
    const secret = JSON.stringify({ project_id: cfg.projectId, client_email: cfg.email, private_key: cfg.key, private_key_id: cfg.keyId });
    await add(1);
    mockGoogle({ '*': [{ status: 503 }] });
    expect((await run(secret, both)).map(([level]) => level)).toEqual(['error']);
  });
  it("Android's tables are made by Android's calls only", async () => {
    const names = () => inStore((sql) => sql.exec("SELECT name FROM sqlite_master WHERE name LIKE 'android_%'").toArray().length);
    await runInDurableObject(refresher(env), async (it: Refresher, state) => {
      for (const t of ['android_devices', 'android_breaking_stories', 'android_login']) state.storage.sql.exec(`DROP TABLE ${t}`);
      createTables(state.storage);
      await it.sendMorning();
      expect(state.storage.sql.exec("SELECT name FROM sqlite_master WHERE name LIKE 'android_%'").toArray()).toEqual([]);
    });
    expect(await names()).toBeGreaterThan(0); // made again by inStore
  });
  it('holds 10,000 phones, warns from 8,000, and is full when every one has had a delivery', async () => {
    const fill = (n: number) =>
      inStore((sql) =>
        sql.exec(
          `WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < ?)
           INSERT OR IGNORE INTO android_devices (token, tz, morning, delivered_at, created_at, updated_at) SELECT 'phone-' || i, 'UTC', 420, 1, i, i FROM n`,
          n,
        ).rowsWritten,
      );
    const up = (n: number) => run(undefined, async (it) => void results.push(it.signUpAndroid({ token: FID(n), tz: 'UTC', morning: 420 })));
    const results: string[] = [];
    await fill(7_998);
    expect(await up(1)).toEqual([]);
    expect(await up(2)).toEqual([['warn', { msg: 'android device list filling up', phones: 8_000 }]]);
    await fill(9_998);
    await inStore((sql) => sql.exec('UPDATE android_devices SET delivered_at = 1'));
    await up(3);
    expect(results).toEqual(['saved', 'saved', 'full']);
  });
});

describe('the cron', () => {
  const run = async (own: Partial<Record<keyof Refresher, () => Promise<unknown>>>) => {
    const order: string[] = [];
    const call = (name: string) => async () => {
      order.push(`${name} starts`);
      await new Promise((done) => setTimeout(done, 5));
      order.push(`${name} ends`);
    };
    const calls = Object.fromEntries(
      ['refresh', 'sendMorning', 'sendBreaking', 'sendAndroidMorning', 'sendAndroidBreaking'].map((n) => [n, own[n as keyof Refresher] ?? call(n)]),
    );
    const errors: string[] = [];
    vi.spyOn(console, 'error').mockImplementation((line: string) => void errors.push(line));
    const ctx = createExecutionContext();
    const fake = { ...env, REFRESHER: { idFromName: () => 'x', get: () => calls } } as unknown as typeof env;
    await worker.scheduled!(createScheduledController({ cron: '* * * * *' }), fake, ctx);
    await waitOnExecutionContext(ctx);
    return { order, errors };
  };
  it("Android's calls start only after both of the iPhone's are done", async () => {
    const { order } = await run({});
    const android = order.findIndex((o) => o.startsWith('sendAndroid'));
    expect(android).toBeGreaterThan(Math.max(order.indexOf('sendMorning ends'), order.indexOf('sendBreaking ends')));
    expect(order).toContain('sendAndroidBreaking ends');
  });
  it("an error on one side doesn't stop the other", async () => {
    const fails = async () => { throw new Error('made up'); };
    const first = await run({ sendMorning: fails });
    expect(first.order).toContain('sendAndroidMorning ends');
    const second = await run({ sendAndroidMorning: fails });
    expect(second.order).toContain('sendBreaking ends');
    expect(second.errors).toEqual([JSON.stringify({ msg: 'android morning edition failed', error: 'Error: made up' })]);
  });
});
