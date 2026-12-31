/**
 * In-memory auth store. Token is never persisted to localStorage/sessionStorage
 * so the browser cannot be trusted as an authority source.
 */
let _token = null
let _role  = null

export const auth = {
  setSession(token, role) {
    _token = token
    _role  = role
  },
  clearSession() {
    _token = null
    _role  = null
  },
  getToken() { return _token },
  getRole()  { return _role  },
  isLoggedIn() { return !!_token },
}
