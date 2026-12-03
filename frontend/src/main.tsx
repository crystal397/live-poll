import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter, Route, Routes } from 'react-router-dom'
import { AdminHome, RequireAdmin } from './pages/Admin'
import { AdminEvent } from './pages/AdminEvent'
import { Home } from './pages/Home'
import { Join } from './pages/Join'
import { Present } from './pages/Present'
import './styles.css'

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<Home />} />
        <Route path="/j/:code" element={<Join />} />
        <Route path="/present/:code" element={<Present />} />
        <Route path="/admin" element={<RequireAdmin><AdminHome /></RequireAdmin>} />
        <Route path="/admin/events/:id" element={<RequireAdmin><AdminEvent /></RequireAdmin>} />
        <Route path="*" element={<Home />} />
      </Routes>
    </BrowserRouter>
  </StrictMode>,
)
