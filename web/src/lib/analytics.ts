'use client';

/**
 * Google Analytics: six counts that say whether a reader got caught up without
 * wasted taps. The names, and what each one means, are in docs/analytics.md.
 * The apps use the same ones.
 *
 * It runs on getclearnews.com only, and not in Europe, where a site has to ask first.
 */

import { onNewVisit } from './visits';

const ID = 'G-E4EFWLZB1L';
const HOST = 'getclearnews.com';

/** Where a story was opened from. */
export type OpenedFrom = 'today' | 'coverage' | 'topics' | 'tab' | 'search' | 'link';

/** What is known about an opened story: never its headline or address. */
export interface StoryFacts {
  opened_from: OpenedFrom;
  outlet: string;
  topic?: string;
  /** Its place in the list, from 1. */
  position?: number;
  /** The tab it was opened in. */
  tab?: string;
}

/** What the list that opened it knows. The page adds the outlet and the tab. */
export type StoryPlace = Omit<StoryFacts, 'outlet' | 'tab'>;

interface Counts {
  today_open: object;
  story_open: StoryFacts;
  story_close: StoryFacts & { seconds: number; percent: number; read_minutes?: number };
  story_failed: StoryFacts & { reason: string };
  caught_up: { taps: number; stories_opened: number; seconds: number };
  tab_open: { tab: string };
}

declare global {
  interface Window {
    dataLayer?: unknown[];
  }
}

// Google's script reads the arguments object itself: an array in its place is ignored.
// eslint-disable-next-line @typescript-eslint/no-unused-vars
function gtag(..._args: unknown[]): void {
  // eslint-disable-next-line prefer-rest-params
  window.dataLayer?.push(arguments);
}

/* ── Time on screen ───────────────────────────────────────── */

let shownMs = 0;
let shownSince: number | null = null;

/** Seconds this page has been visible. Time in the background doesn't count. */
export function secondsOnScreen(): number {
  return (shownMs + (shownSince === null ? 0 : performance.now() - shownSince)) / 1000;
}

function watchScreen(): void {
  const update = () => {
    if (document.visibilityState === 'visible') {
      shownSince ??= performance.now();
    } else if (shownSince !== null) {
      shownMs += performance.now() - shownSince;
      shownSince = null;
    }
  };
  update();
  document.addEventListener('visibilitychange', update);
}

/* ── One visit ────────────────────────────────────────────── */

/** Kept for this browser tab, so a reload doesn't start the counts over. */
const VISIT = 'clearnews.visit';
const GAP_MS = 30 * 60e3;

const newVisit = () => ({ taps: 0, stories: 0, today: false, caughtUp: false, seconds: 0, at: 0 });
let visit = newVisit();
/** Where this page's part of the visit began, on the clock of secondsOnScreen(). */
let from = 0;

const visitSeconds = () => visit.seconds + secondsOnScreen() - from;

function saveVisit(): void {
  try {
    sessionStorage.setItem(VISIT, JSON.stringify({ ...visit, seconds: visitSeconds(), at: Date.now() }));
  } catch {
    // Storage off: a reload counts as a new visit.
  }
}

function loadVisit(): void {
  try {
    const kept = JSON.parse(sessionStorage.getItem(VISIT) ?? 'null') as typeof visit | null;
    if (kept && Date.now() - kept.at <= GAP_MS) visit = { ...newVisit(), ...kept };
  } catch {
    // As above.
  }
}

/* ── Counting ─────────────────────────────────────────────── */

/** Counting is never worth a broken page: whatever goes wrong in here ends here. */
function safely(work: () => void): void {
  try {
    work();
  } catch {
    // Not counted.
  }
}

/** The page's address without what follows the "?": a shared story has the article's address there. */
const pageAddress = () => window.location.origin + window.location.pathname;

let started = false;

/** Safe to call more than once: the layout does on every page, and so does each count. */
export function startAnalytics(): void {
  if (started) return;
  started = true;
  safely(() => {
    watchScreen();
    loadVisit();
    window.addEventListener('pagehide', saveVisit);
    onNewVisit(() => {
      visit = newVisit();
      from = secondsOnScreen();
    });
    // No time zone, no count: this throws.
    if (window.location.hostname !== HOST || inEurope(Intl.DateTimeFormat().resolvedOptions().timeZone)) return;
    window.dataLayer = [];
    // Before gtag('js') or Google's script passes over it (worker/scripts/count-walk.mjs shows what is sent).
    gtag('set', 'page_location', pageAddress());
    gtag('js', new Date());
    gtag('config', ID, { allow_google_signals: false, allow_ad_personalization_signals: false });
    const script = document.createElement('script');
    script.async = true;
    script.src = `https://www.googletagmanager.com/gtag/js?id=${ID}`;
    document.head.append(script);
  });
}

export function count<K extends keyof Counts>(name: K, facts: Counts[K]): void {
  startAnalytics();
  safely(() => {
    if (name === 'story_open' || name === 'story_close' || name === 'tab_open') visit.taps++;
    if (name === 'story_open') visit.stories++;
    gtag('event', name, { ...facts, page_location: pageAddress() });
  });
}

/** Today is on the screen. Once a visit, and not before a tab opened in the background is looked at. */
export function countToday(): void {
  startAnalytics();
  if (document.visibilityState !== 'visible') {
    document.addEventListener('visibilitychange', countToday, { once: true });
    return;
  }
  if (visit.today) return;
  visit.today = true;
  count('today_open', {});
}

/**
 * Counts when the reader gets to the "You're all caught up" line. Once a visit.
 * Returns what stops the watching.
 */
export function watchCaughtUp(line: Element): () => void {
  if (!('IntersectionObserver' in window)) return () => {};
  let first = true;
  const observer = new IntersectionObserver((entries) => {
    // On screen from the start, on a page that is scrolled down: a reload or a return visit
    // put it there, not the reader. It counts once they have been away from it.
    const leftThere = first && window.scrollY > 0;
    first = false;
    if (leftThere || visit.caughtUp || !entries.some((e) => e.isIntersecting)) return;
    visit.caughtUp = true;
    count('caught_up', { taps: visit.taps, stories_opened: visit.stories, seconds: Math.round(visitSeconds()) });
  });
  observer.observe(line);
  return () => observer.disconnect();
}

/* ── Europe ───────────────────────────────────────────────── */

/** A little wider than the EU: better one country too many. The Android app has a list too (Counting.kt). */
export function inEurope(timeZone: string): boolean {
  return timeZone.startsWith('Europe/') || EUROPE_ELSEWHERE.has(timeZone);
}

/** Places in the EU, Iceland and Norway whose time zones have other names, and the zone that says nothing. */
const EUROPE_ELSEWHERE = new Set([
  'Atlantic/Azores', 'Atlantic/Canary', 'Atlantic/Madeira', 'Atlantic/Reykjavik',
  'Arctic/Longyearbyen', 'Africa/Ceuta', 'Asia/Nicosia', 'Asia/Famagusta',
  'America/Cayenne', 'America/Guadeloupe', 'America/Marigot', 'America/Martinique',
  'Indian/Mayotte', 'Indian/Reunion', 'UTC', 'Etc/UTC', 'GMT',
]);
