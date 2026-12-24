import type { Graph } from '@/api/generated/models'
import { network } from './network'

// Loaded in development only: a production build drops the import and the examples with it.
const examples = import.meta.env.DEV ? await import('@/test/networks') : undefined

/**
 * The network the playground opens with. In development /playground?network=easy, medium or hard opens
 * an example of that size, until the playground can open any network itself (WEB-7f).
 */
export function openedNetwork(name: string | null): Graph {
  if (name === 'easy') return examples?.easyGraph ?? network
  if (name === 'medium') return examples?.mediumGraph ?? network
  if (name === 'hard') return examples?.hardGraph ?? network
  return network
}
