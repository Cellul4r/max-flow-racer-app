import type { HostLobbyPlayerResponseAvatar } from '@/api/generated/models'

export type AvatarMetadata = {
  /** Player-facing character name for the Brainrot x MaxFlow roster. */
  label: string
  /**
   * TODO: Rename `Avatar` enum keys in the backend (plus DB check constraint / migration
   * and `npm --prefix frontend run api:sync`) when ready to match these character names.
   */
  suggestedEnumKey: string
  /** Optional path under `public/` (e.g. `/avatars/circle.png`) to swap in custom artwork. */
  imageSrc?: string
}

export const AVATAR_METADATA: Record<HostLobbyPlayerResponseAvatar, AvatarMetadata> = {
  CIRCLE: { label: '6-7 Node', suggestedEnumKey: 'SIX_SEVEN_NODE', imageSrc: '/avatars/circle.webp' },
  SQUARE: { label: 'Sigma Bottleneck', suggestedEnumKey: 'SIGMA_BOTTLENECK', imageSrc: '/avatars/square.webp' },
  TRIANGLE: { label: 'Mewing Sink', suggestedEnumKey: 'MEWING_SINK', imageSrc: '/avatars/triangle.webp' },
  DIAMOND: { label: 'Aura Source', suggestedEnumKey: 'AURA_SOURCE', imageSrc: '/avatars/diamond.webp' },
  PENTAGON: { label: 'Backward Gremlin', suggestedEnumKey: 'BACKWARD_GREMLIN', imageSrc: '/avatars/pentagon.webp' },
  HEXAGON: { label: 'Locked-In Racer', suggestedEnumKey: 'LOCKED_IN_RACER', imageSrc: '/avatars/hexagon.webp' },
  STAR: { label: 'Turbo Flow Star', suggestedEnumKey: 'TURBO_FLOW_STAR', imageSrc: '/avatars/star.webp' },
  CROSS: { label: 'Min-Cut Goblin', suggestedEnumKey: 'MIN_CUT_GOBLIN', imageSrc: '/avatars/cross.webp' },
}
