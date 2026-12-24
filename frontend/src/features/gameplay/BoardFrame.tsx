import { useState } from 'react'
import type { CSSProperties, ReactNode } from 'react'
import { Menu } from 'lucide-react'
import { Link } from 'react-router'
import { BrandMark } from '@/components/layout/BrandLogo'
import { Button } from '@/components/ui/button'
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/popover'
import { cn } from '@/lib/utils'
import { useKeyboardSpace } from './useKeyboardSpace'

/**
 * The page around a network to play on, as large as the window: a bar, the network, and the editor.
 * On a phone the editor is a sheet at the bottom. It grows over the network, which keeps its place,
 * and stays above the keyboard. From a tablet's width on, it is a column beside the network.
 */
export function BoardFrame({ title, mode, timer, menu, tools, moves, board, legend, editor, more, half = false }: {
  /** Where the player is, such as 'Playground': in the bar and in the browser's tab. */
  title: string
  /** Shown in a phone's bar, where the switch has no room. */
  mode: string
  timer?: ReactNode
  /** Phones: what the menu holds. Gets a function that closes it. */
  menu: (close: () => void) => ReactNode
  /** Computers: the same things, in the bar. */
  tools: ReactNode
  /** Phones: the button that opens the moves. */
  moves: ReactNode
  board: ReactNode
  /** Under the network on a computer, behind "Edges" on a phone. */
  legend: ReactNode
  editor: ReactNode
  /** Computers: what follows the editor in its column. */
  more: ReactNode
  /** Phones: the sheet takes the lower half, and the network fits above it. */
  half?: boolean
}) {
  const [menuOpen, setMenuOpen] = useState(false)
  const { above, below } = useKeyboardSpace()

  return (
    <div
      data-board-page
      style={{ '--above': `${above}px`, '--below': `${below}px` } as CSSProperties}
      className="flex h-dvh min-h-112 flex-col overflow-hidden bg-card"
    >
      <title>{`${title} · MaxFlow Racer`}</title>
      <header className="group/bar relative z-20 flex h-12 shrink-0 items-center gap-1 border-b bg-card px-1 max-md:translate-y-(--above) md:h-16 md:gap-2 md:px-4 lg:px-6">
        <Popover open={menuOpen} onOpenChange={setMenuOpen}>
          <PopoverTrigger asChild>
            <Button type="button" variant="ghost" size="icon" className="size-11 md:hidden" aria-label="Menu"><Menu aria-hidden className="size-5" /></Button>
          </PopoverTrigger>
          <PopoverContent align="start" className="w-64 gap-1 p-2 md:hidden">{menu(() => setMenuOpen(false))}</PopoverContent>
        </Popover>
        <Link
          to="/"
          aria-label="MaxFlow Racer home"
          className="hidden min-h-11 shrink-0 items-center gap-2 rounded-md text-lg font-semibold tracking-tight outline-none hover:text-primary focus-visible:ring-3 focus-visible:ring-ring/50 md:inline-flex"
        >
          <BrandMark className="h-8" />
          <span className="max-lg:hidden">MaxFlow <span className="font-bold text-primary">Racer</span></span>
        </Link>
        <span aria-hidden className="hidden h-5 w-px shrink-0 bg-border md:block" />
        {/* The narrowest phones have no room for a timer beside it. */}
        <h1 className="shrink-0 text-[15px] leading-5 font-semibold whitespace-nowrap max-[359px]:group-has-[[data-testid=timer]:not(:empty)]/bar:sr-only md:text-base md:font-medium md:text-muted-foreground">{title}</h1>
        <div data-testid="timer" className="flex min-w-0 flex-1 justify-center text-lg font-semibold tabular-nums md:text-2xl">{timer}</div>
        <span className="px-1 text-sm font-medium text-muted-foreground md:hidden">{mode}</span>
        <div className="md:hidden">{moves}</div>
        <div className="hidden items-center gap-1 md:flex lg:gap-2">{tools}</div>
      </header>

      <main className="relative flex min-h-0 flex-1">
        {/* bottom-25 is the height of the editor's small first step, so that one covers nothing. */}
        <div className={cn('flex min-w-0 flex-1 flex-col max-md:absolute max-md:inset-x-0 max-md:top-0', half ? 'max-md:bottom-1/2' : 'max-md:bottom-25')}>
          <div className="relative min-h-0 flex-1">
            {board}
            <Popover>
              <PopoverTrigger asChild>
                <Button type="button" variant="outline" className="absolute top-2 left-2 h-11 border-border px-3 font-semibold shadow-sm md:hidden">Edges</Button>
              </PopoverTrigger>
              <PopoverContent align="start" className="w-auto gap-1 px-4 py-2 md:hidden">{legend}</PopoverContent>
            </Popover>
          </div>
          <div className="hidden min-h-12 shrink-0 flex-wrap items-center gap-x-5 border-t px-4 md:flex lg:px-6">{legend}</div>
        </div>
        <div
          className={cn(
            'z-10 flex flex-col max-md:absolute max-md:inset-x-0 max-md:bottom-(--below) max-md:max-h-[calc(100%-var(--above)-var(--below))] md:w-90 md:shrink-0 md:overflow-y-auto md:border-l',
            half && 'max-md:h-1/2 max-md:overflow-y-auto max-md:overscroll-contain max-md:border-t max-md:bg-card',
          )}
        >
          {editor}
          <div className="hidden md:block">{more}</div>
        </div>
      </main>
    </div>
  )
}
