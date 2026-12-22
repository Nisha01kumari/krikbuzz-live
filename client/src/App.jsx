import { useEffect, useState } from 'react'
import './App.css'

function App() {
  // status can be: "loading", "ok" or "error"
  const [status, setStatus] = useState('loading')

  // Runs once, when the page first appears.
  useEffect(() => {
    fetch('/api/health')
      .then((res) => {
        if (!res.ok) throw new Error('Bad response')
        return res.json()
      })
      .then((data) => setStatus(data.status === 'ok' ? 'ok' : 'error'))
      .catch(() => setStatus('error'))
  }, [])

  return (
    <main>
      <h1>Krikbuzz Live</h1>
      <p role="status">
        {status === 'loading' && 'Checking backend...'}
        {status === 'ok' && 'Backend: ok'}
        {status === 'error' && 'Backend: not reachable'}
      </p>
    </main>
  )
}

export default App