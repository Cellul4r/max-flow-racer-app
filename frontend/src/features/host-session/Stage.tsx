import type { ComponentProps, ReactNode } from 'react'
import { RotateCw } from 'lucide-react'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/utils'

/** The big screen's full-width stage, cobalt from the moment a round begins until the game ends. */
export function Stage({ className, children }: { className?: string; children: ReactNode }) {
  return (
    <main className="stage-arena flex flex-1 flex-col bg-stage text-stage-foreground">
      <div className={cn('mx-auto flex w-full max-w-[1600px] flex-1 flex-col px-4 py-6 sm:px-8', className)}>
        {children}
      </div>
    </main>
  )
}

/** A button on the stage. The stage's one main action is solid; the others are outlined. */
export function StageButton({ main = false, className, asChild, ...props }: Omit<ComponentProps<typeof Button>, 'variant'> & { main?: boolean }) {
  return (
    <Button
      type={asChild ? undefined : 'button'}
      asChild={asChild}
      variant="ghost"
      className={cn(
        'transition-[background-color,color,border-color,transform] duration-150 active:scale-[0.98] focus-visible:border-stage-foreground focus-visible:ring-stage-foreground/60',
        main
          ? 'h-14 bg-stage-foreground px-8 text-lg font-semibold text-stage shadow-[0_6px_20px_-6px_rgba(11,17,32,0.4)] hover:bg-stage-muted hover:text-stage dark:hover:bg-stage-muted'
          : 'h-11 border-stage-line px-5 text-base text-stage-foreground hover:bg-stage-foreground hover:text-stage dark:hover:bg-stage-foreground aria-expanded:bg-transparent aria-expanded:text-stage-foreground',
        className,
      )}
      {...props}
    />
  )
}

/** Something on the stage couldn't be loaded; the rest of the page still works. */
export function StageLoadError({ message, retrying, onRetry }: { message: string; retrying: boolean; onRetry: () => void }) {
  return (
    <div className="flex w-full flex-wrap items-center gap-3 rounded-2xl bg-card p-5 text-left">
      <p role="alert" className="flex-1 text-base font-medium text-destructive sm:text-lg">{message}</p>
      <Button type="button" variant="outline" className="h-11 px-4" disabled={retrying} onClick={onRetry}>
        <RotateCw aria-hidden />
        Try again
      </Button>
    </div>
  )
}
