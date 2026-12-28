import { config } from 'zod'

// Zod tries out whether it may turn text into code (`new Function`), which makes large checks faster. Our real site
// forbids that (nginx's Content-Security-Policy, WEB-SECURITY SEC-3), and the browser would report every try.
// Zod tries it when the first form is described, so main.tsx imports this file before everything else.
config({ jitless: true })
