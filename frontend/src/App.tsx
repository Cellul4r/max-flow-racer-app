import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import { HostLayout } from './components/layout/HostLayout'
import { NotFoundPage } from './components/layout/NotFoundPage'
import { RequireHostAuth } from './features/auth/session/RequireHostAuth'
import { HomePage } from './features/home/HomePage'
import { MyGamesPage } from './features/host-games/MyGamesPage'
import { EditorSkeleton } from './features/game-editor/EditorSkeleton'
import { loadEditGamePage, loadNewGamePage } from './features/game-editor/load'

const LoginPage = lazy(() => import('./features/auth/login/LoginPage'))
const RegisterPage = lazy(() => import('./features/auth/login/RegisterPage'))
const ForgotPasswordPage = lazy(() => import('./features/auth/email-links/ForgotPasswordPage'))
const NewPasswordPage = lazy(() => import('./features/auth/email-links/NewPasswordPage'))
const ConfirmEmailPage = lazy(() => import('./features/auth/email-links/ConfirmEmailPage'))
const PrivacyPage = lazy(() => import('./features/legal/PrivacyPage'))
const TermsPage = lazy(() => import('./features/legal/TermsPage'))
const AccountPage = lazy(() => import('./features/auth/account/AccountPage'))
const NewGamePage = lazy(loadNewGamePage)
const EditGamePage = lazy(loadEditGamePage)
const Playground = lazy(() => import('./features/playground/Playground').then(module => ({ default: module.Playground })))
const JoinPage = lazy(() => import('./features/join/JoinPage'))
const PlayerLobbyPage = lazy(() => import('./features/player-lobby/PlayerLobbyPage'))
const HostSessionPage = lazy(() => import('./features/host-session/HostSessionPage'))

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<HomePage />} />
      <Route path="/join" element={<Suspense fallback={<BlankPage />}><JoinPage /></Suspense>} />
      <Route path="/lobby" element={<Suspense fallback={<BlankPage />}><PlayerLobbyPage /></Suspense>} />
      <Route path="/login" element={<Suspense fallback={<BlankPage />}><LoginPage /></Suspense>} />
      <Route path="/register" element={<Suspense fallback={<BlankPage />}><RegisterPage /></Suspense>} />
      <Route path="/forgot-password" element={<Suspense fallback={<BlankPage />}><ForgotPasswordPage /></Suspense>} />
      <Route path="/new-password" element={<Suspense fallback={<BlankPage />}><NewPasswordPage /></Suspense>} />
      <Route path="/confirm-email" element={<Suspense fallback={<BlankPage />}><ConfirmEmailPage /></Suspense>} />
      <Route path="/privacy" element={<Suspense fallback={<BlankPage />}><PrivacyPage /></Suspense>} />
      <Route path="/terms" element={<Suspense fallback={<BlankPage />}><TermsPage /></Suspense>} />
      {/* Practice: moves are checked and kept in this browser tab, and only a new network comes from the server. */}
      <Route path="/playground" element={<Suspense fallback={<BlankPage />}><Playground /></Suspense>} />
      <Route element={<RequireHostAuth />}>
        <Route path="/host" element={<HostLayout />}>
          <Route index element={<Navigate to="games" replace />} />
          <Route path="games" element={<MyGamesPage />} />
          <Route path="account" element={<Suspense fallback={<BlankPage />}><AccountPage /></Suspense>} />
          <Route path="games/new" element={<Suspense fallback={<EditorSkeleton />}><NewGamePage /></Suspense>} />
          <Route path="games/:gameId/edit" element={<Suspense fallback={<EditorSkeleton />}><EditGamePage /></Suspense>} />
        </Route>
        {/* Kahoot-style projector session runs outside HostLayout with its own minimal ProjectorHeader. */}
        <Route
          path="/host/sessions/:sessionId"
          element={<Suspense fallback={<BlankPage />}><HostSessionPage /></Suspense>}
        />
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}

/** Holds the page's background while its code loads. */
function BlankPage() {
  return <div className="min-h-dvh bg-background" />
}
