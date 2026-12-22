/**
 * The element id for a form field, such as 'game-rounds-0-timeLimitMinutes' for
 * 'rounds.0.timeLimitMinutes'. The error summary links to these. A round's problem has no input
 * of its own, so its id is on the round's card.
 */
export function fieldId(name: string) {
  return `game-${name.replaceAll('.', '-')}`
}

export function errorId(name: string) {
  return `${fieldId(name)}-error`
}
