import { useEffect, useState, type MouseEvent } from 'react'
import { ArrowLeft, CircleStop, Maximize2, Menu, Minimize2, Volume1, Volume2, VolumeX, X } from 'lucide-react'
import { Link } from 'react-router'
import { BrandMark } from '@/components/layout/BrandLogo'
import { HeaderMenu } from '@/components/layout/HeaderMenu'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import { useCollapsibleMenu } from '@/components/layout/useCollapsibleMenu'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import type { LobbyMusic } from './useLobbyMusic'

const MENU_ITEM = "h-11 w-full justify-start gap-3 px-3 text-sm font-medium [&_svg:not([class*='size-'])]:size-5"
const END_GAME_TONE = 'text-destructive hover:bg-(--destructive-surface) hover:text-destructive'

/**
 * Minimal Kahoot-style projector bar with no dashboard navigation links. Its controls sit in a
 * menu until there is room for them beside the game's title.
 */
export function ProjectorHeader({
  title,
  meta,
  music,
  onStage = false,
  onEndGame,
  onExit,
}: {
  title?: string
  meta?: string
  /** The lobby music's controls; left out once there is no lobby. */
  music?: LobbyMusic
  /** Uses deep stage chrome once a round starts so the header belongs to the broadcast stage. */
  onStage?: boolean
  /** Asks before ending the game for everyone; left out once it has ended. Gets the button to return focus to. */
  onEndGame?: (trigger: HTMLElement | null) => void
  /** Asks before leaving, like `onEndGame`. Without it, Exit leaves at once. */
  onExit?: (trigger: HTMLElement | null) => void
}) {
  const { open: menuOpen, menuId, buttonRef, toggle, close } = useCollapsibleMenu()
  const { isFullscreen, canFullscreen, toggleFullscreen } = useFullscreen()
  const FullscreenIcon = isFullscreen ? Minimize2 : Maximize2
  const musicOn = music?.on ?? false
  const MusicIcon = musicOn ? Volume2 : VolumeX
  const musicTone = musicOn
    ? 'bg-accent font-semibold text-accent-foreground hover:bg-accent hover:text-accent-foreground'
    : 'text-muted-foreground hover:text-foreground'
  const stageActionTone = onStage
    ? 'text-stage-muted hover:bg-stage-foreground/15 hover:text-stage-foreground dark:hover:bg-stage-foreground/15 focus-visible:ring-stage-foreground/60'
    : 'text-muted-foreground hover:text-foreground'
  const stageEndGameTone = onStage
    ? 'text-[#FECACA] hover:bg-stage-flash-wrong hover:text-stage-flash-foreground dark:hover:bg-stage-flash-wrong focus-visible:ring-stage-foreground/60'
    : END_GAME_TONE
  /** The menu's buttons go away with it, so focus comes back to the button that opens it. */
  const askFromMenu = (ask: (trigger: HTMLElement | null) => void) => {
    close()
    ask(buttonRef.current)
  }

  return (
    <header className={cn(
      'sticky top-0 z-20 border-b [view-transition-name:projector-header]',
      onStage ? 'border-stage-line/35 bg-stage-chrome text-stage-foreground' : 'bg-card',
    )}>
      <div className={cn(
        'relative z-10 flex h-14 w-full items-center justify-between gap-3 px-3 sm:h-16 sm:px-6',
        onStage ? 'bg-stage-chrome' : 'bg-card',
      )}>
        <div className="flex min-w-0 items-center gap-3">
          <BrandMark className="h-6 shrink-0 sm:h-8" />
          {title ? (
            <div className="min-w-0">
              <p className={cn('truncate text-sm font-semibold leading-tight sm:text-base', onStage ? 'text-stage-foreground' : 'text-foreground')}>{title}</p>
              {meta ? <p className={cn('truncate text-xs', onStage ? 'text-stage-muted' : 'text-muted-foreground')}>{meta}</p> : null}
            </div>
          ) : (
            <span className={cn('truncate text-sm font-semibold sm:text-base', onStage ? 'text-stage-foreground' : 'text-foreground')}>MaxFlow Racer</span>
          )}
        </div>

        <div className="hidden shrink-0 items-center gap-2 md:flex">
          {music ? (
            <Button
              type="button"
              variant="ghost"
              className={cn('h-11 gap-2 px-3', musicTone)}
              aria-pressed={musicOn}
              aria-label={musicOn ? 'Turn lobby music off' : 'Turn lobby music on'}
              onClick={music.toggle}
            >
              <MusicIcon aria-hidden className="size-4" />
              {musicOn ? <MusicBars /> : null}
              {/* While the volume slider is there, a narrower bar needs the room for the game's title. */}
              <span className={cn('text-sm', musicOn && 'hidden lg:inline')}>{musicOn ? 'Music on' : 'Music off'}</span>
            </Button>
          ) : null}
          {music?.on ? <VolumeSlider music={music} className="mr-2 w-24 lg:w-32" /> : null}
          {canFullscreen ? (
            <Button
              type="button"
              variant="ghost"
              size="icon"
              className={cn('size-11', onStage && stageActionTone)}
              aria-label={isFullscreen ? 'Leave fullscreen' : 'Enter fullscreen'}
              onClick={() => void toggleFullscreen()}
            >
              <FullscreenIcon aria-hidden className="size-5" />
            </Button>
          ) : null}
          <ThemeToggle className={onStage ? stageActionTone : undefined} />
          {onEndGame ? (
            <Button type="button" variant="ghost" className={cn('h-11 px-3', stageEndGameTone)} onClick={event => onEndGame(event.currentTarget)}>
              <CircleStop aria-hidden />
              End game
            </Button>
          ) : null}
          <ExitButton
            className={cn('h-11 px-3', stageActionTone)}
            onClick={onExit && (event => onExit(event.currentTarget))}
          />
        </div>

        <Button
          ref={buttonRef}
          type="button"
          variant="ghost"
          size="icon"
          className={cn('size-11 shrink-0 md:hidden', onStage && stageActionTone)}
          aria-expanded={menuOpen}
          aria-controls={menuId}
          aria-label={menuOpen ? 'Close game menu' : 'Open game menu'}
          onClick={toggle}
        >
          {menuOpen ? <X aria-hidden className="size-5" /> : <Menu aria-hidden className="size-5" />}
        </Button>
      </div>

      {menuOpen ? (
        <HeaderMenu id={menuId} testId="projector-menu" className="md:hidden" onClose={close}>
          <div className="grid gap-1">
            {music ? (
              <Button
                type="button"
                variant="ghost"
                className={cn(MENU_ITEM, musicTone)}
                aria-pressed={musicOn}
                aria-label={musicOn ? 'Turn lobby music off' : 'Turn lobby music on'}
                onClick={music.toggle}
              >
                <MusicIcon aria-hidden className="size-5" />
                {musicOn ? 'Music on' : 'Music off'}
                {musicOn ? <MusicBars /> : null}
              </Button>
            ) : null}
            {music?.on ? (
              <div className="flex items-center gap-3 px-3">
                <Volume1 aria-hidden className="size-5 shrink-0 text-muted-foreground" />
                <VolumeSlider music={music} className="min-w-0 flex-1" />
                <Volume2 aria-hidden className="size-5 shrink-0 text-muted-foreground" />
              </div>
            ) : null}
            {canFullscreen ? (
              <Button
                type="button"
                variant="ghost"
                className={cn(MENU_ITEM, 'text-muted-foreground hover:text-foreground')}
                onClick={() => void toggleFullscreen()}
              >
                <FullscreenIcon aria-hidden className="size-5" />
                {isFullscreen ? 'Leave fullscreen' : 'Enter fullscreen'}
              </Button>
            ) : null}
            <ThemeToggle showLabel className={cn(MENU_ITEM, 'text-muted-foreground hover:text-foreground')} />
            {onEndGame ? (
              <Button type="button" variant="ghost" className={cn(MENU_ITEM, END_GAME_TONE)} onClick={() => askFromMenu(onEndGame)}>
                <CircleStop aria-hidden />
                End game
              </Button>
            ) : null}
            <ExitButton
              className={cn(MENU_ITEM, 'text-muted-foreground hover:text-foreground')}
              onClick={onExit && (() => askFromMenu(onExit))}
            />
          </div>
        </HeaderMenu>
      ) : null}
    </header>
  )
}

/** Leaves at once when there is nothing to ask. */
function ExitButton({ className, onClick }: {
  className: string
  onClick?: (event: MouseEvent<HTMLButtonElement>) => void
}) {
  return onClick ? (
    <Button type="button" variant="ghost" className={className} onClick={onClick}>
      <ArrowLeft aria-hidden />
      Exit
    </Button>
  ) : (
    <Button asChild variant="ghost" className={className}>
      <Link to="/host/games">
        <ArrowLeft aria-hidden />
        Exit
      </Link>
    </Button>
  )
}

function VolumeSlider({ music, className }: { music: LobbyMusic; className: string }) {
  return (
    <input
      type="range"
      min={0}
      max={100}
      step={5}
      value={music.volume}
      onChange={event => music.changeVolume(Number(event.target.value))}
      aria-label="Music volume"
      aria-valuetext={`${music.volume}%`}
      className={cn('h-11 cursor-pointer rounded-md accent-primary outline-none focus-visible:ring-3 focus-visible:ring-ring/50', className)}
    />
  )
}

function MusicBars() {
  return (
    <span aria-hidden className="inline-flex h-3.5 items-end gap-0.5">
      <span className="h-full w-0.5 origin-bottom rounded-full bg-current motion-safe:animate-eq-bar" />
      <span className="h-full w-0.5 origin-bottom rounded-full bg-current motion-safe:animate-eq-bar [animation-delay:180ms]" />
      <span className="h-full w-0.5 origin-bottom rounded-full bg-current motion-safe:animate-eq-bar [animation-delay:340ms]" />
    </span>
  )
}

function useFullscreen() {
  const [isFullscreen, setIsFullscreen] = useState(false)
  const canFullscreen = typeof document !== 'undefined' && Boolean(document.fullscreenEnabled)

  useEffect(() => {
    const onChange = () => setIsFullscreen(Boolean(document.fullscreenElement))
    document.addEventListener('fullscreenchange', onChange)
    return () => document.removeEventListener('fullscreenchange', onChange)
  }, [])

  const toggleFullscreen = async () => {
    try {
      if (document.fullscreenElement) await document.exitFullscreen()
      else await document.documentElement.requestFullscreen()
    } catch {
      // Browsers may reject fullscreen outside a trusted gesture or in headless mode.
    }
  }

  return { isFullscreen, canFullscreen, toggleFullscreen }
}
