import { SectionLink } from './section-link';

export const studioAddress = {
  street: 'ул. Щорса, 8Д',
  place: 'ТЦ «Атлас», 2 этаж',
  city: 'Белгород',
  mapUrl: 'https://yandex.ru/maps/?text=' + encodeURIComponent('Белгород, улица Щорса, 8Д'),
} as const;

function PinIcon({ size = 18 }: { size?: number }) {
  return (
    <svg
      className="studio-pin"
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.8"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
    >
      <path d="M12 21s-6.5-5.6-6.5-11A6.5 6.5 0 0 1 18.5 10c0 5.4-6.5 11-6.5 11Z" />
      <circle cx="12" cy="10" r="2.3" />
    </svg>
  );
}

/** Compact two-line address for the pinned header and the mobile menu. */
export function HeaderAddress({
  className,
  onSelect,
}: {
  className: string;
  onSelect?: () => void;
}) {
  return (
    <SectionLink className={className} to="/#contacts" onSelect={onSelect}>
      <PinIcon />
      <span className="studio-address-lines">
        <span className="studio-sr">Адрес студии: </span>
        <span className="studio-address-street">{studioAddress.street}</span>
        <span className="studio-sr">, </span>
        <span className="studio-address-place">{studioAddress.place}</span>
      </span>
    </SectionLink>
  );
}

/** Address card for the contacts section. */
export function ContactAddress() {
  return (
    <div className="landing-contact-place">
      <span className="landing-contact-pin">
        <PinIcon size={24} />
      </span>
      <div>
        <p className="landing-contact-label">Адрес студии</p>
        <address>
          <span className="landing-contact-street">
            {studioAddress.street}, {studioAddress.city}
          </span>
          <span className="landing-contact-hint">{studioAddress.place}</span>
        </address>
        <a
          className="landing-inline-link landing-contact-map"
          href={studioAddress.mapUrl}
          target="_blank"
          rel="noopener noreferrer"
        >
          Открыть на Яндекс{' '}
          <span className="landing-contact-map-tail">
            Картах<span aria-hidden="true"> ↗</span>
          </span>
          <span className="studio-sr"> (откроется в новой вкладке)</span>
        </a>
      </div>
    </div>
  );
}
