import http from './http'

export const login = (payload) => http.post('/auth/login', payload)
export const me = () => http.get('/auth/me')
