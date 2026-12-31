import React, { useState } from 'react'
import LoginPage from './pages/LoginPage'
import SearchPage from './pages/SearchPage'
import { auth } from './auth'

export default function App() {
  const [loggedIn, setLoggedIn] = useState(false)

  function handleLogin() {
    setLoggedIn(true)
  }

  function handleLogout() {
    auth.clearSession()
    setLoggedIn(false)
  }

  if (!loggedIn) {
    return <LoginPage onLogin={handleLogin} />
  }

  return <SearchPage onLogout={handleLogout} />
}
