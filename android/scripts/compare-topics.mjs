#!/usr/bin/env node
// Compares the topic sections the Android app would show with the website's rules, on production's stories.
//   cd android/ClearNews && ./gradlew testDebugUnitTest --tests '*LiveTest' -Plive=true --rerun
//   node ../scripts/compare-topics.mjs
// The loop below is copied from web/src/components/TopicSections.tsx. A new edition or story in the seconds between
// the two reads can differ; run both again then.
import { readFileSync } from 'node:fs';

const PER_SECTION = 4;
const FETCH_SIZE = 15;
const topics = ['ai', 'physical_ai', 'space', 'local', 'india', 'finance'];
const get = async (q) => (await fetch(`https://getclearnews.com/api/v1/articles?${q}`)).json();
const today = (await get('per_page=20')).articles;
const lists = Object.fromEntries(await Promise.all(topics.map(async (id) => [id, (await get(`category=${id}&per_page=${FETCH_SIZE}`)).articles])));

const seen = new Set(today.flatMap((a) => [a.url, ...(a.coverage ?? []).map((c) => c.url)]));
const web = topics.map((id) => {
  const rows = lists[id].filter((a) => !seen.has(a.url) && !(a.coverage ?? []).some((c) => seen.has(c.url))).slice(0, PER_SECTION);
  for (const a of rows) {
    seen.add(a.url);
    for (const c of a.coverage ?? []) seen.add(c.url);
  }
  return `${id}=${rows.map((a) => a.url).join(',')}`;
});

const report = new URL('../ClearNews/app/build/test-results/testDebugUnitTest/TEST-com.omspark.clearnews.data.LiveTest.xml', import.meta.url);
const app = readFileSync(report, 'utf8').match(/sections: (.*)/)?.[1].replaceAll('&amp;', '&').split('|');
if (!app) throw new Error('Run LiveTest first.');
let same = true;
web.forEach((w, i) => {
  if (w === app[i]) return;
  same = false;
  console.log(`differs:\n  website ${w}\n  app     ${app[i]}`);
});
console.log(same ? `the same: ${web.length} sections, ${web.join().split('http').length - 1} stories` : 'not the same');
process.exit(same ? 0 : 1);
