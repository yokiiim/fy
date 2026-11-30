import vue from '@vitejs/plugin-vue'
import { defineConfig } from 'vite'

// https://vite.dev/config/
export default defineConfig({
  plugins: [vue()],
  server: {
    proxy: {
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      // AI 流式对话接口不在 /api 前缀下
      '/chat': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
})
