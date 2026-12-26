import { useSyncExternalStore } from 'react'
import { Moon, Sun } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

const THEME_STORAGE_KEY = 'mfr-theme'

function getSnapshot() {
  return document.documentElement.classList.contains('dark')
}

function subscribe(onStoreChange: () => void) {
  const observer = new MutationObserver(onStoreChange)
  observer.observe(document.documentElement, { attributes: true, attributeFilter: ['class'] })

  const onStorage = (event: StorageEvent) => {
    if (event.key !== THEME_STORAGE_KEY) return
    document.documentElement.classList.toggle('dark', event.newValue === 'dark')
    onStoreChange()
  }
  window.addEventListener('storage', onStorage)

  return () => {
    observer.disconnect()
    window.removeEventListener('storage', onStorage)
  }
}

/** Navbar button that toggles the root `.dark` theme class and remembers the choice in localStorage. */
export function ThemeToggle({ showLabel = false, className }: { showLabel?: boolean; className?: string }) {
  const isDark = useSyncExternalStore(subscribe, getSnapshot)

  const toggle = () => {
    const nextDark = !document.documentElement.classList.contains('dark')
    document.documentElement.classList.toggle('dark', nextDark)
    try {
      localStorage.setItem(THEME_STORAGE_KEY, nextDark ? 'dark' : 'light')
    } catch {
      // Storage may be blocked in restricted browser contexts; the live DOM toggle still works.
    }
  }

  return (
    <Button
      type="button"
      variant="ghost"
      size={showLabel ? 'default' : 'icon'}
      className={cn(showLabel ? 'h-11' : 'size-11', className)}
      aria-label={isDark ? 'Switch to light mode' : 'Switch to dark mode'}
      onClick={toggle}
    >
      {isDark ? <Sun aria-hidden className="size-5" /> : <Moon aria-hidden className="size-5" />}
      {showLabel ? (isDark ? 'Light mode' : 'Dark mode') : null}
    </Button>
  )
}
