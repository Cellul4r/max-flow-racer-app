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

export default function App() {
  return (
    <Routes>
      {/* The fixture-backed playground stays at / until the join screen takes it (WEB-5). */}
      <Route path="/" element={<Playground />} />
      <Route path="/host" element={<HostLayout />}>
        <Route index element={<Navigate to="games" replace />} />
        <Route path="games" element={<MyGamesPage />} />
        <Route path="games/new" element={<Suspense fallback={<EditorSkeleton />}><NewGamePage /></Suspense>} />
        <Route path="games/:gameId/edit" element={<Suspense fallback={<EditorSkeleton />}><EditGamePage /></Suspense>} />
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}
