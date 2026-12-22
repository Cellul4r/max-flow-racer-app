import type { HostLobbyPlayerResponseAvatar } from '@/api/generated/models'
import { cn } from '@/lib/utils'
import { AVATAR_METADATA } from './avatarMetadata'

/**
 * Decorative player avatar mark matching the backend's 8 avatar keys.
 * Uses generalized Cobalt & Slate geometric SVGs until custom image assets are wired
 * via `AVATAR_METADATA[avatar].imageSrc`.
 */
export function PlayerAvatar({
  avatar,
  className,
}: {
  avatar: HostLobbyPlayerResponseAvatar
  className?: string
}) {
  const meta = AVATAR_METADATA[avatar]
  if (meta.imageSrc) {
    return (
      <img
        src={meta.imageSrc}
        alt=""
        aria-hidden="true"
        decoding="async"
        data-testid={`player-avatar-${avatar}`}
        className={cn('size-10 shrink-0 rounded-xl border border-border bg-[#F4F6FB] object-cover', className)}
      />
    )
  }

  return (
    <svg
      data-testid={`player-avatar-${avatar}`}
      aria-hidden="true"
      focusable="false"
      viewBox="0 0 40 40"
      fill="none"
      className={cn('size-10 shrink-0', className)}
    >
      <rect width="40" height="40" rx="10" fill="var(--accent)" />
      {renderShape(avatar)}
    </svg>
  )
}

function renderShape(avatar: HostLobbyPlayerResponseAvatar) {
  switch (avatar) {
    case 'CIRCLE':
      return (
        <>
          <circle cx="20" cy="20" r="10.5" fill="var(--primary)" stroke="var(--foreground)" strokeWidth="2" />
          <circle cx="16.5" cy="18.5" r="1.8" fill="#FFFFFF" />
          <circle cx="23.5" cy="18.5" r="1.8" fill="#FFFFFF" />
          <path d="M16 24c1.2 1.4 2.6 2 4 2s2.8-.6 4-2" stroke="#FFFFFF" strokeWidth="1.8" strokeLinecap="round" />
        </>
      )
    case 'SQUARE':
      return (
        <>
          <rect x="10" y="10" width="20" height="20" rx="4" fill="var(--primary)" stroke="var(--foreground)" strokeWidth="2" />
          <rect x="13" y="16" width="14" height="4.5" rx="2" fill="#0F172A" />
          <path d="M15.5 25.5h9" stroke="#FFFFFF" strokeWidth="1.8" strokeLinecap="round" />
        </>
      )
    case 'TRIANGLE':
      return (
        <>
          <path d="M20 8.5 31 29.5H9Z" fill="var(--foreground)" stroke="var(--foreground)" strokeWidth="2" strokeLinejoin="round" />
          <circle cx="17" cy="22" r="1.6" fill="#FFFFFF" />
          <circle cx="23" cy="22" r="1.6" fill="#FFFFFF" />
          <path d="M17.5 26h5" stroke="#F59E0B" strokeWidth="1.8" strokeLinecap="round" />
        </>
      )
    case 'DIAMOND':
      return (
        <>
          <path d="M20 7.5 32 20 20 32.5 8 20Z" fill="var(--primary)" stroke="var(--foreground)" strokeWidth="2" strokeLinejoin="round" />
          <circle cx="20" cy="20" r="3.6" fill="#F59E0B" stroke="#0F172A" strokeWidth="1.5" />
        </>
      )
    case 'PENTAGON':
      return (
        <>
          <path d="M20 8 31.5 16.5 27.2 30H12.8L8.5 16.5Z" fill="#F59E0B" stroke="var(--foreground)" strokeWidth="2" strokeLinejoin="round" />
          <circle cx="16.5" cy="19.5" r="2" fill="#FFFFFF" stroke="#0F172A" strokeWidth="1.4" />
          <circle cx="23.5" cy="19.5" r="1.6" fill="#FFFFFF" stroke="#0F172A" strokeWidth="1.4" />
          <path d="M16 25h8" stroke="#0F172A" strokeWidth="1.8" strokeLinecap="round" />
        </>
      )
    case 'HEXAGON':
      return (
        <>
          <path d="M14 9.5h12l6 10.5-6 10.5H14L8 20Z" fill="var(--primary)" stroke="var(--foreground)" strokeWidth="2" strokeLinejoin="round" />
          <rect x="12.5" y="16" width="6.5" height="5" rx="2" fill="#FFFFFF" stroke="#0F172A" strokeWidth="1.4" />
          <rect x="21" y="16" width="6.5" height="5" rx="2" fill="#FFFFFF" stroke="#0F172A" strokeWidth="1.4" />
          <path d="M16 25h8" stroke="#F59E0B" strokeWidth="1.8" strokeLinecap="round" />
        </>
      )
    case 'STAR':
      return (
        <>
          <path
            d="M20 7.5 23.6 15l8.1 1-6 5.6 1.6 8-7.3-4-7.3 4 1.6-8-6-5.6 8.1-1Z"
            fill="var(--primary)"
            stroke="var(--foreground)"
            strokeWidth="1.9"
            strokeLinejoin="round"
          />
          <circle cx="17.5" cy="19.5" r="1.4" fill="#FFFFFF" />
          <circle cx="22.5" cy="19.5" r="1.4" fill="#FFFFFF" />
        </>
      )
    case 'CROSS':
      return (
        <>
          <path
            d="M16 8h8v8h8v8h-8v8h-8v-8H8v-8h8Z"
            fill="var(--primary)"
            stroke="var(--foreground)"
            strokeWidth="2"
            strokeLinejoin="round"
          />
          <circle cx="20" cy="20" r="3" fill="#F59E0B" stroke="#0F172A" strokeWidth="1.4" />
        </>
      )
  }
}
