import { Navigate, Route, Routes } from 'react-router'
import { HostLayout } from './components/layout/HostLayout'
import { NotFoundPage } from './components/layout/NotFoundPage'
import { MyGamesPage } from './features/host-games/MyGamesPage'
import { Playground } from './features/playground/Playground'

export default function App() {
  return (
    <Routes>
      {/* The fixture-backed playground stays at / until the join screen takes it (WEB-5). */}
      <Route path="/" element={<Playground />} />
      <Route path="/host" element={<HostLayout />}>
        <Route index element={<Navigate to="games" replace />} />
        <Route path="games" element={<MyGamesPage />} />
      </Route>
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  )
}
