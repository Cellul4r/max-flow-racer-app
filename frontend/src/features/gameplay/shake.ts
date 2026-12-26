import { prefersLessMotion } from '@/lib/reducedMotion'

/** Right away, unlike the form's own setFocus: that waits, and then an iPhone keeps its keyboard closed. */
export function focusField(form: HTMLFormElement | null, name: string) {
  const field = form?.elements.namedItem(name) as HTMLInputElement | null
  field?.focus()
  return field
}

/**
 * Something was refused: a few pixels left and right, once. Only for what the player is told anyway,
 * so a wrong Challenge move that was saved never shakes (FR-075).
 */
export function shake(element: HTMLElement | null) {
  if (!element?.animate || prefersLessMotion()) return
  element.animate({ transform: ['none', 'translateX(-6px)', 'translateX(5px)', 'translateX(-3px)', 'none'], easing: 'ease-in-out' }, 300)
}
