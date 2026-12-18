function Svg({ children, size = 18, className = "" }) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.85"
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden="true"
      className={
        className ? `pb-icon ${className}` : "pb-icon"
      }
    >
      {children}
    </svg>
  );
}

export function BoltIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M13 2 4 14h7l-1 8 9-12h-7l1-8Z" />
    </Svg>
  );
}

export function MapPinIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M12 21s-6-5.35-6-10a6 6 0 1 1 12 0c0 4.65-6 10-6 10Z" />
      <circle cx="12" cy="11" r="2.2" />
    </Svg>
  );
}

export function BatteryIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <rect x="2" y="7" width="17" height="10" rx="2" />
      <path d="M22 10v4" />
      <path d="M11 9.5 8.5 12h3l-1.5 2.5" />
    </Svg>
  );
}

export function BellIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9" />
      <path d="M10.3 21a1.94 1.94 0 0 0 3.4 0" />
    </Svg>
  );
}

export function UserIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <circle cx="12" cy="8" r="4" />
      <path d="M4 20a8 8 0 0 1 16 0" />
    </Svg>
  );
}

export function SunIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <circle cx="12" cy="12" r="4" />
      <path d="M12 2v2M12 20v2M4.93 4.93l1.41 1.41M17.66 17.66l1.41 1.41M2 12h2M20 12h2M6.34 17.66l-1.41 1.41M19.07 4.93l-1.41 1.41" />
    </Svg>
  );
}

export function MoonIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M20.35 15.35A8.5 8.5 0 0 1 8.65 3.65a8.5 8.5 0 1 0 11.7 11.7Z" />
    </Svg>
  );
}

export function MenuIcon({ size = 20, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M4 6h16M4 12h16M4 18h16" />
    </Svg>
  );
}

export function CloseIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M18 6 6 18M6 6l12 12" />
    </Svg>
  );
}

export function EyeIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6Z" />
      <circle cx="12" cy="12" r="2.5" />
    </Svg>
  );
}

export function EyeOffIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M9.88 9.88a3 3 0 1 0 4.24 4.24" />
      <path d="M10.73 5.08A10.43 10.43 0 0 1 12 5c6.5 0 10 7 10 7a13.16 13.16 0 0 1-1.67 2.68" />
      <path d="M6.61 6.61A13.52 13.52 0 0 0 2 12s3.5 7 10 7a9.74 9.74 0 0 0 5.39-1.61" />
      <path d="M2 2 22 22" />
    </Svg>
  );
}

export function ArrowRightIcon({
  size = 16,
  className = "",
}) {
  return (
    <Svg
      size={size}
      className={`icon-directional ${className}`.trim()}
    >
      <path d="M5 12h14M13 6l6 6-6 6" />
    </Svg>
  );
}

export function ArrowLeftIcon({
  size = 16,
  className = "",
}) {
  return (
    <Svg
      size={size}
      className={`icon-directional ${className}`.trim()}
    >
      <path d="M19 12H5M11 6l-6 6 6 6" />
    </Svg>
  );
}

export function CheckIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M5 12.5 9.5 17 19 7" />
    </Svg>
  );
}

export function SearchIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <circle cx="11" cy="11" r="7" />
      <path d="m20 20-3.5-3.5" />
    </Svg>
  );
}

export function CrosshairIcon({
  size = 18,
  className = "",
}) {
  return (
    <Svg size={size} className={className}>
      <circle cx="12" cy="12" r="7" />
      <circle cx="12" cy="12" r="2" />
      <path d="M12 2v3M12 19v3M2 12h3M19 12h3" />
    </Svg>
  );
}

export function PlusIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M12 5v14M5 12h14" />
    </Svg>
  );
}

export function MinusIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M5 12h14" />
    </Svg>
  );
}

export function LockIcon({ size = 20, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <rect x="4" y="11" width="16" height="10" rx="2" />
      <path d="M8 11V7a4 4 0 1 1 8 0v4" />
    </Svg>
  );
}

export function ReturnIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M9 14 4 9l5-5" />
      <path d="M4 9h10.5a5.5 5.5 0 0 1 0 11H11" />
    </Svg>
  );
}

export function UploadIcon({ size = 24, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M12 16V4M7 9l5-5 5 5" />
      <path d="M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2" />
    </Svg>
  );
}

export function LogOutIcon({ size = 16, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" />
      <path d="m16 17 5-5-5-5M21 12H9" />
    </Svg>
  );
}

export function ImageIcon({ size = 16, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <rect x="3" y="4" width="18" height="16" rx="2" />
      <circle cx="8.5" cy="9.5" r="1.5" />
      <path d="m21 16-5-5-6 6-2-2-5 5" />
    </Svg>
  );
}

export function ClockIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v5l3 2" />
    </Svg>
  );
}

export function ShieldIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M12 3 4 6v6c0 5 3.4 8.2 8 9 4.6-.8 8-4 8-9V6l-8-3Z" />
      <path d="m9 12 2 2 4-4" />
    </Svg>
  );
}

export function ChevronDownIcon({ size = 16, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="m6 9 6 6 6-6" />
    </Svg>
  );
}

export function ReceiptIcon({ size = 18, className = "" }) {
  return (
    <Svg size={size} className={className}>
      <path d="M6 3h12v18l-3-2-3 2-3-2-3 2V3Z" />
      <path d="M9 8h6M9 12h6" />
    </Svg>
  );
}
