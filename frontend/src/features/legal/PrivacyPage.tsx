import { getContactEmail } from './contactEmail'
import { LegalPageFrame } from './LegalPageFrame'

/** Public Privacy Policy page (`/privacy`). */
export default function PrivacyPage() {
  const contactEmail = getContactEmail()

  return (
    <LegalPageFrame
      title="Privacy Policy"
      heading="Privacy Policy"
      updated="December 28, 2026"
      otherLink={{ to: '/terms', label: 'Terms of use' }}
    >
      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">1. Overview</h2>
        <p className="text-pretty text-muted-foreground">
          MaxFlow Racer is an educational web application for practicing maximum-flow network problems
          and hosting live classroom races. We collect only the information needed to run host accounts,
          save classroom games, and score live rounds.
        </p>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">2. Host accounts</h2>
        <ul className="grid list-disc gap-2 pl-5 text-pretty text-muted-foreground">
          <li>
            <strong className="font-medium text-foreground">Email &amp; password accounts:</strong> We
            store your email address, confirmation status, and an Argon2id cryptographic hash of your
            password. We never store plain-text passwords.
          </li>
          <li>
            <strong className="font-medium text-foreground">Log in with Google:</strong> If you choose
            Google sign-in, we request basic identity information only (<code className="font-mono text-sm">openid</code>,{' '}
            <code className="font-mono text-sm">email</code>, and <code className="font-mono text-sm">profile</code>)
            so we know your Google account identifier and verified email address. We do not request access
            to Google Drive, Gmail, Calendar, or Contacts.
          </li>
          <li>
            <strong className="font-medium text-foreground">Classroom content:</strong> We store the game
            configurations, problems, and live session results you create and host.
          </li>
        </ul>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">3. Players &amp; practice mode</h2>
        <p className="text-pretty text-muted-foreground">
          Students and players do not create accounts or provide email addresses. When joining a live
          game with a 6-digit PIN, we store only the chosen nickname, avatar, moves, and round scores
          for that session. Solo practice in the Playground runs in your browser tab.
        </p>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">4. Cookies &amp; browser storage</h2>
        <p className="text-pretty text-muted-foreground">
          We use strictly necessary cookies and local browser preferences only — no advertising cookies
          and no third-party analytics trackers:
        </p>
        <ul className="grid list-disc gap-2 pl-5 text-pretty text-muted-foreground">
          <li>
            <strong className="font-medium text-foreground">Host login cookie (<code className="font-mono text-sm">__Host-mfr_login</code>):</strong> Keeps
            a signed-in host authenticated (expires after 30 minutes of inactivity or 8–10 hours total).
          </li>
          <li>
            <strong className="font-medium text-foreground">Player seat cookie (<code className="font-mono text-sm">mfr_seat</code>):</strong> Reconnects
            a player to their exact seat and round progress if their connection drops during a live game.
          </li>
          <li>
            <strong className="font-medium text-foreground">Local storage:</strong> Remembers your
            light/dark appearance preference (<code className="font-mono text-sm">mfr-theme</code>) and
            host audio mute settings on your device.
          </li>
        </ul>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">5. Emails we send</h2>
        <p className="text-pretty text-muted-foreground">
          We send transactional account emails only: address confirmation links, password reset links,
          and security notifications when a password is changed or Google login is linked. We never send
          marketing emails.
        </p>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">6. Sharing, retention &amp; contact</h2>
        <p className="text-pretty text-muted-foreground">
          We never sell or rent user data or share it with advertisers. Data stays on our application
          database and hosting infrastructure (plus SMTP transport solely for delivering transactional
          emails).{' '}
          {contactEmail ? (
            <>
              For privacy questions or account deletion requests, email{' '}
              <a
                href={`mailto:${contactEmail}`}
                className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                {contactEmail}
              </a>
              .
            </>
          ) : (
            <>For privacy questions or account deletion requests, please contact the site operator.</>
          )}
        </p>
      </section>
    </LegalPageFrame>
  )
}
