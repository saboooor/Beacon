import { component$, Slot } from '@qwik.dev/core';
import { Footer } from '~/components/Footer';
import { Nav } from '~/components/Nav';

export default component$(() => (
  <>
    <a
      class="lum-btn lum-bg-cyan-200 fixed top-4 left-4 z-[999] -translate-y-40 text-gray-950 focus:translate-y-0"
      href="#main"
    >
      Skip to content
    </a>
    <Nav />
    <main
      id="main"
      tabIndex={-1}
      class="mx-auto min-h-[75svh] max-w-6xl px-5 pt-24 sm:px-8 md:pt-32"
    >
      <Slot />
    </main>
    <Footer />
  </>
));
