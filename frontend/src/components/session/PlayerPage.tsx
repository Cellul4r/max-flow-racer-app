import type { ReactNode } from 'react'
import { BrandMark } from '@/components/layout/BrandLogo'
import { ThemeToggle } from '@/components/layout/ThemeToggle'

/** A player's page in a game: its bar, the messages below it, and what is going on. A running round has a bar of its own. */
export function PlayerPage({ title, tools, notices, children }: {
  /** The game's title, once it is known. */
  title?: string
  tools?: ReactNode
  /** The host is away, or the connection is lost. */
  notices?: ReactNode
  children: ReactNode
}) {
  return (
    <div className="flex min-h-dvh flex-col">
      <title>{title ? `${title} · MaxFlow Racer` : 'Lobby · MaxFlow Racer'}</title>
      <header className="sticky top-0 z-20 flex h-14 items-center justify-between gap-3 border-b bg-card px-3 sm:h-16 sm:px-6">
        <div className="flex min-w-0 items-center gap-3">
          <BrandMark className="h-6 shrink-0 sm:h-8" />
          <p className="truncate text-sm font-semibold sm:text-base">{title ?? 'MaxFlow Racer'}</p>
        </div>
        <div className="flex shrink-0 items-center gap-1">
          {tools}
          <ThemeToggle />
        </div>
      </header>
      {notices}
      <main className="lobby-grid flex flex-1 flex-col">{children}</main>
    </div>
  )
}
