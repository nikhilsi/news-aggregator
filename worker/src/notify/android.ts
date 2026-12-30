// The morning edition and breaking news for Android (#426). The rules (when a phone is
// due, quiet hours, which stories break, the wording) are the iPhone's own functions.
// The device list, the record of sent stories and the sending are separate, so nothing
// here can change or hold up what iPhones get. Design: docs/android-spec.md section 11.2.

import { BRIEF_MAX_AGE_MS } from '../ai/brief.ts';
import type { Feed } from '../types.ts';
import { breakingDue, breakingPayload, DAY_END_MIN, findStories, STORY_WINDOW_MS, type BreakingRule, type Story } from './breaking.ts';
import { DEVICES_TABLE, isDue, localMinutes, minutesPast, RETRY_MS, signUp, WINDOW_MIN, type Device, type SignUp, type SignUpResult } from './devices.ts';
import { classifyFcm, fcmLogin, fcmMessage, KEEP_S, sendFcm, type Alert, type FcmConfig, type Kind } from './fcm.ts';
import { morningPayload } from './morning.ts';

/** Most Android phones the list holds, and where the log starts to warn. */
export const MAX_ANDROID = 10_000;
export const WARN_ANDROID = 8_000;
/** No new sends after this long in one run. */
export const ANDROID_BUDGET_MS = 40_000;
/** Sends at a time. A Worker holds up to six connections. */
const AT_ONCE = 5;
/** Stories are remembered this long, so one never alerts twice. */
const REMEMBER_MS = 3 * 24 * 60 * 60e3;
/** This many phones called bad for one reason, and most of the run, are likely our mistake: they are kept. */
const GUARD_MIN = 2;
const GUARD_SHARE = 0.8;

export function createAndroidTables(sql: SqlStorage): void {
  sql.exec(DEVICES_TABLE('android_devices'));
  sql.exec('CREATE TABLE IF NOT EXISTS android_breaking_stories (url TEXT PRIMARY KEY, at INTEGER NOT NULL)');
  sql.exec('CREATE TABLE IF NOT EXISTS android_login (id INTEGER PRIMARY KEY, key_id TEXT NOT NULL, token TEXT NOT NULL, ends_at INTEGER NOT NULL)');
}

export function signUpAndroid(sql: SqlStorage, s: SignUp, now: number): SignUpResult {
  return signUp(sql, s, now, { table: 'android_devices', max: MAX_ANDROID });
}

export function countAndroid(sql: SqlStorage): number {
  return Number(sql.exec('SELECT COUNT(*) AS n FROM android_devices').one().n);
}

export interface AndroidSummary {
  due: number;
  sent: number;
  removed: number;
  retry: number;
  /** Why nothing was sent. */
  skipped?: string;
  /** Why sending stopped early. */
  stopped?: string;
  failures: { token: string; status: number; reason: string | null }[];
}

const phones = (sql: SqlStorage) => sql.exec('SELECT * FROM android_devices').toArray() as unknown as Device[];

/** One minute of morning editions. Null when no phone was due (nothing to log). */
export async function runAndroidMorning(
  sql: SqlStorage,
  cfg: FcmConfig | null,
  readFeed: () => Promise<Feed | null>,
  now = Date.now(),
  budgetMs = ANDROID_BUDGET_MS,
): Promise<AndroidSummary | null> {
  const due = phones(sql).filter((d) => isDue(d, now));
  if (!due.length) return null;
  const feed = await readFeed();
  const payload = feed?.brief_at && now - feed.brief_at <= BRIEF_MAX_AGE_MS ? morningPayload(feed) : null;
  if (!payload) return { ...nothing(due), skipped: 'no fresh brief' };
  if (!cfg) return { ...nothing(due), skipped: NO_KEY };
  // Before any phone is claimed: without a login nothing is marked, and the next minute tries again.
  const login = await Login.open(sql, cfg, now);
  if ('stopped' in login) return { ...nothing(due), ...login };
  return deliver(sql, login, 'morning', { ...payload.aps.alert, url: payload.url }, due, now, Date.now() + budgetMs);
}

export interface AndroidStoryLog extends AndroidSummary {
  outlets: number;
  source: string;
  title: string;
  url: string;
}

/** One minute of breaking news. A line per story that had a phone to go to; the iPhone's log has every decision. */
export async function runAndroidBreaking(
  sql: SqlStorage,
  cfg: FcmConfig | null,
  feed: Feed | null,
  rule: BreakingRule,
  now = Date.now(),
  budgetMs = ANDROID_BUDGET_MS,
): Promise<AndroidStoryLog[]> {
  if (!feed) return [];
  sql.exec('DELETE FROM android_breaking_stories WHERE at < ?', now - REMEMBER_MS);
  const addresses = (s: Story) => [s.key, ...s.urls];
  const known = (s: Story) =>
    addresses(s).some((u) => sql.exec('SELECT 1 FROM android_breaking_stories WHERE url = ?', u).toArray().length > 0);

  const logs: AndroidStoryLog[] = [];
  let login: Login | null = null;
  const deadline = Date.now() + budgetMs;
  for (const story of findStories(feed, rule, now)) {
    if (known(story)) continue;
    const breaking = story.firstAt !== null && now - story.firstAt <= STORY_WINDOW_MS;
    // Labels come a minute or two after an article: wait for them before ruling the story out.
    if (breaking && !story.pick && story.labeled < story.members) continue;
    const due = breaking && story.pick ? phones(sql).filter((d) => breakingDue(d, now)) : [];
    const line = (s: AndroidSummary): AndroidStoryLog => {
      const pick = story.pick!;
      return { outlets: story.outlets, source: pick.source_name, title: pick.title, url: pick.url, ...s };
    };
    if (due.length && cfg && !login) {
      // Before the story is marked as sent: without a login it is still there for the next minute.
      const opened = await Login.open(sql, cfg, now);
      if ('stopped' in opened) return [...logs, line({ ...nothing(due), ...opened })];
      login = opened;
    }
    // Decided once, before anything is sent.
    for (const u of addresses(story)) sql.exec('INSERT OR REPLACE INTO android_breaking_stories (url, at) VALUES (?, ?)', u, now);
    if (!due.length) continue;
    if (!login) {
      logs.push(line({ ...nothing(due), skipped: NO_KEY }));
      continue;
    }
    const payload = breakingPayload(story.outlets, story.pick!);
    const summary = await deliver(sql, login, 'breaking', { ...payload.aps.alert, url: payload.url }, due, now, deadline);
    logs.push(line(summary));
    // Whatever stopped this one would stop the next. That one is not marked, so the next minute has it.
    if (summary.stopped) break;
  }
  return logs;
}

const NO_KEY = 'fcm not configured';

/** Google's login for one run. It is renewed at most once, whoever needs it first. */
class Login {
  private renewed = false;
  private constructor(
    private readonly sql: SqlStorage,
    readonly cfg: FcmConfig,
    private readonly now: number,
    public token: Promise<string>,
  ) {}

  static async open(sql: SqlStorage, cfg: FcmConfig, now: number): Promise<Login | { stopped: string }> {
    try {
      return new Login(sql, cfg, now, Promise.resolve(await fcmLogin(sql, cfg, now)));
    } catch (e) {
      return { stopped: loginFailed(e) };
    }
  }

  renew(): void {
    if (this.renewed) return;
    this.renewed = true;
    this.token = fcmLogin(this.sql, this.cfg, this.now, true);
    // Whoever waits for it handles its failure; with no one waiting it is not an error of its own.
    this.token.catch(() => {});
  }
}

const loginFailed = (e: unknown) => `setup: ${String(e).slice(0, 120)}`;

const nothing = (due: Device[]): AndroidSummary => ({ due: due.length, sent: 0, removed: 0, retry: 0, failures: [] });

/**
 * Marks a phone as sent before its send, only if its row is as it was read: an overlapping
 * run, or a reader who turned it off meanwhile, makes this a no-op. A crash or a deploy in
 * the middle then loses an alert, never doubles it.
 */
function claim(sql: SqlStorage, kind: Kind, d: Device, now: number): boolean {
  const done =
    kind === 'morning'
      ? sql.exec(
          'UPDATE android_devices SET sent_at = ?, retry_at = NULL WHERE token = ? AND sent_at IS ? AND retry_at IS ? AND morning = ?',
          now, d.token, d.sent_at, d.retry_at, d.morning,
        )
      : sql.exec(
          'UPDATE android_devices SET breaking_at = ? WHERE token = ? AND breaking = 1 AND breaking_at IS ?',
          now, d.token, d.breaking_at,
        );
  return done.rowsWritten > 0;
}

/**
 * Not the phone's fault: its alert isn't used up. A morning edition is tried again in 15
 * minutes, while still inside its hour. A breaking story isn't: it was this minute's.
 */
function putBack(sql: SqlStorage, kind: Kind, d: Device, now: number): boolean {
  if (kind === 'breaking') {
    sql.exec('UPDATE android_devices SET breaking_at = ? WHERE token = ?', d.breaking_at, d.token);
    return false;
  }
  if (minutesPast({ tz: d.tz, morning: d.morning as number }, now) + RETRY_MS / 60e3 > WINDOW_MIN) return false;
  sql.exec('UPDATE android_devices SET sent_at = ?, retry_at = ? WHERE token = ?', d.sent_at, now + RETRY_MS, d.token);
  return true;
}

/** How long Google keeps an alert for a phone that is off, in seconds. Breaking news stops at 10 PM on the phone's clock. */
const keepFor = (kind: Kind, d: Device, now: number) =>
  kind === 'breaking' ? Math.min(KEEP_S, (DAY_END_MIN - localMinutes(d.tz, now)) * 60) : KEEP_S;

/** Sends one alert to every due phone, five at a time. */
async function deliver(
  sql: SqlStorage,
  login: Login,
  kind: Kind,
  alert: Alert,
  due: Device[],
  now: number,
  deadline: number,
): Promise<AndroidSummary> {
  const out = nothing(due);
  const bad: { d: Device; reason: string }[] = [];
  let judged = 0;
  let next = 0;

  /** Not if the phone signed up again since it was read. */
  const remove = (d: Device) => {
    out.removed += sql.exec('DELETE FROM android_devices WHERE token = ? AND updated_at = ?', d.token, d.updated_at).rowsWritten ? 1 : 0;
  };
  const one = async (d: Device) => {
    // The login first: a renewal that fails must not use up this phone's alert.
    let token: string;
    try {
      token = await login.token;
    } catch (e) {
      out.stopped ??= loginFailed(e);
      return;
    }
    if (out.stopped || !claim(sql, kind, d, now)) return;
    judged++;
    const message = fcmMessage(d.token, kind, alert, keepFor(kind, d, now));
    let answer = await sendFcm(login.cfg, token, message);
    if (classifyFcm(answer) === 'relogin') {
      login.renew();
      try {
        const newer = await login.token;
        if (newer !== token) answer = await sendFcm(login.cfg, newer, message);
      } catch (e) {
        answer = { status: 401, reason: String(e).slice(0, 120) };
      }
    }
    const action = classifyFcm(answer);
    if (action === 'delivered') {
      sql.exec('UPDATE android_devices SET delivered_at = ? WHERE token = ?', now, d.token);
      out.sent++;
      return;
    }
    out.failures.push({ token: d.token.slice(0, 8), status: answer.status, reason: answer.reason });
    if (action === 'gone') {
      // An uninstall says nothing about our setup, so it doesn't count toward the share below.
      judged--;
      remove(d);
    } else if (action === 'bad id') {
      bad.push({ d, reason: `${answer.status} ${answer.reason}` });
    } else if (action === 'unknown') {
      out.stopped ??= `connection: ${answer.reason}`;
    } else {
      if (putBack(sql, kind, d, now)) out.retry++;
      if (action !== 'retry') out.stopped = `setup: ${answer.status} ${answer.reason}`;
    }
  };
  const worker = async () => {
    while (next < due.length && !out.stopped) {
      if (Date.now() >= deadline) out.stopped = 'time budget';
      else await one(due[next++]);
    }
  };
  await Promise.all(Array.from({ length: AT_ONCE }, worker));

  for (const reason of new Set(bad.map((b) => b.reason))) {
    const alike = bad.filter((b) => b.reason === reason);
    if (alike.length >= GUARD_MIN && alike.length / judged > GUARD_SHARE) out.stopped = `most failed alike: ${reason}; phones kept`;
    else for (const { d } of alike) remove(d);
  }
  return out;
}
