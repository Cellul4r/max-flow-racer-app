import { CenteredMessage } from '@/components/session/CenteredMessage'

export function OpeningNetwork() {
  return <CenteredMessage><p role="status" className="text-muted-foreground">Opening your network…</p></CenteredMessage>
}
