import type { HostLobbyPlayerResponseAvatar } from '@/api/generated/models'

export type AvatarMetadata = {
  /** Player-facing character name for the Brainrot x MaxFlow roster. */
  label: string
  /** Funny 1-line bio shown on the Racer Pass and character select sheet. */
  tagline: string
  /** Short cheeky quips cycled when a player taps their own avatar in the lobby. */
  boops: readonly string[]
  /**
   * TODO: Rename `Avatar` enum keys in the backend (plus DB check constraint / migration
   * and `npm --prefix frontend run api:sync`) when ready to match these character names.
   */
  suggestedEnumKey: string
  /** Optional path under `public/` (e.g. `/avatars/circle.png`) to swap in custom artwork. */
  imageSrc?: string
}

export const AVATAR_METADATA: Record<HostLobbyPlayerResponseAvatar, AvatarMetadata> = {
  CIRCLE: {
    label: '6-7 Node',
    tagline: 'Always stuck somewhere between capacity 6 and 7.',
    boops: ['6-7!', 'Stuck at 6.5 flow', 'Do not check my residual'],
    suggestedEnumKey: 'SIX_SEVEN_NODE',
    imageSrc: '/avatars/circle.webp',
  },
  SQUARE: {
    label: 'Sigma Bottleneck',
    tagline: 'Meek edges fold. True bottlenecks hold.',
    boops: ['Locked in.', 'Zero leaks.', 'Respect the capacity.'],
    suggestedEnumKey: 'SIGMA_BOTTLENECK',
    imageSrc: '/avatars/square.webp',
  },
  TRIANGLE: {
    label: 'Mewing Sink',
    tagline: 'Zero words. Maximum intake.',
    boops: ['Shhh... absorbing flow', 'Silent max intake', 'Unbothered. Saturated.'],
    suggestedEnumKey: 'MEWING_SINK',
    imageSrc: '/avatars/triangle.webp',
  },
  DIAMOND: {
    label: 'Aura Source',
    tagline: 'Infinite supply, effortless aura.',
    boops: ['+1000 flow aura', 'Push it from S!', 'Source energy only'],
    suggestedEnumKey: 'AURA_SOURCE',
    imageSrc: '/avatars/diamond.webp',
  },
  PENTAGON: {
    label: 'Backward Gremlin',
    tagline: 'Lives to push flow the wrong way.',
    boops: ['Undo that edge!', 'Backward edge supremacy', 'Chaos in the residual'],
    suggestedEnumKey: 'BACKWARD_GREMLIN',
    imageSrc: '/avatars/pentagon.webp',
  },
  HEXAGON: {
    label: 'Locked-In Racer',
    tagline: 'No distractions. Pure augmenting paths.',
    boops: ['Eyes on the sink!', 'BFS speedrun mode', 'Zero wrong answers'],
    suggestedEnumKey: 'LOCKED_IN_RACER',
    imageSrc: '/avatars/hexagon.webp',
  },
  STAR: {
    label: 'Turbo Flow Star',
    tagline: 'Solves before the graph finishes loading.',
    boops: ['Speedrun incoming!', 'Full send from S to T', 'Catch me on the podium'],
    suggestedEnumKey: 'TURBO_FLOW_STAR',
    imageSrc: '/avatars/star.webp',
  },
  CROSS: {
    label: 'Min-Cut Goblin',
    tagline: 'Snips your favorite path in half.',
    boops: ['Snip snip!', 'Found your bottleneck', 'Your cut is exposed'],
    suggestedEnumKey: 'MIN_CUT_GOBLIN',
    imageSrc: '/avatars/cross.webp',
  },
}
