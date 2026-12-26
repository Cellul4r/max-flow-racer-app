import { useState } from 'react'

/** The latest non-null value, so a dialog keeps its words while it animates closed. */
export function useLastValue<T>(value: T | null): T | null {
  const [last, setLast] = useState(value)
  if (value !== null && value !== last) setLast(value)
  return value ?? last
}
