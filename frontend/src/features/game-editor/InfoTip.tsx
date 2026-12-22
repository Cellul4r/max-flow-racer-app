import { useEffect, useRef, useState, type ReactNode } from 'react'
import { Info } from 'lucide-react'
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/popover'

/**
 * An "i" button that opens a short explanation. Opens on click, tap or Enter rather than hover,
 * so it works on touch screens and from the keyboard; Escape closes it and returns focus.
 * It closes once the "i" scrolls out of view, since the text only makes sense beside its setting.
 */
export function InfoTip({ label, children }: { label: string; children: ReactNode }) {
  const [open, setOpen] = useState(false)
  const trigger = useRef<HTMLButtonElement>(null)
  // Closed by scrolling: focus stays put, as moving it back to the "i" would scroll the page back up.
  const scrolledAway = useRef(false)

  useEffect(() => {
    const button = trigger.current
    if (!open || !button) return
    // The sticky header covers the top of the window; the page's scroll-padding-top is how much.
    const hidden = getComputedStyle(document.documentElement).scrollPaddingTop
    const top = hidden.endsWith('px') ? hidden : '0px'
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) return
      scrolledAway.current = true
      setOpen(false)
    }, { rootMargin: `-${top} 0px 0px 0px` })
    observer.observe(button)
    return () => observer.disconnect()
  }, [open])

  return (
    <Popover open={open} onOpenChange={setOpen}>
      <PopoverTrigger
        ref={trigger}
        aria-label={label}
        className="relative inline-flex size-7 shrink-0 items-center justify-center rounded-full text-muted-foreground outline-none after:absolute after:-inset-2 hover:bg-muted hover:text-foreground focus-visible:ring-3 focus-visible:ring-ring/50 data-[state=open]:bg-muted data-[state=open]:text-foreground"
      >
        <Info aria-hidden className="size-4" />
      </PopoverTrigger>
      <PopoverContent
        aria-label={label}
        align="start"
        className="w-80 text-sm leading-relaxed"
        onCloseAutoFocus={event => {
          if (!scrolledAway.current) return
          scrolledAway.current = false
          event.preventDefault()
        }}
      >
        {children}
      </PopoverContent>
    </Popover>
  )
}
