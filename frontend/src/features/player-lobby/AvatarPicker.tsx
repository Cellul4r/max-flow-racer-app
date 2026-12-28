import { Check, Shuffle } from 'lucide-react'
import { RadioGroup as RadioGroupPrimitive } from 'radix-ui'
import type { SeatResponse } from '@/api/generated/models'
import { AVATAR_METADATA } from '@/components/session/avatarMetadata'
import { PlayerAvatar } from '@/components/session/PlayerAvatar'
import { Button } from '@/components/ui/button'
import {
  Dialog,
  DialogClose,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '@/components/ui/dialog'

type Avatar = SeatResponse['avatar']
const avatars = Object.keys(AVATAR_METADATA) as Avatar[]

/**
 * "Change avatar" and its choices: a sheet from the bottom of a phone, a dialog elsewhere. One
 * radio group, so arrow keys move the choice. Each choice is saved at once, so it stays open.
 */
export function AvatarPicker({ avatar, onChoose, error }: {
  avatar: Avatar
  onChoose: (avatar: Avatar) => void
  error: string | null
}) {
  const selected = AVATAR_METADATA[avatar]
  const pickRandom = () => {
    const others = avatars.filter(option => option !== avatar)
    onChoose(others[Math.floor(Math.random() * others.length)])
  }

  return (
    <Dialog>
      <DialogTrigger asChild>
        <Button type="button" variant="outline" className="h-11 px-4 active:scale-[0.98]">Change avatar</Button>
      </DialogTrigger>
      <DialogContent
        showCloseButton={false}
        className="gap-3.5 p-4 max-sm:top-auto max-sm:bottom-0 max-sm:max-w-full max-sm:translate-y-0 max-sm:rounded-b-none max-sm:px-3 max-sm:pb-[max(1rem,env(safe-area-inset-bottom))] max-sm:motion-safe:[--dialog-away:translateY(100%)] sm:max-w-md sm:gap-4 sm:p-6"
      >
        <DialogHeader>
          <DialogTitle className="text-xl font-semibold">Choose your avatar</DialogTitle>
          <DialogDescription>Everyone in the lobby sees it right away.</DialogDescription>
        </DialogHeader>
        <div className="rounded-xl border bg-muted px-3 py-2 text-center">
          <p className="text-xs leading-snug text-muted-foreground sm:text-sm">
            <strong className="font-semibold text-foreground">{selected.label}:</strong>{' '}
            {selected.tagline}
          </p>
        </div>
        <RadioGroupPrimitive.Root
          value={avatar}
          onValueChange={value => onChoose(value as Avatar)}
          aria-label="Avatar"
          className="grid grid-cols-4 gap-1 sm:gap-2"
        >
          {avatars.map(option => (
            <RadioGroupPrimitive.Item
              key={option}
              value={option}
              aria-label={AVATAR_METADATA[option].label}
              className="relative grid cursor-pointer grid-cols-[minmax(0,1fr)] content-start justify-items-center gap-1.5 rounded-xl border-2 border-transparent px-0.5 py-1.5 outline-none transition-colors hover:bg-interactive-hover focus-visible:ring-3 focus-visible:ring-ring/50 data-checked:border-primary data-checked:bg-accent sm:px-1.5"
            >
              <PlayerAvatar
                avatar={option}
                className="aspect-square size-auto w-full max-w-16 rounded-full ring-2 ring-border/70 dark:ring-stage-line/40 sm:max-w-20"
              />
              <span className="text-center text-xs leading-tight font-medium text-pretty">{AVATAR_METADATA[option].label}</span>
              <RadioGroupPrimitive.Indicator className="absolute -top-1.5 -right-1.5 grid size-5 place-items-center rounded-full bg-primary text-primary-foreground motion-safe:animate-badge-pop">
                <Check aria-hidden className="size-3.5" strokeWidth={3} />
              </RadioGroupPrimitive.Indicator>
            </RadioGroupPrimitive.Item>
          ))}
        </RadioGroupPrimitive.Root>
        {error ? <p role="alert" className="text-sm font-medium text-destructive">{error}</p> : null}
        <div className="flex items-center gap-2">
          <Button type="button" variant="outline" className="h-12 gap-2 px-4 text-base active:scale-[0.98] sm:h-11" onClick={pickRandom}>
            <Shuffle aria-hidden className="size-4" />
            Random
          </Button>
          <DialogClose asChild>
            <Button type="button" className="h-12 flex-1 text-base active:scale-[0.98] sm:h-11">Done</Button>
          </DialogClose>
        </div>
      </DialogContent>
    </Dialog>
  )
}
