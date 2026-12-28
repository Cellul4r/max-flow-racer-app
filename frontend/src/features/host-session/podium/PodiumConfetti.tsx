import { useEffect, useState, type CSSProperties } from 'react'

type Particle = {
  id: number
  left: string
  drift: string
  spin: string
  delayMs: string
  fallMs: string
  kind: 'node' | 'arrow'
  tone: string
  size: number
}

const TONES = [
  'text-stage-gold',
  'text-stage-foreground',
  'text-stage-muted',
  'text-[#60A5FA]',
]

const PARTICLES: Particle[] = Array.from({ length: 28 }, (_, index) => {
  const left = 4 + ((index * 37) % 92)
  const drift = ((index % 7) - 3) * 32
  const spin = (index % 2 === 0 ? 1 : -1) * (360 + (index % 4) * 180)
  const delayMs = (index % 7) * 110
  const fallMs = 3_200 + (index % 5) * 240
  return {
    id: index,
    left: `${left}%`,
    drift: `${drift}px`,
    spin: `${spin}deg`,
    delayMs: `${delayMs}ms`,
    fallMs: `${fallMs}ms`,
    kind: index % 2 === 0 ? 'node' : 'arrow',
    tone: TONES[index % TONES.length],
    size: 14 + (index % 3) * 4,
  }
})

/**
 * Pure-CSS confetti made of flow nodes and arrowheads in stage colours (WEB-11f). Falls once for
 * ~4 seconds when 1st place appears, blocks no clicks, and unmounts cleanly afterward.
 */
export function PodiumConfetti() {
  const [visible, setVisible] = useState(true)

  useEffect(() => {
    const timer = window.setTimeout(() => setVisible(false), 4_600)
    return () => window.clearTimeout(timer)
  }, [])

  if (!visible) return null

  return (
    <div aria-hidden="true" data-testid="podium-confetti" className="pointer-events-none fixed inset-0 z-30 overflow-hidden">
      {PARTICLES.map(particle => (
        <svg
          key={particle.id}
          viewBox="0 0 16 16"
          width={particle.size}
          height={particle.size}
          style={{
            left: particle.left,
            top: 0,
            '--drift': particle.drift,
            '--spin': particle.spin,
            '--delay-ms': particle.delayMs,
            '--fall-ms': particle.fallMs,
          } as CSSProperties}
          className={`absolute -top-6 motion-safe:animate-confetti-fall motion-reduce:hidden ${particle.tone}`}
        >
          {particle.kind === 'node' ? (
            <circle cx="8" cy="8" r="5.5" fill="none" stroke="currentColor" strokeWidth="2.5" />
          ) : (
            <polygon points="2,2 14,8 2,14" fill="currentColor" />
          )}
        </svg>
      ))}
    </div>
  )
}
