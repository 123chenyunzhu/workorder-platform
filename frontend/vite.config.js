import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// /api 代理：dev 与 preview 共用，便于用真实后端（或线上地址）验包后的产物
const apiProxy = {
  '/api': {
    target: process.env.VITE_API_TARGET || 'http://localhost:8080',
    changeOrigin: true
  }
}

export default defineConfig({
  plugins: [vue()],
  server: {
    port: 5173,
    proxy: apiProxy
  },
  preview: {
    port: 4173,
    proxy: apiProxy
  }
})
