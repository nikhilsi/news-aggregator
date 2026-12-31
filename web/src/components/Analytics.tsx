'use client';

import { useEffect } from 'react';
import { startAnalytics } from '@/lib/analytics';

/** Starts the counting (lib/analytics.ts) on every page. Shows nothing. */
export default function Analytics() {
  useEffect(startAnalytics, []);
  return null;
}
