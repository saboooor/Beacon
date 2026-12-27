import { component$ } from '@qwik.dev/core';
import { Link } from '@qwik.dev/router';
import ArrowUpRight from 'lucide-icons-qwik/icons/ArrowUpRight';
import { issues, releases, repository } from '~/content';
import icon from '../../../docs/media/beacon-logo.png?w=96&format=webp';

export const Footer = component$(() => (
  <footer class="mt-24 border-t border-white/10 px-5 pt-10 pb-32 sm:pb-10">
    <div class="mx-auto flex max-w-6xl flex-wrap items-start justify-between gap-6 sm:px-3">
      <div>
        <Link
          href="/"
          class="lum-btn lum-btn-p-1 lum-bg-transparent -ml-2 text-lg font-bold"
        >
          <img
            src={icon}
            width="27"
            height="27"
            alt="Beacon logo"
            aria-hidden="true"
          />{' '}
          Beacon
        </Link>
        <p class="mt-2 text-sm leading-relaxed text-gray-400">
          A fork of{' '}
          <a
            class="text-gray-200 hover:underline"
            href="https://github.com/DhananjayBhosale/hilight-studio"
          >
            HiLight Studio
          </a>{' '}
          · MIT licensed
          <br />
          Independent of Google. Pixel is a trademark of Google LLC.
        </p>
      </div>
      <div class="flex flex-wrap gap-x-5 gap-y-4 text-sm text-gray-200">
        <Link href="/guide/" class="hover:underline">
          Setup guide
        </Link>
        <Link href="/support/" class="hover:underline">
          Support
        </Link>
        <Link href="/privacy/" class="hover:underline">
          Privacy
        </Link>
        {[
          { href: releases, label: 'Releases' },
          { href: issues, label: 'Report an issue' },
          { href: repository, label: 'Source' },
        ].map(({ href, label }) => (
          <a
            key={href}
            class="flex items-center gap-1 hover:underline"
            href={href}
          >
            {label} <ArrowUpRight size={14} aria-hidden="true" />
          </a>
        ))}
      </div>
    </div>
  </footer>
));
