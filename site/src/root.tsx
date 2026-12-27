import { component$ } from '@qwik.dev/core';
import { QwikRouterProvider, RouterOutlet } from '@qwik.dev/router';
import { RouterHead } from './components/Head';
import './global.css';

export default component$(() => (
  <QwikRouterProvider>
    <head>
      <meta charset="utf-8" />
      <RouterHead />
    </head>
    <body class="bg-bg font-display text-gray-50 antialiased selection:bg-cyan-200 selection:text-gray-950">
      <RouterOutlet />
    </body>
  </QwikRouterProvider>
));
