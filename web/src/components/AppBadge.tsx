/**
 * Apple's official badge, linking to the iPhone app. Served from this site.
 * When the Android app is on Google Play, its badge goes next to it and the
 * "coming soon" words go (here, TodayView, the footer and the About page).
 */
export default function AppBadge({ className = 'h-10' }: { className?: string }) {
  return (
    <a
      href="https://apps.apple.com/app/id6759177704"
      target="_blank"
      rel="noopener noreferrer"
      className="inline-block"
    >
      {/* eslint-disable-next-line @next/next/no-img-element */}
      <img src="/badges/app-store.svg" alt="Download on the App Store" width={120} height={40} className={`${className} w-auto`} />
    </a>
  );
}
