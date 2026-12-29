// Firebase Cloud Messaging, Google's push service, for the Android app (#426). HTTP v1,
// with a login token bought from Google with the service account's key.
// Design: docs/android-spec.md section 11.2.

export const FCM_HOST = 'https://fcm.googleapis.com';
export const LOGIN_URL = 'https://oauth2.googleapis.com/token';
const SCOPE = 'https://www.googleapis.com/auth/firebase.messaging';
/** Per request to Google, the login included. */
export const FCM_TIMEOUT_MS = 10_000;
/** A login lasts an hour; a new one is fetched this long before it ends. */
const LOGIN_SPARE_MS = 5 * 60e3;
/** A phone that was off all morning doesn't get a stale edition at noon. As on iPhone. */
const TTL = '7200s';

export interface FcmConfig {
  projectId: string;
  /** The service account's address and private key (PKCS#8 PEM). */
  email: string;
  key: string;
  keyId: string;
}

/** The FCM_SERVICE_ACCOUNT secret, the JSON file as Google gives it. Null when it isn't set or isn't one. */
export function fcmConfig(secret: string | undefined): FcmConfig | null {
  if (!secret) return null;
  try {
    const f = JSON.parse(secret) as Record<string, unknown>;
    const { project_id: projectId, client_email: email, private_key: key, private_key_id: keyId } = f;
    if (typeof projectId !== 'string' || typeof email !== 'string' || typeof key !== 'string' || typeof keyId !== 'string') return null;
    return { projectId, email, key, keyId };
  } catch {
    return null;
  }
}

export type Kind = 'morning' | 'breaking';

export interface Alert {
  title: string;
  body: string;
  /** The story, opened in the reader when tapped. Without it a tap opens Today. */
  url?: string;
}

/** One message. The channel and the tag are the ids the app uses (AlertKind in Alerts.kt). */
export function fcmMessage(fid: string, kind: Kind, alert: Alert): object {
  return {
    message: {
      fid,
      notification: { title: alert.title, body: alert.body },
      data: { kind, ...(alert.url ? { url: alert.url } : {}) },
      // High, or a sleeping phone gets it late. A newer alert of a kind replaces the older one, by its tag.
      android: { priority: 'HIGH', ttl: TTL, notification: { channel_id: kind, tag: kind } },
    },
  };
}

const enc = new TextEncoder();
const base64url = (bytes: Uint8Array) => btoa(String.fromCharCode(...bytes)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

/** What the service account signs to ask for a login: RS256, valid an hour. */
export async function signRequest(cfg: FcmConfig, now: number): Promise<string> {
  const body = cfg.key.replace(/-----(BEGIN|END) PRIVATE KEY-----/g, '').replace(/\s+/g, '');
  const der = Uint8Array.from(atob(body), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey('pkcs8', der, { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' }, false, ['sign']);
  const iat = Math.floor(now / 1000);
  const head = base64url(enc.encode(JSON.stringify({ alg: 'RS256', typ: 'JWT', kid: cfg.keyId })));
  const claims = base64url(enc.encode(JSON.stringify({ iss: cfg.email, scope: SCOPE, aud: LOGIN_URL, iat, exp: iat + 3600 })));
  const sig = await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, enc.encode(`${head}.${claims}`));
  return `${head}.${claims}.${base64url(new Uint8Array(sig))}`;
}

/** The login token, kept in SQLite until 5 minutes before it ends. Throws when Google gives none. */
export async function fcmLogin(sql: SqlStorage, cfg: FcmConfig, now: number, renew = false): Promise<string> {
  const kept = sql.exec('SELECT key_id, token, ends_at FROM android_login WHERE id = 1').toArray()[0];
  if (!renew && kept && kept.key_id === cfg.keyId && Number(kept.ends_at) - LOGIN_SPARE_MS > now) return String(kept.token);
  const res = await fetch(LOGIN_URL, {
    method: 'POST',
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion: await signRequest(cfg, now) }),
    // Workers reject 'error'.
    redirect: 'manual',
    signal: AbortSignal.timeout(FCM_TIMEOUT_MS),
  });
  const answer = (await res.json().catch(() => ({}))) as { access_token?: unknown; expires_in?: unknown; error?: unknown };
  if (res.status !== 200 || typeof answer.access_token !== 'string') throw new Error(`login ${res.status} ${String(answer.error ?? '')}`.trim());
  const lasts = typeof answer.expires_in === 'number' ? answer.expires_in : 3600;
  sql.exec('INSERT OR REPLACE INTO android_login (id, key_id, token, ends_at) VALUES (1, ?, ?, ?)', cfg.keyId, answer.access_token, now + lasts * 1000);
  return answer.access_token;
}

export interface FcmAnswer {
  /** HTTP status, or 0 when the request failed or timed out. */
  status: number;
  /** Firebase's own word for it (UNREGISTERED), or Google's general one (INVALID_ARGUMENT). */
  reason: string | null;
  /** The error carries Firebase's own detail, not only Google's general one. */
  fromFirebase?: boolean;
  /** The parts of the message Google names as wrong. */
  fields?: string[];
}

export async function sendFcm(cfg: FcmConfig, login: string, message: object): Promise<FcmAnswer> {
  try {
    const res = await fetch(`${FCM_HOST}/v1/projects/${encodeURIComponent(cfg.projectId)}/messages:send`, {
      method: 'POST',
      headers: { authorization: `Bearer ${login}`, 'content-type': 'application/json' },
      body: JSON.stringify(message),
      redirect: 'manual',
      signal: AbortSignal.timeout(FCM_TIMEOUT_MS),
    });
    if (res.status === 200) {
      await res.body?.cancel();
      return { status: 200, reason: null };
    }
    return { status: res.status, ...readError(await res.json().catch(() => null)) };
  } catch (e) {
    return { status: 0, reason: String(e).slice(0, 120) };
  }
}

interface ErrorBody {
  error?: { status?: string; details?: { errorCode?: string; fieldViolations?: { field?: string }[] }[] };
}

function readError(body: unknown): Pick<FcmAnswer, 'reason' | 'fromFirebase' | 'fields'> {
  const error = (body as ErrorBody | null)?.error;
  const details = Array.isArray(error?.details) ? error.details : [];
  const own = details.find((d) => typeof d?.errorCode === 'string')?.errorCode;
  return {
    reason: own ?? error?.status ?? null,
    fromFirebase: own !== undefined,
    fields: details.flatMap((d) => (Array.isArray(d?.fieldViolations) ? d.fieldViolations : [])).flatMap((v) => (v?.field ? [v.field] : [])),
  };
}

/** 'gone' is Google's word about one phone. 'bad id' may be our own mistake, so it is judged with the rest of the run. */
export type FcmAction = 'delivered' | 'gone' | 'bad id' | 'relogin' | 'setup' | 'retry' | 'unknown';

/** What the sender does with each of Google's answers (the table in section 11.2). */
export function classifyFcm(a: FcmAnswer): FcmAction {
  if (a.status === 200) return 'delivered';
  // Google may have delivered, and a lost alert beats a doubled one.
  if (a.status === 0) return 'unknown';
  if (a.status === 404 && a.reason === 'UNREGISTERED') return 'gone';
  if (a.status === 403 && a.reason === 'SENDER_ID_MISMATCH') return 'bad id';
  if (a.status === 400) {
    const fields = a.fields ?? [];
    if (fields.some((f) => f === 'message.fid')) return 'bad id';
    if (a.fromFirebase && !fields.length) return 'bad id';
    return 'setup';
  }
  if (a.status === 401) return 'relogin';
  if (a.status === 429 || a.status >= 500) return 'retry';
  return 'setup';
}
