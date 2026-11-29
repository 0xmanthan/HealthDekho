/**
 * Animated user icon shown before the customer's name in the top bar:
 * a person in a white circle, a slowly turning ring around it, a gentle "breathing" bob,
 * and a green dot for "logged in". Motion stops for users who ask for reduced motion.
 */
export default function UserAvatar({ name }) {
  return (
    <span className="avatar" title={name ? `Logged in as ${name}` : 'Logged in'} aria-hidden="true">
      <span className="avatar__ring" />
      <span className="avatar__face">
        <svg viewBox="0 0 24 24" width="20" height="20">
          <g className="avatar__person">
            <circle cx="12" cy="8.5" r="4" fill="currentColor" />
            <path d="M4.5 20.5c0-4.1 3.4-6.5 7.5-6.5s7.5 2.4 7.5 6.5" fill="currentColor" />
          </g>
        </svg>
      </span>
      <span className="avatar__status" />
    </span>
  );
}
