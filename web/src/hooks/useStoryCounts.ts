'use client';

import { RefObject, useEffect, useRef } from 'react';
import { count, secondsOnScreen, StoryFacts } from '@/lib/analytics';
import { readMinutes } from '@/lib/reader';
import { ReaderResponse } from '@/lib/types';

/**
 * Counts one story in the reader: opened, failed or not, and closed with the time
 * on screen and how far down the reader got. `scroller` is what scrolls: the
 * reader overlay, or nothing on the /article page, where the page itself does.
 */
export function useStoryCounts(
  story: StoryFacts | null,
  reader: ReaderResponse | null,
  error: string,
  scroller?: RefObject<HTMLElement | null>,
): void {
  // The facts at opening: a later render doesn't make it another story.
  const facts = useRef(story);
  /** The lowest point seen and the full height, in pixels, once the text is there. */
  const seen = useRef({ depth: 0, height: 0 });
  const minutes = useRef<number | undefined>(undefined);

  useEffect(() => {
    const opened = facts.current;
    if (!opened) return;
    const from = secondsOnScreen();
    let closed = false;
    count('story_open', opened);
    const close = () => {
      if (closed) return;
      closed = true;
      const { depth, height } = seen.current;
      count('story_close', {
        ...opened,
        seconds: Math.round(secondsOnScreen() - from),
        percent: height ? Math.min(100, Math.round((depth / height) * 100)) : 0,
        read_minutes: minutes.current,
      });
    };
    window.addEventListener('pagehide', close);
    return () => {
      window.removeEventListener('pagehide', close);
      close();
    };
  }, []);

  useEffect(() => {
    if (!facts.current) return;
    if (error) count('story_failed', { ...facts.current, reason: error === 'timeout' ? 'timeout' : 'network' });
    else if (reader?.status === 'failed') count('story_failed', { ...facts.current, reason: reader.reason ?? 'unknown' });
    if (reader?.status !== 'ok') return;
    minutes.current = reader.word_count ? readMinutes(reader.word_count) : undefined;
    const box = scroller ? scroller.current : document.documentElement;
    if (!box) return;
    const look = () => {
      const s = seen.current;
      s.depth = Math.max(s.depth, box.scrollTop + box.clientHeight);
      s.height = box.scrollHeight;
    };
    look();
    const target = scroller ? box : window;
    target.addEventListener('scroll', look, { passive: true });
    return () => target.removeEventListener('scroll', look);
  }, [reader, error, scroller]);
}
