import { defineConfig, minimal2023Preset } from '@vite-pwa/assets-generator/config';

// Gera os ícones PNG do PWA (64/192/512, maskable 512, apple-touch 180 e favicon.ico)
// a partir de public/logo.svg. Rode `npm run generate-pwa-assets` quando o logo mudar
// e versione os arquivos gerados em public/.
export default defineConfig({
  headLinkOptions: { preset: '2023' },
  preset: {
    ...minimal2023Preset,
    maskable: { ...minimal2023Preset.maskable, resizeOptions: { background: '#17663F' } },
    apple: { ...minimal2023Preset.apple, resizeOptions: { background: '#17663F' } },
  },
  images: ['public/logo.svg'],
});
