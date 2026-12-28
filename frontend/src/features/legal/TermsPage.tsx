import { getContactEmail } from './contactEmail'
import { LegalPageFrame } from './LegalPageFrame'

/** Public Terms of Use page (`/terms`). */
export default function TermsPage() {
  const contactEmail = getContactEmail()

  return (
    <LegalPageFrame
      title="Terms of Use"
      heading="Terms of Use"
      updated="December 28, 2026"
      otherLink={{ to: '/privacy', label: 'Privacy policy' }}
    >
      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">1. Educational use</h2>
        <p className="text-pretty text-muted-foreground">
          MaxFlow Racer is provided for teaching, studying, and practicing maximum-flow graph problems
          in classrooms or individual study. By creating a host account or joining a game, you agree
          to these terms.
        </p>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">2. Host responsibilities</h2>
        <p className="text-pretty text-muted-foreground">
          Hosts are responsible for keeping their login credentials secure, choosing appropriate titles
          and descriptions for classroom games, and moderating their own live lobbies (including removing
          disruptive player nicknames).
        </p>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">3. Acceptable use</h2>
        <ul className="grid list-disc gap-2 pl-5 text-pretty text-muted-foreground">
          <li>Do not spam PIN lookups, account registration, password reset requests, or live connections.</li>
          <li>Do not attempt to bypass authentication, seat isolation, or rate limits.</li>
          <li>Do not submit abusive nicknames or intentionally disrupt someone else&apos;s classroom game.</li>
        </ul>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">4. Availability &amp; no warranty</h2>
        <p className="text-pretty text-muted-foreground">
          MaxFlow Racer is provided &ldquo;as is&rdquo; without warranties of continuous uptime or fitness
          for a particular purpose. Live sessions and stored games may be reset or unavailable during
          maintenance or server updates.
        </p>
      </section>

      <section className="grid gap-2">
        <h2 className="text-xl font-semibold tracking-tight">5. Changes &amp; contact</h2>
        <p className="text-pretty text-muted-foreground">
          We may update these terms as the application evolves.{' '}
          {contactEmail ? (
            <>
              If you have questions about these terms, contact{' '}
              <a
                href={`mailto:${contactEmail}`}
                className="rounded-sm font-medium text-primary underline underline-offset-4 outline-none hover:text-primary-hover focus-visible:ring-3 focus-visible:ring-ring/50"
              >
                {contactEmail}
              </a>
              .
            </>
          ) : (
            <>If you have questions about these terms, please contact the site operator.</>
          )}
        </p>
      </section>
    </LegalPageFrame>
  )
}
