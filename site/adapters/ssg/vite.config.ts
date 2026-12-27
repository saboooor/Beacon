import { ssgAdapter } from '@qwik.dev/router/adapters/ssg/vite';
import { extendConfig } from '@qwik.dev/router/vite';
import { loadEnv } from 'vite-plus';
import baseConfig from '../../vite.config';

export default extendConfig(baseConfig, ({ mode }) => {
  const { VITE_SITE_ORIGIN } = loadEnv(mode, process.cwd());

  return {
    build: {
      ssr: true,
      rolldownOptions: {
        input: ['@qwik-router-config'],
      },
    },
    plugins: [
      ssgAdapter({
        origin: VITE_SITE_ORIGIN || 'http://localhost:4173',
        sitemapOutFile: VITE_SITE_ORIGIN ? 'sitemap.xml' : null,
      }),
    ],
  };
});
