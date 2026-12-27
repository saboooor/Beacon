import { component$ } from '@qwik.dev/core';
import { Link, type DocumentHead } from '@qwik.dev/router';
import ArrowRight from 'lucide-icons-qwik/icons/ArrowRight';

export const head: DocumentHead = {
  title: 'Page not found — Beacon',
  meta: [{ name: 'robots', content: 'noindex' }],
};

export default component$(() => (
  <section class="mx-auto max-w-3xl">
    <p class="mb-4 font-semibold text-cyan-200">Error 404</p>
    <h1 class="text-5xl font-bold tracking-tight">Page not found.</h1>
    <Link
      href="/"
      class="lum-btn lum-grad-bg-lum-accent rounded-lum-2 mt-8 inline-flex! text-gray-950!"
    >
      Back to Beacon <ArrowRight size={17} aria-hidden="true" />
    </Link>
  </section>
));
