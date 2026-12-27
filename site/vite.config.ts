import { defineConfig } from 'vite-plus';
import { qwikVite } from '@qwik.dev/core/optimizer';
import { qwikRouter } from '@qwik.dev/router/vite';
import tailwindcss from '@tailwindcss/vite';
import { fmt, lint } from './vite.lint';

export default defineConfig(({ isPreview }) => ({
  lint,
  fmt,
  resolve: {
    tsconfigPaths: true,
  },
  // Preview serves the generated HTML directly from dist.
  plugins: isPreview ? [] : [qwikRouter(), qwikVite(), tailwindcss()],
  ssr: {
    noExternal: ['lucide-icons-qwik', '@luminescent/ui-qwik'],
  },
  server: {
    headers: {
      'Cache-Control': 'public, max-age=0',
    },
  },
  preview: {
    headers: {
      'Cache-Control': 'public, max-age=600',
    },
  },
}));
