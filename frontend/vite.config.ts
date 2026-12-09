/// <reference types="vitest/config" />
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig, loadEnv } from 'vite';
import { VitePWA } from 'vite-plugin-pwa';

/**
 * Caminhos servidos pelo backend. Em dev o Vite faz proxy deles (em produção, o nginx), para o
 * front e a API ficarem na mesma origem e o cookie de sessão ser first-party.
 * `/login` em si é rota do front: só `/login/oauth2` (callback do Google) vai para o backend.
 */
const CAMINHOS_BACKEND = ['/api', '/actuator', '/oauth2', '/login/oauth2', '/logout'];

export default defineConfig(({ mode }) => {
  // BACKEND_URL pode vir do ambiente ou de frontend/.env.local (não vai para o bundle).
  const backendUrl = loadEnv(mode, process.cwd(), '').BACKEND_URL || 'http://localhost:8080';
  const proxy = Object.fromEntries(
    // xfwd: manda X-Forwarded-* para o Spring montar o redirect_uri com o host do front.
    CAMINHOS_BACKEND.map((caminho) => [caminho, { target: backendUrl, xfwd: true }]),
  );

  return {
    server: { proxy },
    preview: { proxy },
    plugins: [
      react(),
      tailwindcss(),
      VitePWA({
        registerType: 'autoUpdate',
        includeAssets: ['favicon.ico', 'favicon.svg', 'logo.svg', 'apple-touch-icon-180x180.png'],
        manifest: {
          name: 'Goalfather — O fantasy da Garela',
          short_name: 'Goalfather',
          description: 'O fantasy do Brasileirão da Garela.',
          lang: 'pt-BR',
          start_url: '/',
          scope: '/',
          display: 'standalone',
          orientation: 'portrait',
          theme_color: '#17663F',
          background_color: '#F6F5F0',
          icons: [
            { src: 'pwa-64x64.png', sizes: '64x64', type: 'image/png' },
            { src: 'pwa-192x192.png', sizes: '192x192', type: 'image/png' },
            { src: 'pwa-512x512.png', sizes: '512x512', type: 'image/png' },
            {
              src: 'maskable-icon-512x512.png',
              sizes: '512x512',
              type: 'image/png',
              purpose: 'maskable',
            },
          ],
        },
        workbox: {
          navigateFallback: '/index.html',
          // Rotas do backend (API e fluxo OAuth2) nunca caem no index.html do service worker.
          navigateFallbackDenylist: [
            /^\/api\//,
            /^\/actuator\//,
            /^\/oauth2\//,
            /^\/login\/oauth2\//,
            /^\/logout/,
          ],
        },
      }),
    ],
    test: {
      environment: 'jsdom',
      globals: false,
      setupFiles: ['./src/test/setup.ts'],
      css: false,
    },
  };
});
