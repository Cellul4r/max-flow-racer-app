import { useEffect, useState, type MouseEvent } from 'react'
import { ArrowLeft, Maximize2, Menu, Minimize2, Volume1, Volume2, VolumeX, X } from 'lucide-react'
import { Link } from 'react-router'
import { BrandMark } from '@/components/layout/BrandLogo'
import { HeaderMenu } from '@/components/layout/HeaderMenu'
import { ThemeToggle } from '@/components/layout/ThemeToggle'
import { useCollapsibleMenu } from '@/components/layout/useCollapsibleMenu'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import type { LobbyMusic } from './useLobbyMusic'

const MENU_ITEM = 'h-11 w-full justify-start gap-3 px-3 text-sm font-medium'

/**
 * Minimal Kahoot-style projector bar with no dashboard navigation links. Its controls sit in a
 * menu until there is room for them beside the game's title.
 */
export function ProjectorHeader({
  title,
  meta,
  music,
  onExit,
}: {
  title?: string
  meta?: string
  /** The lobby music's controls; left out once there is no lobby. */
  music?: LobbyMusic
  /** Asks before leaving; gets the button to return focus to. Without it, Exit leaves at once. */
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

  return (
    <header className="sticky top-0 z-20 border-b bg-card">
      <div className="relative z-10 flex h-14 w-full bg-card items-center justify-between gap-3 px-3 sm:h-16 sm:px-6">
        <div className="flex min-w-0 items-center gap-3">
          <BrandMark className="h-6 shrink-0 sm:h-8" />
          {title ? (
            <div className="min-w-0">
              <p className="truncate text-sm font-semibold leading-tight text-foreground sm:text-base">{title}</p>
              {meta ? <p className="truncate text-xs text-muted-foreground">{meta}</p> : null}
            </div>
          ) : (
            <span className="truncate text-sm font-semibold text-foreground sm:text-base">MaxFlow Racer</span>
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
              <span className="text-sm">{musicOn ? 'Music on' : 'Music off'}</span>
            </Button>
          ) : null}
          {music?.on ? <VolumeSlider music={music} className="mr-2 w-24 lg:w-32" /> : null}
          {canFullscreen ? (
            <Button
              type="button"
              variant="ghost"
              size="icon"
              className="size-11"
              aria-label={isFullscreen ? 'Leave fullscreen' : 'Enter fullscreen'}
              onClick={() => void toggleFullscreen()}
            >
              <FullscreenIcon aria-hidden className="size-5" />
            </Button>
          ) : null}
          <ThemeToggle />
          <ExitButton
            className="h-11 px-3 text-muted-foreground hover:text-foreground"
            onClick={onExit && (event => onExit(event.currentTarget))}
          />
        </div>

        <Button
          ref={buttonRef}
          type="button"
          variant="ghost"
          size="icon"
          className="size-11 shrink-0 md:hidden"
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
            <ExitButton
              className={cn(MENU_ITEM, 'text-muted-foreground hover:text-foreground')}
              onClick={onExit && (() => {
                // This button goes away with the menu, so focus comes back to the menu's own button.
                close()
                onExit(buttonRef.current)
              })}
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
