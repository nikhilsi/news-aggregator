// Runs the feed refresh from Western North America.
//
// Cron runs execute in whatever data center Cloudflare picks (seen on Nov 1,
// 2026: DFW, IAD, HKG, MAD, MEL, NRT, OTP), and some publishers block or
// throttle by region: The Seattle Times answered 403 from HKG, OTP and NRT.
// Placement hints do not apply to cron runs, but a Durable Object created with
// a location hint stays in that region, and its fetches leave from there, as
// the droplet's did from San Francisco. The cron only calls this object.
//
// Since #435 it also keeps the morning edition's device list in its own SQLite
// storage and sends the editions (src/notify/).

import { DurableObject } from 'cloudflare:workers';
import { runCron, type RunSummary } from './cron.ts';
import type { ApnsConfig } from './notify/apns.ts';
import { createTables, signUp, type SignUp, type SignUpResult } from './notify/devices.ts';
import { DEFAULT_RULE, runBreaking, type BreakingRule, type StoryLog } from './notify/breaking.ts';
import { runMorning, type MorningSummary } from './notify/morning.ts';
import {
  countAndroid,
  createAndroidTables,
  runAndroidBreaking,
  runAndroidMorning,
  signUpAndroid,
  WARN_ANDROID,
  type AndroidSummary,
} from './notify/android.ts';
import { fcmConfig } from './notify/fcm.ts';
import { readFeed, type Env } from './store.ts';

/** The Apple settings, or null when the key isn't set (tests, local dev). */
export function apnsConfig(env: Env): ApnsConfig | null {
  return env.APNS_KEY && env.APNS_KEY_ID && env.APNS_TEAM_ID && env.APNS_TOPIC
    ? { key: env.APNS_KEY, keyId: env.APNS_KEY_ID, teamId: env.APNS_TEAM_ID, topic: env.APNS_TOPIC }
    : null;
}

/** The breaking news bar from the vars, or the default. */
export function breakingRule(env: Env): BreakingRule {
  const num = (v: string | undefined, d: number) => (v && /^\d+$/.test(v) ? Number(v) : d);
  return {
    minOutlets: num(env.BREAKING_MIN_OUTLETS, DEFAULT_RULE.minOutlets),
    minImportance: num(env.BREAKING_MIN_IMPORTANCE, DEFAULT_RULE.minImportance),
  };
}

export class Refresher extends DurableObject<Env> {
  private tablesReady = false;
  private androidTablesReady = false;

  async refresh(): Promise<RunSummary> {
    return runCron(this.env);
  }

  /** Made on first use by the notification calls, so nothing here can touch the feed refresh. */
  private sql(): SqlStorage {
    if (!this.tablesReady) {
      createTables(this.ctx.storage);
      this.tablesReady = true;
    }
    return this.ctx.storage.sql;
  }

  /** The app's whole notification state; replaces the device's row (#435). */
  signUp(s: SignUp): SignUpResult {
    return signUp(this.sql(), s, Date.now());
  }

  /** One minute of morning editions (#435). Logs only when a device was due. */
  async sendMorning(): Promise<MorningSummary | null> {
    const summary = await runMorning(this.sql(), apnsConfig(this.env), () => readFeed(this.env.CACHE));
    if (summary) {
      const line = JSON.stringify({ msg: 'morning edition', ...summary });
      const bad =
        summary.stopped?.startsWith('setup') ||
        summary.skipped === 'apns not configured' ||
        (summary.sent === 0 && summary.failures.length > 0);
      if (bad) console.error(line);
      else console.log(line);
    }
    return summary;
  }

  /** One minute of breaking news (#487). Logs a line per story decided this minute. */
  async sendBreaking(): Promise<StoryLog[]> {
    const rule = breakingRule(this.env);
    const logs = await runBreaking(this.sql(), apnsConfig(this.env), await readFeed(this.env.CACHE), rule);
    for (const log of logs) {
      const line = JSON.stringify({ msg: 'breaking story', rule, ...log });
      const d = log.devices;
      const bad = !!d && (d.stopped?.startsWith('setup') || d.stopped === 'apns not configured' || (d.sent === 0 && d.failures.length > 0));
      if (bad) console.error(line);
      else console.log(line);
    }
    return logs;
  }

  // Android phones (#426, docs/android-spec.md 11.2): their own tables, made by their own
  // calls, so an error here can't reach the iPhone's.

  private androidSql(): SqlStorage {
    if (!this.androidTablesReady) {
      createAndroidTables(this.ctx.storage.sql);
      this.androidTablesReady = true;
    }
    return this.ctx.storage.sql;
  }

  signUpAndroid(s: SignUp): SignUpResult {
    const result = signUpAndroid(this.androidSql(), s, Date.now());
    const phones = countAndroid(this.androidSql());
    if (phones >= WARN_ANDROID) console.warn(JSON.stringify({ msg: 'android device list filling up', phones }));
    return result;
  }

  /** One minute of morning editions. Logs only when a phone was due. */
  async sendAndroidMorning(): Promise<void> {
    const s = await runAndroidMorning(this.androidSql(), fcmConfig(this.env.FCM_SERVICE_ACCOUNT), () => readFeed(this.env.CACHE));
    if (s) logAndroid('android morning edition', s);
  }

  /** One minute of breaking news. Logs only stories that had a phone to go to. */
  async sendAndroidBreaking(): Promise<void> {
    const feed = await readFeed(this.env.CACHE);
    const stories = await runAndroidBreaking(this.androidSql(), fcmConfig(this.env.FCM_SERVICE_ACCOUNT), feed, breakingRule(this.env));
    for (const s of stories) logAndroid('android breaking story', s);
  }
}

function logAndroid(msg: string, s: AndroidSummary): void {
  const line = JSON.stringify({ msg, ...s });
  const bad = s.stopped?.startsWith('setup') || s.skipped === 'fcm not configured' || (s.sent === 0 && s.failures.length > 0);
  if (bad) console.error(line);
  else console.log(line);
}

/** The single refresher, created (once) in Western North America. */
export function refresher(env: Env) {
  return env.REFRESHER.get(env.REFRESHER.idFromName('feeds'), { locationHint: 'wnam' });
}
