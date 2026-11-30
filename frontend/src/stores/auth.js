import { defineStore } from 'pinia'
import * as authApi from '../api/auth'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('wo_token') || '',
    user: JSON.parse(localStorage.getItem('wo_user') || 'null')
  }),
  getters: {
    isLoggedIn: (state) => Boolean(state.token),
    role: (state) => state.user?.role,
    isAdmin: (state) => state.user?.role === 'ADMIN',
    isStaff: (state) => state.user?.role === 'AGENT' || state.user?.role === 'ADMIN'
  },
  actions: {
    async login(payload) {
      const data = await authApi.login(payload)
      this.token = data.token
      this.user = data.user
      localStorage.setItem('wo_token', data.token)
      localStorage.setItem('wo_user', JSON.stringify(data.user))
    },
    async refresh() {
      if (!this.token) return
      const user = await authApi.me()
      this.user = user
      localStorage.setItem('wo_user', JSON.stringify(user))
    },
    logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem('wo_token')
      localStorage.removeItem('wo_user')
    }
  }
})
