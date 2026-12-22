/**
 * "Bottleneck Blast" brand mark: a bulging cobalt flow pipe straining through a tight amber
 * bottleneck collar and blasting an augmenting arrow straight through a checkered finish flag.
 */
export function BrandMark({ className }: { className?: string }) {
  return (
    <svg
      data-testid="brand-mark"
      aria-hidden="true"
      focusable="false"
      viewBox="0 0 64 40"
      fill="none"
      className={className}
    >
      {/* Split waving checkered finish flag — upper torn banner */}
      <g stroke="var(--foreground)" strokeWidth="1.4" strokeLinejoin="round">
        <path d="M40.5 5.5 45.2 4.3 49.9 5.3 54.5 4.2 53.7 13.8 49.1 14.8 44.5 13.8 40 14.9Z" fill="#FFFFFF" />
        <path d="M40.5 5.5 45.2 4.3 44.9 9.1 40.3 10.2Z" fill="#0F172A" stroke="none" />
        <path d="M49.9 5.3 54.5 4.2 54.1 9 49.5 10Z" fill="#0F172A" stroke="none" />
        <path d="M44.9 9.1 49.5 10 49.1 14.8 44.5 13.8Z" fill="#0F172A" stroke="none" />
        <path d="M40.5 5.5 45.2 4.3 49.9 5.3 54.5 4.2 53.7 13.8 49.1 14.8 44.5 13.8 40 14.9Z" fill="none" />
      </g>

      {/* Split waving checkered finish flag — lower torn banner */}
      <g stroke="var(--foreground)" strokeWidth="1.4" strokeLinejoin="round">
        <path d="M40.2 25.1 44.9 26.2 49.5 25.2 54.1 26.3 54.9 35.8 50.2 34.8 45.6 35.9 40.9 34.8Z" fill="#FFFFFF" />
        <path d="M44.9 26.2 49.5 25.2 49.9 30 45.2 31Z" fill="#0F172A" stroke="none" />
        <path d="M40.5 29.9 45.2 31 45.6 35.9 40.9 34.8Z" fill="#0F172A" stroke="none" />
        <path d="M49.9 30 54.5 31 54.9 35.8 50.2 34.8Z" fill="#0F172A" stroke="none" />
        <path d="M40.2 25.1 44.9 26.2 49.5 25.2 54.1 26.3 54.9 35.8 50.2 34.8 45.6 35.9 40.9 34.8Z" fill="none" />
      </g>

      {/* Bulging cobalt flow pipe pinching into the narrow bottleneck nozzle */}
      <path
        d="M3.2 13.2C2 15.8 2 24.2 3.2 26.8C4.4 29.4 6.5 29.6 8.2 31.2C11.4 34.2 16 35.2 20.6 33.4C24.8 31.8 26.6 25.8 29.4 24.4L33.4 24.4C34.5 25.6 35.6 27.2 36.8 27.2L37.4 12.8C36.2 12.8 34.5 14.4 33.4 15.6L29.4 15.6C26.6 14.2 24.8 8.2 20.6 6.6C16 4.8 11.4 5.8 8.2 8.8C6.5 10.4 4.4 10.6 3.2 13.2Z"
        fill="var(--primary)"
        stroke="var(--foreground)"
        strokeWidth="2.1"
        strokeLinejoin="round"
      />

      {/* Open nozzle mouth */}
      <ellipse
        cx="37"
        cy="20"
        rx="2.3"
        ry="7"
        fill="var(--primary-pressed)"
        stroke="var(--foreground)"
        strokeWidth="1.9"
      />

      {/* Tight amber bottleneck collar */}
      <path
        d="M29.4 14.4C30.6 14.4 32 14.4 33.2 14.4C32.4 18 32.4 22 33.2 25.6C32 25.6 30.6 25.6 29.4 25.6C28.6 22 28.6 18 29.4 14.4Z"
        fill="#F59E0B"
        stroke="var(--foreground)"
        strokeWidth="1.6"
        strokeLinejoin="round"
      />

      {/* Intensely focused cartoon eyes inside the bulging pipe */}
      <g>
        <ellipse cx="13.4" cy="21" rx="4.2" ry="4.7" fill="#FFFFFF" stroke="#0F172A" strokeWidth="1.6" />
        <circle cx="15" cy="21.4" r="2" fill="#0F172A" />
        <circle cx="14.3" cy="20.4" r="0.75" fill="#FFFFFF" />

        <ellipse cx="21.9" cy="20.8" rx="3.4" ry="4" fill="#FFFFFF" stroke="#0F172A" strokeWidth="1.6" />
        <circle cx="23.1" cy="21.2" r="1.7" fill="#0F172A" />
        <circle cx="22.4" cy="20.3" r="0.65" fill="#FFFFFF" />

        {/* Furrowed eyebrows */}
        <path d="M9.6 14.8 17.2 18.2" stroke="#0F172A" strokeWidth="2.4" strokeLinecap="round" />
        <path d="M25.2 15.1 19.2 18" stroke="#0F172A" strokeWidth="2.2" strokeLinecap="round" />
      </g>

      {/* Blazing cobalt-and-amber turbo arrow shooting out through the finish flag */}
      <path
        d="M36.6 17.2H49.2L47.5 12.8L62.2 20L47.5 27.2L49.2 22.8H36.6Z"
        fill="var(--primary)"
        stroke="var(--foreground)"
        strokeWidth="1.8"
        strokeLinejoin="round"
      />
      <path
        d="M37.4 18.9H51.8L50.8 16.5L58.4 20L50.8 23.5L51.8 21.1H37.4Z"
        fill="#F59E0B"
      />
    </svg>
  )
}
