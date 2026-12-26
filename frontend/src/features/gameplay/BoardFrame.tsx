import { useState } from 'react'
import type { CSSProperties, ReactNode } from 'react'
import { Menu } from 'lucide-react'
import { Link } from 'react-router'
import { BrandMark } from '@/components/layout/BrandLogo'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import { Button } from '@/components/ui/button'
import { Popover, PopoverContent, PopoverTrigger } from '@/components/ui/popover'
import { cn } from '@/lib/utils'
import { useKeyboardSpace } from './useKeyboardSpace'

/**
 * The page around a network to play on, as large as the window: a bar, the network, and the editor.
 * On a phone the editor is a sheet at the bottom. It grows over the network, which keeps its place,
 * and stays above the keyboard. From a tablet's width on, it is a column beside the network.
 */
export function BoardFrame({ title, longTitle, mode, timer, notice, menu, tools, moves, board, legend, editor, more, tall = false }: {
  /** Where the player is, such as 'Playground': in the bar and in the browser's tab. */
  title: string
  /** From a tablet's width on, in place of the short one. */
  longTitle?: string
  /** Shown in a phone's bar, where the switch has no room, and in every bar of a real round. */
  mode: string
  timer?: ReactNode
  /** A line of its own under the bar, such as a lost connection. The network gets smaller while it shows. */
  notice?: ReactNode
  /**
   * Phones: what the menu holds. Gets a function that closes it. A real round has none, and then the
   * logo is no link either, so that nobody leaves by accident.
   */
  menu?: (close: () => void) => ReactNode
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
  /** Phones: the sheet holds a result, h-58, and the network fits above it. */
  tall?: boolean
}) {
  const [menuOpen, setMenuOpen] = useState(false)
  const [menuButton, setMenuButton] = useState<HTMLButtonElement | null>(null)
  const { above, below } = useKeyboardSpace()

  /** Goes back to its button at once: the item that closed it is about to go, and may open a question that returns here. */
  function closeMenu() {
    menuButton?.focus({ preventScroll: true })
    setMenuOpen(false)
  }

  return (
    <div
      data-board-page
      style={{ '--above': `${above}px`, '--below': `${below}px` } as CSSProperties}
      // Clipped and not only hidden, or the browser would scroll it to a field that is still sliding in.
      className="flex h-dvh min-h-112 flex-col overflow-hidden bg-card supports-[overflow:clip]:overflow-clip"
    >
      <title>{`${title} · MaxFlow Racer`}</title>
      <header className="group/bar relative z-20 flex h-12 shrink-0 items-center gap-1 border-b bg-card px-1 max-md:translate-y-(--above) md:h-16 md:gap-2 md:px-4 lg:px-6">
        {menu ? (
          <Popover open={menuOpen} onOpenChange={setMenuOpen}>
            <PopoverTrigger asChild>
              <Button ref={setMenuButton} type="button" variant="ghost" size="icon" className="size-11 md:hidden" aria-label="Menu"><Menu aria-hidden className="size-5" /></Button>
            </PopoverTrigger>
            <PopoverContent align="start" className="w-64 gap-1 p-2 md:hidden">{menu(closeMenu)}</PopoverContent>
          </Popover>
        ) : <ThemeToggle className="md:hidden" />}
        {menu ? (
          <Link to="/" aria-label="MaxFlow Racer home" className={cn(logo, 'outline-none hover:text-primary focus-visible:ring-3 focus-visible:ring-ring/50')}><LogoWords /></Link>
        ) : <span className={logo}><LogoWords /></span>}
        <span aria-hidden className="hidden h-5 w-px shrink-0 bg-border md:block md:max-[819px]:group-has-[[data-testid=timer]>button]/bar:hidden" />
        <h1 className={cn('shrink-0 text-[15px] leading-5 font-semibold whitespace-nowrap md:text-base md:font-medium md:text-muted-foreground', menu ? roomForTitle : 'max-[359px]:group-has-[[data-testid=timer]:not(:empty)]/bar:sr-only')}>
          <span className={cn(longTitle && 'md:hidden')}>{title}</span>
          {longTitle ? <span className="max-md:hidden">{longTitle}</span> : null}
        </h1>
        <div data-testid="timer" className="flex min-w-0 flex-1 items-center justify-center text-lg font-semibold tabular-nums md:text-2xl">{timer}</div>
        <span className={cn('px-1 text-sm font-medium text-muted-foreground', menu ? 'md:hidden' : 'md:text-base')}>{mode}</span>
        <div className="md:hidden">{moves}</div>
        <div className="hidden items-center gap-1 md:flex lg:gap-2">{tools}</div>
      </header>
      {notice ? <div className="relative z-20 shrink-0 max-md:translate-y-(--above)">{notice}</div> : null}

      <main className="relative flex min-h-0 flex-1">
        {/* bottom-25 is the height of the editor's small first step, and bottom-58 of a result, so they cover nothing. */}
        <div className={cn('flex min-w-0 flex-1 flex-col max-md:absolute max-md:inset-x-0 max-md:top-0', tall ? 'max-md:bottom-58' : 'max-md:bottom-25')}>
          <div className="relative min-h-0 flex-1">
            {board}
            {legend ? (
              <Popover>
                <PopoverTrigger asChild>
                  <Button type="button" variant="outline" className="absolute top-2 left-2 h-11 border-border px-3 font-semibold shadow-sm md:hidden">Edges</Button>
                </PopoverTrigger>
                <PopoverContent align="start" className="w-auto gap-1 px-4 py-2 md:hidden">{legend}</PopoverContent>
              </Popover>
            ) : null}
          </div>
          {/* Below 1060px the longest legend needs two lines. The shorter ones keep that height, so the network stays where it is. */}
          <div className="hidden min-h-19.25 shrink-0 flex-wrap items-center gap-x-5 border-t px-4 min-[1060px]:min-h-12 md:flex lg:px-6">{legend}</div>
        </div>
        <div className="z-10 flex flex-col max-md:absolute max-md:inset-x-0 max-md:bottom-(--below) max-md:max-h-[calc(100%-var(--above)-var(--below))] md:w-90 md:shrink-0 md:overflow-y-auto md:border-l">
          {editor}
          <div className="hidden md:block">{more}</div>
        </div>
      </main>
    </div>
  )
}

const logo = 'hidden min-h-11 shrink-0 items-center gap-2 rounded-md text-lg font-semibold tracking-tight md:inline-flex'

function LogoWords() {
  return (
    <>
      <BrandMark className="h-8" />
      <span className="max-lg:hidden">MaxFlow <span className="font-bold text-primary">Racer</span></span>
    </>
  )
}

/**
 * Where the playground's name shows. The narrowest phones have no room for it beside the timer's button,
 * most phones have none beside a time, and the narrowest tablets have none beside a time that has a
 * button of its own next to it. A round's name is shorter.
 */
const roomForTitle = 'max-[359px]:group-has-[[data-testid=timer]:not(:empty)]/bar:sr-only max-[429px]:group-has-[[role=timer]]/bar:sr-only md:max-[819px]:group-has-[[data-testid=timer]>button]/bar:sr-only'
