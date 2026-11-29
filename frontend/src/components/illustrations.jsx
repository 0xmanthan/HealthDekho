// Custom SVG illustrations. Colours come from the --il-* variables in styles.css,
// so every drawing follows the light / dark theme automatically.

function Art({ viewBox, label, className = '', children }) {
  return (
    <svg className={`illus ${className}`.trim()} viewBox={viewBox} role="img" aria-label={label}>
      {children}
    </svg>
  );
}

const Shadow = ({ cx = 120, cy = 148, rx = 80 }) => (
  <ellipse cx={cx} cy={cy} rx={rx} ry="7" fill="var(--il-2)" opacity=".35" />
);

/** Login: shield with a heart and heartbeat line. */
export function ShieldArt({ className }) {
  return (
    <Art viewBox="0 0 400 300" label="A purple shield with a heart and a heartbeat line" className={className}>
      <defs>
        <linearGradient id="hdShield" x1="0" y1="0" x2="1" y2="1">
          <stop offset="0" stopColor="#8b5cf6" />
          <stop offset="1" stopColor="#4c1d95" />
        </linearGradient>
        <linearGradient id="hdShine" x1="0" y1="0" x2="0" y2="1">
          <stop offset="0" stopColor="#fff" stopOpacity=".35" />
          <stop offset="1" stopColor="#fff" stopOpacity="0" />
        </linearGradient>
      </defs>
      <ellipse cx="200" cy="278" rx="120" ry="12" fill="var(--il-2)" opacity=".3" />
      <circle cx="200" cy="140" r="118" fill="var(--il-3)" opacity=".55" />
      <circle cx="200" cy="140" r="86" fill="var(--il-4)" opacity=".7" />
      <g className="illus__float">
        <path d="M200 38 L292 72 V140 C292 202 252 238 200 262 C148 238 108 202 108 140 V72 Z" fill="url(#hdShield)" />
        <path d="M200 38 L292 72 V140 C292 160 288 176 281 190 C240 150 160 120 108 112 V72 Z" fill="url(#hdShine)" />
        <path d="M200 196 C160 170 146 150 146 130 C146 112 160 100 175 100 C186 100 195 106 200 116 C205 106 214 100 225 100 C240 100 254 112 254 130 C254 150 240 170 200 196 Z" fill="#fff" />
        <polyline points="150,146 178,146 188,124 202,168 214,138 222,146 250,146" fill="none" stroke="#6d28d9" strokeWidth="7" strokeLinecap="round" strokeLinejoin="round" />
      </g>
      <g fill="var(--il-1)">
        <path d="M58 70h8v-8h6v8h8v6h-8v8h-6v-8h-8z" opacity=".8" />
        <path d="M324 204h10v-10h7v10h10v7h-10v10h-7v-10h-10z" />
        <path d="M330 52h6v-6h4v6h6v4h-6v6h-4v-6h-6z" opacity=".6" />
      </g>
      <circle cx="70" cy="200" r="16" fill="#fff" stroke="var(--il-2)" strokeWidth="3" />
      <path d="M62 200l6 6 10-12" fill="none" stroke="var(--il-ok)" strokeWidth="3.5" strokeLinecap="round" strokeLinejoin="round" />
      <circle cx="320" cy="120" r="7" fill="var(--il-gold)" />
      <circle cx="90" cy="128" r="5" fill="var(--il-2)" />
    </Art>
  );
}

/** Sign-up: a family under an umbrella. */
export function FamilyArt({ className }) {
  return (
    <Art viewBox="0 0 240 160" label="A family of three under a purple umbrella in the rain" className={className}>
      <Shadow />
      <g fill="var(--il-2)" opacity=".7">
        <rect x="30" y="30" width="3" height="12" rx="1.5" />
        <rect x="52" y="12" width="3" height="12" rx="1.5" />
        <rect x="196" y="22" width="3" height="12" rx="1.5" />
        <rect x="214" y="50" width="3" height="12" rx="1.5" />
        <rect x="18" y="70" width="3" height="12" rx="1.5" />
      </g>
      <path d="M44 74 C50 30 190 30 196 74 C184 66 172 66 160 74 C148 66 132 66 120 74 C108 66 92 66 80 74 C68 66 56 66 44 74 Z" fill="var(--il-1)" />
      <path d="M120 34 C104 44 96 58 92 70 C100 66 110 66 120 74 Z" fill="#fff" opacity=".18" />
      <rect x="118.5" y="24" width="3" height="12" rx="1.5" fill="var(--il-0)" />
      <rect x="118.5" y="72" width="3" height="40" fill="var(--il-0)" />
      <circle cx="94" cy="94" r="11" fill="#f2c6a4" />
      <path d="M80 146 V122 C80 112 108 112 108 122 V146 Z" fill="var(--il-0)" />
      <circle cx="146" cy="94" r="11" fill="#c98f6a" />
      <path d="M132 146 V122 C132 112 160 112 160 122 V146 Z" fill="var(--il-2)" />
      <circle cx="120" cy="116" r="8" fill="#e8b48f" />
      <path d="M110 146 V134 C110 126 130 126 130 134 V146 Z" fill="var(--il-gold)" />
    </Art>
  );
}

/** Registration success: a policy document with an approved stamp. */
export function ApprovedArt({ className }) {
  return (
    <Art viewBox="0 0 240 160" label="A policy document with a green approved stamp" className={className}>
      <Shadow rx={70} />
      <rect x="76" y="20" width="96" height="124" rx="8" fill="var(--il-3)" transform="rotate(-6 124 82)" />
      <rect x="72" y="16" width="96" height="124" rx="8" fill="var(--il-paper)" stroke="var(--il-3)" strokeWidth="2" />
      <rect x="86" y="32" width="40" height="8" rx="4" fill="var(--il-1)" />
      <g fill="var(--il-3)">
        <rect x="86" y="50" width="68" height="5" rx="2.5" />
        <rect x="86" y="62" width="58" height="5" rx="2.5" />
        <rect x="86" y="74" width="64" height="5" rx="2.5" />
        <rect x="86" y="86" width="44" height="5" rx="2.5" />
      </g>
      <path d="M86 118 c8 -10 14 6 22 -4 s10 4 16 0" fill="none" stroke="var(--il-2)" strokeWidth="2.5" strokeLinecap="round" />
      <circle cx="160" cy="116" r="24" fill="var(--il-ok)" />
      <circle cx="160" cy="116" r="18" fill="none" stroke="#fff" strokeWidth="2" strokeDasharray="3 3" />
      <path d="M150 116l7 7 13-14" fill="none" stroke="#fff" strokeWidth="4" strokeLinecap="round" strokeLinejoin="round" />
    </Art>
  );
}

/** Payments: a calendar with a ticked due date and a stack of coins. */
export function PaymentsArt({ className }) {
  const cells = [[64, 62], [88, 62], [112, 62], [136, 62], [64, 84], [112, 84], [136, 84], [64, 106], [88, 106]];
  return (
    <Art viewBox="0 0 240 160" label="A calendar with a ticked due date beside a stack of rupee coins" className={className}>
      <Shadow />
      <rect x="52" y="28" width="110" height="112" rx="10" fill="var(--il-paper)" stroke="var(--il-3)" strokeWidth="2" />
      <path d="M52 38 a10 10 0 0 1 10 -10 h90 a10 10 0 0 1 10 10 v14 h-110 z" fill="var(--il-1)" />
      <rect x="74" y="18" width="6" height="18" rx="3" fill="var(--il-0)" />
      <rect x="134" y="18" width="6" height="18" rx="3" fill="var(--il-0)" />
      <g fill="var(--il-3)">
        {cells.map(([x, y]) => (
          <rect key={`${x}-${y}`} x={x} y={y} width="18" height="14" rx="3" />
        ))}
      </g>
      <rect x="88" y="84" width="18" height="14" rx="3" fill="var(--il-1)" />
      <path d="M92 91l3 3 6-6" fill="none" stroke="#fff" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" />
      <ellipse cx="182" cy="134" rx="26" ry="8" fill="var(--il-gold-dark)" />
      {[122, 108, 94].map((y, i) => (
        <g key={y}>
          <rect x="156" y={y} width="52" height="12" fill="var(--il-gold-dark)" />
          <ellipse cx="182" cy={y} rx="26" ry="8" fill={i === 2 ? '#fcd34d' : 'var(--il-gold)'} />
        </g>
      ))}
      <text x="182" y="98" textAnchor="middle" fontSize="11" fontWeight="800" fill="#8a5a00">₹</text>
    </Art>
  );
}

/** Search: a magnifying glass over a stack of policy cards. */
export function SearchArt({ className }) {
  return (
    <Art viewBox="0 0 240 160" label="A magnifying glass over a stack of policy cards" className={className}>
      <Shadow />
      <rect x="40" y="70" width="110" height="64" rx="8" fill="var(--il-3)" />
      <rect x="48" y="58" width="110" height="64" rx="8" fill="var(--il-2)" />
      <rect x="56" y="46" width="110" height="64" rx="8" fill="var(--il-paper)" stroke="var(--il-3)" strokeWidth="2" />
      <rect x="68" y="58" width="22" height="22" rx="5" fill="var(--il-1)" />
      <path d="M79 63v12M73 69h12" stroke="#fff" strokeWidth="3" strokeLinecap="round" />
      <rect x="98" y="60" width="54" height="6" rx="3" fill="var(--il-1)" />
      <rect x="98" y="72" width="40" height="5" rx="2.5" fill="var(--il-3)" />
      <rect x="68" y="90" width="84" height="5" rx="2.5" fill="var(--il-3)" />
      <circle cx="168" cy="88" r="30" fill="#fff" fillOpacity=".55" stroke="var(--il-0)" strokeWidth="8" />
      <path d="M152 76 a20 20 0 0 1 18 -8" fill="none" stroke="#fff" strokeWidth="4" strokeLinecap="round" />
      <path d="M190 110 l22 22" stroke="var(--il-0)" strokeWidth="12" strokeLinecap="round" />
    </Art>
  );
}

/** Recommendations: three product cards, the middle one raised and starred. */
export function RecommendArt({ className }) {
  return (
    <Art viewBox="0 0 240 160" label="Three product cards with the middle one raised and starred" className={className}>
      <Shadow rx={90} />
      <rect x="26" y="62" width="58" height="76" rx="8" fill="var(--il-paper)" stroke="var(--il-3)" strokeWidth="2" />
      <rect x="156" y="62" width="58" height="76" rx="8" fill="var(--il-paper)" stroke="var(--il-3)" strokeWidth="2" />
      <g fill="var(--il-3)">
        <rect x="36" y="76" width="38" height="6" rx="3" />
        <rect x="36" y="90" width="28" height="5" rx="2.5" />
        <rect x="166" y="76" width="38" height="6" rx="3" />
        <rect x="166" y="90" width="28" height="5" rx="2.5" />
      </g>
      <rect x="86" y="40" width="68" height="96" rx="10" fill="var(--il-1)" />
      <path d="M120 56 l6 12 13 2 -9.5 9 2.5 13 -12 -6.5 -12 6.5 2.5 -13 -9.5 -9 13 -2 z" fill="var(--il-gold)" />
      <rect x="98" y="104" width="44" height="6" rx="3" fill="#fff" />
      <rect x="104" y="116" width="32" height="5" rx="2.5" fill="#fff" opacity=".6" />
      <path d="M184 18 q3 12 14 14 q-11 3 -14 14 q-3 -11 -14 -14 q11 -2 14 -14 z" fill="var(--il-1)" />
      <path d="M54 28 q2 7 8 8 q-6 2 -8 8 q-2 -6 -8 -8 q6 -1 8 -8 z" fill="var(--il-2)" />
    </Art>
  );
}

/** Dashboard empty state: an open, empty folder with a plus badge. */
export function EmptyFolderArt({ className }) {
  return (
    <Art viewBox="0 0 240 160" label="An empty folder with a plus badge" className={className}>
      <Shadow />
      <path d="M54 48 a8 8 0 0 1 8 -8 h34 l12 12 h70 a8 8 0 0 1 8 8 v70 a8 8 0 0 1 -8 8 h-116 a8 8 0 0 1 -8 -8 z" fill="var(--il-0)" />
      <rect x="68" y="56" width="104" height="60" rx="5" fill="var(--il-paper)" transform="rotate(-4 120 86)" />
      <path d="M46 76 a8 8 0 0 1 8 -8 h132 a8 8 0 0 1 8 8 l-8 54 a8 8 0 0 1 -8 7 h-116 a8 8 0 0 1 -8 -7 z" fill="var(--il-1)" />
      <path d="M46 76 a8 8 0 0 1 8 -8 h132 a8 8 0 0 1 8 8 l-2 12 h-144 z" fill="#fff" opacity=".12" />
      <circle cx="184" cy="54" r="18" fill="var(--il-gold)" />
      <path d="M184 45v18M175 54h18" stroke="#fff" strokeWidth="4" strokeLinecap="round" />
    </Art>
  );
}
