// KV access for the values the cron keeps (spec section 2):
//   "state": what the cron knows per source (validators, times, articles)
//   "feed":  the merged lists the API serves
//   "ai":    labels, embeddings and the Today brief, by article URL (#414)
// Only the cron writes these. Reads that fail to parse, or carry another schema
// version, count as missing, which makes the next cron run a full run (R5).

import { AI_VERSION, FEED_VERSION, STATE_VERSION, type AiStore, type Feed, type State } from './types.ts';
import type { Refresher } from './refresher.ts';

export interface Env {
  CACHE: KVNamespace;
  AI: Ai;
  ASSETS: Fetcher;
  API_LIMITER: RateLimit;
  READER_LIMITER: RateLimit;
  REFRESHER: DurableObjectNamespace<Refresher>;
  /** Signs reader photo addresses for /img (#423). A Worker secret; absent in tests. */
  PHOTO_KEY?: string;
  /** Sign-ups for the morning edition: 10 a minute per address (#435). */
  NOTIFY_LIMITER: RateLimit;
  /** Apple's push key (.p8 contents) for the morning edition (#435). A Worker secret; absent in tests. */
  APNS_KEY?: string;
  APNS_KEY_ID?: string;
  APNS_TEAM_ID?: string;
  /** The app's bundle id. */
  APNS_TOPIC?: string;
  /** Google's service account file, for alerts to Android phones (#426). A Worker secret; absent in tests. */
  FCM_SERVICE_ACCOUNT?: string;
  /** The breaking news bar (#487): outlets and importance. Vars, so a test can lower them. */
  BREAKING_MIN_OUTLETS?: string;
  BREAKING_MIN_IMPORTANCE?: string;
}

export const STATE_KEY = 'state';
export const FEED_KEY = 'feed';
export const AI_KEY = 'ai';

async function readJson<T extends { v: number }>(kv: KVNamespace, key: string, v: number): Promise<T | null> {
  try {
    const value = await kv.get<T>(key, { type: 'json' });
    return value && value.v === v ? value : null;
  } catch {
    return null;
  }
}

export const readState = (kv: KVNamespace) => readJson<State>(kv, STATE_KEY, STATE_VERSION);
export const readFeed = (kv: KVNamespace) => readJson<Feed>(kv, FEED_KEY, FEED_VERSION);
export const readAi = (kv: KVNamespace) => readJson<AiStore>(kv, AI_KEY, AI_VERSION);
