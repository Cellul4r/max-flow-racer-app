import { useEffect, useId, useRef, useState } from 'react'
import { useLocation } from 'react-router'

/** A header menu for narrow screens: closes on Escape (returning focus to its button) and on navigation. */
export function useCollapsibleMenu() {
  const { pathname } = useLocation()
  const [openAtPath, setOpenAtPath] = useState<string | null>(null)
  const menuId = useId()
  const buttonRef = useRef<HTMLButtonElement>(null)
  const open = openAtPath === pathname

  useEffect(() => {
    if (!open) return
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return
      setOpenAtPath(null)
      buttonRef.current?.focus()
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [open])

  return {
    open,
    menuId,
    buttonRef,
    toggle: () => setOpenAtPath(open ? null : pathname),
    close: () => setOpenAtPath(null),
  }
}
