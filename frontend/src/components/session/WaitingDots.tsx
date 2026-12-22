/** "." then ".." then "...", over and over. Takes the same width throughout, so nothing shifts. */
export function WaitingDots() {
  return (
    <>
      <span className="sr-only">…</span>
      <span aria-hidden="true" className="inline-flex w-[1.15em] justify-start">
        <span className="inline-block motion-safe:animate-dot-1">.</span>
        <span className="inline-block motion-safe:animate-dot-2">.</span>
        <span className="inline-block motion-safe:animate-dot-3">.</span>
      </span>
    </>
  )
}
