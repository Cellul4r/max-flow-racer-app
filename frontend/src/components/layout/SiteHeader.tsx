import type { ReactNode } from 'react'
import { Menu, X } from 'lucide-react'
import { Link, NavLink } from 'react-router'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'
import { BrandMark } from './BrandLogo'
import { HeaderMenu } from './HeaderMenu'
import { ThemeToggle } from './ThemeToggle'
import { useCollapsibleMenu } from './useCollapsibleMenu'

export type SiteHeaderNavItem = {
  to: string
  label: string
  end?: boolean
}

type SiteHeaderProps = {
  homeTo: string
  homeAriaLabel?: string
  navItems?: SiteHeaderNavItem[]
  navLabel?: string
  collapseBelow?: 'sm' | 'md' | 'lg'
  trailing?: ReactNode
}

const BREAKPOINT_CLASSES = {
  sm: { desktopNav: 'hidden sm:flex', divider: 'hidden sm:block', mobileOnly: 'sm:hidden' },
  md: { desktopNav: 'hidden md:flex', divider: 'hidden md:block', mobileOnly: 'md:hidden' },
  lg: { desktopNav: 'hidden lg:flex', divider: 'hidden lg:block', mobileOnly: 'lg:hidden' },
} as const

/**
 * Shared mobile-first top navbar with the Bottleneck Blast logo, active-route highlight,
 * collapsible menu for narrow or dense viewports, optional trailing slot, and theme toggle.
 */
export function SiteHeader({
  homeTo,
  homeAriaLabel,
  navItems,
  navLabel,
  collapseBelow,
  trailing,
}: SiteHeaderProps) {
  const { open, menuId, buttonRef, toggle, close } = useCollapsibleMenu()

  const hasNav = (navItems?.length ?? 0) > 0
  const menuOpen = hasNav && open
  const breakpoint = collapseBelow ?? ((navItems?.length ?? 0) > 3 ? 'md' : 'sm')
  const classes = BREAKPOINT_CLASSES[breakpoint]

  return (
    <header className="sticky top-0 z-20 border-b bg-card">
      <div className="relative z-10 flex h-14 w-full bg-card items-center justify-between gap-2 px-3 sm:h-16 sm:gap-6 sm:px-6">
        <div className="flex min-w-0 items-center gap-2.5 sm:gap-5">
          <Link
            to={homeTo}
            aria-label={homeAriaLabel}
            className="brand inline-flex min-h-11 min-w-0 items-center gap-2 rounded-md py-1 text-[15px] font-semibold tracking-tight text-foreground outline-none focus-visible:ring-3 focus-visible:ring-ring/50 sm:gap-2.5 sm:text-lg"
          >
            <BrandMark className="h-6 w-[38px] shrink-0 sm:h-8 sm:w-[51px]" />
            <span className="truncate whitespace-nowrap">
              MaxFlow <span className="font-bold text-primary">Racer</span>
            </span>
          </Link>
          {hasNav ? (
            <>
              <span aria-hidden="true" className={cn('h-5 w-px shrink-0 bg-border', classes.divider)} />
              <nav aria-label={navLabel} className={cn('items-center gap-1', classes.desktopNav)}>
                {navItems!.map(item => (
                  <NavLink
                    key={item.to}
                    to={item.to}
                    end={item.end}
                    className={({ isActive }) => cn(
                      'relative inline-flex min-h-10 items-center whitespace-nowrap rounded-lg px-3 text-sm outline-none transition-colors focus-visible:ring-3 focus-visible:ring-ring/50 sm:text-[15px]',
                      isActive
                        ? 'bg-accent font-semibold text-accent-foreground after:absolute after:inset-x-3 after:bottom-1 after:h-0.5 after:rounded-full after:bg-primary'
                        : 'font-medium text-muted-foreground hover:bg-(--interactive-hover) hover:text-foreground',
                    )}
                  >
                    {item.label}
                  </NavLink>
                ))}
              </nav>
            </>
          ) : null}
        </div>
        <div className="flex shrink-0 items-center gap-1 sm:gap-2">
          {trailing}
          <ThemeToggle />
          {hasNav ? (
            <Button
              ref={buttonRef}
              type="button"
              variant="ghost"
              size="icon"
              className={cn('size-11', classes.mobileOnly)}
              aria-expanded={menuOpen}
              aria-controls={menuId}
              aria-label={menuOpen ? 'Close navigation menu' : 'Open navigation menu'}
              onClick={toggle}
            >
              {menuOpen ? <X aria-hidden className="size-5" /> : <Menu aria-hidden className="size-5" />}
            </Button>
          ) : null}
        </div>
      </div>

      {menuOpen ? (
        <HeaderMenu id={menuId} testId="mobile-nav-menu" className={classes.mobileOnly} onClose={close}>
          <nav aria-label={navLabel} className="grid w-full gap-1">
            {navItems!.map(item => (
              <NavLink
                key={item.to}
                to={item.to}
                end={item.end}
                onClick={close}
                className={({ isActive }) => cn(
                  'relative flex min-h-11 w-full items-center rounded-lg px-3 text-sm outline-none transition-colors focus-visible:ring-3 focus-visible:ring-ring/50',
                  isActive
                    ? 'bg-accent font-semibold text-accent-foreground before:absolute before:inset-y-2 before:left-0 before:w-1 before:rounded-r-full before:bg-primary'
                    : 'font-medium text-muted-foreground hover:bg-(--interactive-hover) hover:text-foreground',
                )}
              >
                {item.label}
              </NavLink>
            ))}
          </nav>
        </HeaderMenu>
      ) : null}
    </header>
  )
}
