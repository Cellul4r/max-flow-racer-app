import type { ReactNode } from 'react'
import { cn } from '@/lib/utils'

/**
 * The panel a header's menu button opens. It lies over the page, so nothing underneath moves, and
 * dims the rest of the page; pressing there closes it, and so does moving focus out of the header.
 * The header must be positioned, with its own bar above the panel (`relative z-10`).
 */
export function HeaderMenu({ id, testId, className, onClose, children }: {
  id: string
  testId: string
  /** Hides the menu where the header has room for its contents, e.g. `md:hidden`. */
  className: string
  onClose: () => void
  children: ReactNode
}) {
  return (
    <div
      className={className}
      onBlur={event => {
        const next = event.relatedTarget
        if (next && !event.currentTarget.closest('header')?.contains(next)) onClose()
      }}
    >
      <div
        aria-hidden="true"
        data-testid="header-menu-scrim"
        onClick={onClose}
        className="fixed inset-x-0 top-14 bottom-0 bg-(--overlay) motion-safe:animate-in motion-safe:fade-in motion-safe:duration-200 sm:top-16"
      />
      <div
        id={id}
        data-testid={testId}
        className={cn(
          'absolute inset-x-0 top-full max-h-[calc(100dvh-4rem)] overflow-y-auto rounded-b-2xl border-t bg-card px-3 py-2 shadow-lg',
          'motion-safe:animate-in motion-safe:fade-in motion-safe:slide-in-from-top-4 motion-safe:duration-200',
        )}
      >
        {children}
      </div>
    </div>
  )
}
