import type { ReactNode } from 'react'

/** One thing to read in the middle of the screen. */
export function CenteredMessage({ children }: { children: ReactNode }) {
  return (
    <div className="mx-auto flex w-full max-w-md flex-1 flex-col items-center justify-center gap-5 px-4 py-10 text-center sm:px-6">
      {children}
    </div>
  )
}
