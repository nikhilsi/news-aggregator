const STORES = [
  {
    href: 'https://apps.apple.com/app/id6759177704',
    src: '/badges/app-store.svg',
    alt: 'Download on the App Store',
    width: 120,
  },
  {
    href: 'https://play.google.com/store/apps/details?id=com.omspark.clearnews',
    src: '/badges/google-play.png',
    alt: 'Get it on Google Play',
    width: 134,
  },
];

/** The official Apple and Google badges, linking to the apps. Served from this site. */
export default function AppBadges() {
  return (
    <span className="inline-flex flex-wrap items-center justify-center gap-3">
      {STORES.map(({ href, src, alt, width }) => (
        <a key={href} href={href} target="_blank" rel="noopener noreferrer" className="inline-block">
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src={src} alt={alt} width={width} height={40} className="h-10 w-auto" />
        </a>
      ))}
    </span>
  );
}
