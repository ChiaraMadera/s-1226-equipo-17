import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'
import { VitePWA } from 'vite-plugin-pwa'
import { configDefaults } from 'vitest/config'

export default defineConfig({
  plugins: [
    react(),
    VitePWA({
      registerType: 'autoUpdate',
      // El service worker guarda solo la app (HTML, JS, CSS, íconos).
      // Los datos de las OT van en IndexedDB (ver src/db).
      workbox: {
        globPatterns: ['**/*.{js,css,html,svg,png,ico,webmanifest}'],
        navigateFallback: '/index.html',
        navigateFallbackDenylist: [/^\/api\//],
      },
      manifest: {
        name: 'FieldFlow',
        short_name: 'FieldFlow',
        description: 'Gestión de órdenes de trabajo en campo',
        lang: 'es',
        start_url: '/',
        display: 'standalone',
        background_color: '#ffffff',
        theme_color: '#111111',
        icons: [{ src: 'favicon.svg', sizes: 'any', type: 'image/svg+xml', purpose: 'any' }],
      },
    }),
  ],
  test: {
    environment: 'node',
    // e2e/ son los tests de Playwright (`npm run test:e2e`), no de Vitest.
    exclude: [...configDefaults.exclude, 'e2e/**'],
    // Por defecto en node; los tests de interacción eligen jsdom con `// @vitest-environment jsdom`.
    setupFiles: ['./src/test/setup.ts', './src/test/setupDom.ts'],
  },
})
