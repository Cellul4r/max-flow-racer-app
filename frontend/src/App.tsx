import { lazy, Suspense } from 'react'
import { Navigate, Route, Routes } from 'react-router'
import { HostLayout } from './components/layout/HostLayout'
import { NotFoundPage } from './components/layout/NotFoundPage'
import { MyGamesPage } from './features/host-games/MyGamesPage'
import { EditorSkeleton } from './features/game-editor/EditorSkeleton'
import { loadEditGamePage, loadNewGamePage } from './features/game-editor/load'
import { Playground } from './features/playground/Playground'

const NewGamePage = lazy(loadNewGamePage)
const EditGamePage = lazy(loadEditGamePage)
const JoinPage = lazy(() => import('./features/join/JoinPage'))
const PlayerLobbyPage = lazy(() => import('./features/player-lobby/PlayerLobbyPage'))
const HostSessionPage = lazy(() => import('./features/host-session/HostSessionPage'))

export default function App() {
  return (
    <Routes>
      {/* The fixture-backed playground stays at / until the introduction page takes it. */}
      <Route path="/" element={<Playground />} />
      <Route path="/join" element={<Suspense fallback={<BlankPage />}><JoinPage /></Suspense>} />
      <Route path="/lobby" element={<Suspense fallback={<BlankPage />}><PlayerLobbyPage /></Suspense>} />
      <Route path="/host" element={<HostLayout />}>
        <Route index element={<Navigate to="games" replace />} />
        <Route path="games" element={<MyGamesPage />} />
        <Route path="games/new" element={<Suspense fallback={<EditorSkeleton />}><NewGamePage /></Suspense>} />
        <Route path="games/:gameId/edit" element={<Suspense fallback={<EditorSkeleton />}><EditGamePage /></Suspense>} />
      </Route>
      {/* Kahoot-style projector session runs outside HostLayout with its own minimal ProjectorHeader. */}
      <Route
        path="/host/sessions/:sessionId"
        element={<Suspense fallback={<BlankPage />}><HostSessionPage /></Suspense>}
      />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}

/** Holds the page's background while its code loads. */
function BlankPage() {
  return <div className="min-h-dvh bg-background" />
}
