#!/usr/bin/env node
// Walks the local site like a reader on a phone and prints every count Google Analytics
// would get (docs/analytics.md). Nothing reaches Google Analytics: a stand-in on this Mac answers for it.
//   scripts/dev.sh start && node scripts/count-walk.mjs        ("raw" after it prints the whole requests)
// Exits 1 when the counts aren't the ones expected, or when a page's address has more than its path.
// The browser is told that getclearnews.com is the local Worker, since the site counts only there.

import { execFileSync, spawn } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { createServer } from 'node:https';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const PORT = 9333;
const STAND_IN = 9443;
const profile = mkdtempSync(join(tmpdir(), 'clearnews-walk-'));
const counts = [];
const scripts = [];
const blocked = [];

const [keyFile, certFile] = ['key.pem', 'cert.pem'].map((f) => join(profile, f));
execFileSync('openssl', ['req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-days', '1', '-subj', '/CN=stand-in', '-keyout', keyFile, '-out', certFile], { stdio: 'ignore' });
const google = createServer({ key: readFileSync(keyFile), cert: readFileSync(certFile) }, (req, res) => {
  let body = '';
  req.on('data', (d) => (body += d));
  req.on('end', () => {
    if (req.url.startsWith('/g/collect')) note(req.url, body);
    res.writeHead(204, { 'access-control-allow-origin': req.headers.origin ?? '*', 'access-control-allow-credentials': 'true' });
    res.end();
  });
}).listen(STAND_IN, '127.0.0.1');

const chrome = spawn(
  '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
  [
    '--headless=new',
    `--remote-debugging-port=${PORT}`,
    `--user-data-dir=${profile}`,
    '--disable-features=HttpsUpgrades,HttpsFirstBalancedModeAutoEnable',
    '--ignore-certificate-errors',
    `--host-resolver-rules=MAP getclearnews.com 127.0.0.1:8787, MAP *.google-analytics.com 127.0.0.1:${STAND_IN}, MAP *.google.com 127.0.0.1:${STAND_IN}`,
    'about:blank',
  ],
  { stdio: 'ignore' },
);
const wait = (ms) => new Promise((r) => setTimeout(r, ms));

try {
  let page;
  for (let i = 0; i < 60 && !page; i++) {
    await wait(250);
    page = await fetch(`http://127.0.0.1:${PORT}/json`).then((r) => r.json()).then((l) => l.find((x) => x.type === 'page')).catch(() => null);
  }
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((r) => (ws.onopen = r));
  let id = 0;
  const waiting = new Map();
  ws.onmessage = (m) => {
    const d = JSON.parse(m.data);
    if (d.id) return waiting.get(d.id)?.(d.result ?? d.error);
    if (d.method === 'Network.requestWillBeSent' && d.params.request.url.includes('googletagmanager.com/gtag/js')) scripts.push(d.params.request.url);
    if (d.method === 'Log.entryAdded' && /Content Security Policy/.test(d.params.entry.text)) blocked.push(d.params.entry.text.slice(0, 160));
  };
  const cdp = (method, params = {}) => new Promise((r) => { waiting.set(++id, r); ws.send(JSON.stringify({ id, method, params })); });
  const js = async (expression) => (await cdp('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true })).result?.value;
  const until = async (expression, what) => {
    for (let i = 0; i < 60; i++) { if (await js(expression)) return; await wait(250); }
    throw new Error(`never saw: ${what}`);
  };
  const open = async (path) => { await cdp('Page.navigate', { url: `http://getclearnews.com${path}` }); await wait(500); };
  const DIALOG = `document.querySelector('[role=dialog]')`;
  /** Opens a story, waits for its text (or its failure), goes `down` the page (0 to 1), stays, and closes it. */
  const read = async (click, down, stay) => {
    await js(click);
    await until(`!!${DIALOG} && !${DIALOG}.querySelector('.animate-pulse')`, 'the story');
    await js(`${DIALOG}.scrollTo(0, ${DIALOG}.scrollHeight * ${down})`);
    await wait(stay);
    await js(`${DIALOG}.querySelector('button').click()`);
    await until(`!${DIALOG}`, 'the story closed');
  };

  await cdp('Network.enable');
  await cdp('Log.enable');
  await cdp('Emulation.setDeviceMetricsOverride', { width: 390, height: 800, deviceScaleFactor: 2, mobile: true });

  console.log('Seattle: Today, two stories, the end, a tab, a search, a shared story, one that fails');
  await cdp('Emulation.setTimezoneOverride', { timezoneId: 'America/Los_Angeles' });
  await open('/');
  await until(`document.querySelectorAll('main ol > li').length > 5`, 'Today');
  await read(`document.querySelectorAll('main ol > li h2 button')[0].click()`, 0, 2000);
  await read(`document.querySelectorAll('main ol > li h2 button')[2].click()`, 1, 3000);
  await js(`[...document.querySelectorAll('p')].find((p) => p.textContent.includes('all caught up')).scrollIntoView()`);
  await wait(500);
  await js(`[...document.querySelectorAll('[role=tab]')].find((t) => t.textContent === 'Space').click()`);
  await until(`document.querySelectorAll('main article').length > 3 && !document.querySelector('main ol')`, 'the Space tab');
  await read(`document.querySelectorAll('main article > button')[1].click()`, 0.5, 1000);
  await js(`(() => { const i = document.querySelector('header input'); Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set.call(i, 'the'); i.dispatchEvent(new Event('input', { bubbles: true })); })()`);
  await wait(2500);
  await read(`document.querySelectorAll('main article > button')[0].click()`, 0, 500);
  const shared = await js(`fetch('/api/v1/articles?category=space').then((r) => r.json()).then((d) => d.articles[0].url)`);
  await open(`/article?url=${encodeURIComponent(shared)}`);
  await until(`!document.querySelector('.animate-pulse')`, 'the shared story');
  await wait(1000);
  await open('/article?url=https%3A%2F%2Fexample.com%2F');
  await until(`!document.querySelector('.animate-pulse')`, 'the story that fails');
  await open('/about');
  await until(`performance.getEntriesByType('resource').some((r) => r.name.includes('/g/collect'))`, "the About page's count");
  const STORY = ['story_open', 'story_close'];
  report([
    'page_view', 'today_open', ...STORY, ...STORY, 'caught_up', 'tab_open', ...STORY, ...STORY,
    'page_view', ...STORY, 'page_view', 'story_open', 'story_failed', 'story_close', 'page_view',
  ]);

  console.log('\nThe same visit: Today again, left at the end, a reload. Then back after 31 minutes, and to the end again');
  const LINE = `[...document.querySelectorAll('p')].find((p) => p.textContent.includes('all caught up'))`;
  await open('/');
  await until(`document.querySelectorAll('main ol > li').length > 5`, 'Today');
  await js(`${LINE}.scrollIntoView()`);
  await wait(500);
  await cdp('Page.reload');
  await wait(500);
  await until(`document.querySelectorAll('main ol > li').length > 5`, 'Today again');
  await js(`${LINE}.scrollIntoView()`);
  await wait(500);
  // What the page sees when it is shown again after a long time away.
  await js(`localStorage.setItem('clearnews.lastSeen', Date.now() - 31 * 60e3); document.dispatchEvent(new Event('visibilitychange'))`);
  await wait(1500);
  await js(`window.scrollTo(0, 0)`);
  await wait(500);
  await js(`${LINE}.scrollIntoView()`);
  await wait(500);
  await cdp('Page.navigate', { url: 'about:blank' });
  await wait(1000);
  // The seconds show that it counted when the reader got there, not at once because the page was left there.
  report(['page_view', 'page_view', 'today_open', 'caught_up taps=0 stories_opened=0 seconds=[1-9]']);

  console.log('\nParis: the same first page, and nothing may be counted');
  await cdp('Emulation.setTimezoneOverride', { timezoneId: 'Europe/Paris' });
  await cdp('Network.clearBrowserCookies');
  await open('/');
  await until(`document.querySelectorAll('main ol > li').length > 5`, 'Today');
  await wait(1500);
  await cdp('Page.navigate', { url: 'about:blank' });
  await wait(1000);
  report([]);
  ws.close();
} finally {
  chrome.kill();
  google.close();
  google.closeAllConnections();
  await wait(500);
  rmSync(profile, { recursive: true, force: true });
}

/** One request can carry several counts, one a line. */
function note(path, body) {
  if (process.argv.includes('raw')) console.log(path, body);
  const shared = new URL(path, 'https://stand-in').searchParams;
  for (const line of body.trim().split(/\r?\n/)) {
    const all = new Map([...shared, ...new URLSearchParams(line)]);
    const facts = [...all].filter(([k]) => /^epn?\./.test(k)).map(([k, v]) => `${k.replace(/^epn?\./, '')}=${v}`);
    counts.push(`${all.get('en')} ${facts.join(' ')}  [page ${all.get('dl')}]`);
  }
}

function report(expected) {
  console.log(`Google's script loaded: ${scripts.length}. Counts: ${counts.length}. Stopped by our own headers: ${blocked.length}`);
  for (const line of [...counts, ...blocked]) console.log(`  ${line}`);
  const wrong = [
    !(counts.length === expected.length && expected.every((e, i) => new RegExp(`^${e}`).test(counts[i]))) && `expected: ${expected.join(', ') || 'nothing'}`,
    counts.some((c) => /\[page [^\]]*\?/.test(c)) && 'a page address has more than its path',
    blocked.length > 0 && 'our own headers stopped something',
    !expected.length && scripts.length > 0 && "Google's script loaded",
  ].filter(Boolean);
  console.log(wrong.length ? `  WRONG: ${wrong.join('; ')}` : '  as expected');
  if (wrong.length) process.exitCode = 1;
  for (const list of [counts, scripts, blocked]) list.length = 0;
}
