import { cn } from '@/lib/utils'

/**
 * The MaxFlow Racer mark: a network squeezed through a bottleneck into an arrow that flies past the
 * finish flags. Give it a height; the width follows. The name is always written beside it.
 */
export function BrandMark({ className }: { className?: string }) {
  return (
    <img
      data-testid="brand-mark"
      src="/brand/mark.webp"
      alt=""
      width={384}
      height={224}
      className={cn('w-auto', className)}
    />
  )
}
