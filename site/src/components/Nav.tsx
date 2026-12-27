import { component$ } from '@qwik.dev/core';
import { Link, useLocation } from '@qwik.dev/router';
import { Nav as LumNav } from '@luminescent/ui-qwik';
import ArrowUpRight from 'lucide-icons-qwik/icons/ArrowUpRight';
import BookOpen from 'lucide-icons-qwik/icons/BookOpen';
import GitBranch from 'lucide-icons-qwik/icons/GitBranch';
import ShieldCheck from 'lucide-icons-qwik/icons/ShieldCheck';
import Sparkles from 'lucide-icons-qwik/icons/Sparkles';
import { repository } from '~/content';
import icon from '../../../docs/media/beacon-logo.png?w=96&format=webp';

const links = [
  { href: '/#lights', label: 'Features', icon: Sparkles },
  { href: '/guide/', label: 'Setup', icon: BookOpen },
  { href: '/privacy/', label: 'Privacy', icon: ShieldCheck },
];

export const Nav = component$(() => {
  const location = useLocation();
  return (
    <LumNav
      fixed
      floating
      nohamburger
      colorClass="lum-grad-bg-lum-accent/20"
      aria-label="Main navigation"
    >
      <Link
        q:slot="start"
        href="/"
        aria-label="Beacon home"
        class="lum-btn lum-bg-transparent rounded-lum-1 -m-1 text-xl font-bold tracking-tight"
      >
        <img
          src={icon}
          width="32"
          height="32"
          alt="Beacon logo"
          aria-hidden="true"
        />
        Beacon
      </Link>
      <div q:slot="end" class="flex items-center gap-2">
        {links.map(({ href, label, icon: Icon }) => (
          <Link
            key={href}
            href={href}
            aria-current={location.url.pathname === href ? 'page' : undefined}
            class="lum-btn lum-bg-transparent hover:lum-bg-nav-bg rounded-lum-2 hidden! p-2.5 sm:flex!"
          >
            <Icon size={18} strokeWidth={1.6} aria-hidden="true" />
            {label}
          </Link>
        ))}
        <a
          href={repository}
          class="lum-btn lum-grad-bg-lum-card-bg rounded-lum-2"
        >
          <GitBranch size={18} aria-hidden="true" /> GitHub{' '}
          <ArrowUpRight size={15} aria-hidden="true" />
        </a>
      </div>
      <div q:slot="mobile" class="flex w-full gap-1">
        {links.map(({ href, label, icon: Icon }) => (
          <Link
            key={href}
            href={href}
            aria-current={location.url.pathname === href ? 'page' : undefined}
            class="lum-btn lum-bg-transparent hover:lum-bg-nav-bg rounded-lum-1 flex-1 flex-col gap-1 p-2 text-xs"
          >
            <Icon size={20} strokeWidth={1.5} aria-hidden="true" />
            {label}
          </Link>
        ))}
      </div>
    </LumNav>
  );
});
