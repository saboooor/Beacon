import { component$ } from '@qwik.dev/core';
import { Link, type DocumentHead } from '@qwik.dev/router';
import ArrowUpRight from 'lucide-icons-qwik/icons/ArrowUpRight';
import AudioLines from 'lucide-icons-qwik/icons/AudioLines';
import BellRing from 'lucide-icons-qwik/icons/BellRing';
import Layers from 'lucide-icons-qwik/icons/Layers';
import ShieldCheck from 'lucide-icons-qwik/icons/ShieldCheck';
import Smartphone from 'lucide-icons-qwik/icons/Smartphone';
import { repository } from '~/content';

export const head: DocumentHead = {
  title: 'Privacy and permissions — Beacon',
  meta: [
    {
      name: 'description',
      content:
        'Learn which data Beacon uses to match notifications, identify media colors and drive the rear LEDs. Manage permissions, remembered chats and exports.',
    },
  ],
};

const permissions = [
  {
    name: 'Notification access',
    icon: BellRing,
    detail:
      'Android grants access to incoming notifications across apps. Beacon checks the app, channel, sender, chat, title and message text to match rules. It can also recognize calls and changes to Do Not Disturb. Message bodies stay out of saved rules and the notification inspector.',
  },
  {
    name: 'Media and the music visualizer',
    icon: AudioLines,
    detail:
      'Album colors, track progress and the silent sample need no audio access. The optional visualizer uses Android’s Microphone permission and audio settings access for playback levels. Android Visualizer reads the output mix, which may include other sounds. With your approval, Shizuku can analyze media playback in memory if Android gives no signal. Neither source opens the microphone, records the screen or saves or uploads audio.',
  },
  {
    name: 'Apps and contacts',
    icon: Layers,
    detail:
      'Usage access tells a foreground rule which app is open. The GitHub edition can list installed apps. The Play edition uses launcher apps and apps learned from notifications. If you pick a contact, Beacon reads the selected name.',
  },
  {
    name: 'Camera and microphone activity',
    icon: ShieldCheck,
    detail:
      'Optional privacy rules ask Android which apps are using a camera or microphone. Beacon uses the activity signal without opening either sensor or receiving recordings.',
  },
  {
    name: 'Phone position and notification posting',
    icon: Smartphone,
    detail:
      'Face-down mode uses motion sensors to decide when to light up. Android may show an ongoing notification. Posting permission also lets Beacon send a test alert and optional recovery notices. Reading alerts is a separate permission.',
  },
];

export default component$(() => (
  <article class="mx-auto max-w-3xl">
    <p class="mb-4 font-semibold text-cyan-200">Privacy and permissions</p>
    <h1 class="text-5xl leading-[1.05] font-bold tracking-tight sm:text-6xl">
      What Beacon can see.
    </h1>
    <p class="mt-5 text-lg leading-relaxed text-gray-200">
      Beacon runs its light rules locally. You don’t need an account. The light
      preview on this site runs in your browser and has no access to your phone.
    </p>
    <div class="mt-12 flex flex-col gap-4">
      {permissions.map(({ name, icon: Icon, detail }) => (
        <section
          key={name}
          class="lum-card lum-grad-bg-lum-card-bg rounded-lum-2 items-start! gap-2 p-6"
        >
          <h2 class="flex items-center gap-3 text-xl font-bold">
            <Icon size={21} class="shrink-0 text-cyan-200" aria-hidden="true" />{' '}
            {name}
          </h2>
          <p class="leading-relaxed text-gray-200">{detail}</p>
        </section>
      ))}
    </div>
    <section class="mt-12 space-y-4">
      <h2 class="text-3xl font-bold tracking-tight">What stays on the phone</h2>
      <p class="leading-relaxed text-gray-200">
        Beacon saves preferences, presets, your rules and remembered
        conversation names and identifiers. Clear remembered chats in Settings
        or revoke access in Android settings. Named rules remain until you
        delete them.
      </p>
      <p class="leading-relaxed text-gray-200">
        Beacon excludes these settings from automatic cloud backup and device
        transfer. Shizuku sends lighting settings directly to the renderer. The
        ADB and root helpers use local files that can include package names for
        camera and microphone rules. During visualization, one file holds the
        latest LED brightness values, a session ID and timestamps. Beacon
        removes it on normal stop.
      </p>
      <p class="leading-relaxed text-gray-200">
        Rule exports can contain app names, chat identifiers, contact names and
        keywords. Review a backup before sharing it. Keep a separate copy if you
        need to reinstall.
      </p>
    </section>
    <section class="mt-12 space-y-4">
      <h2 class="text-3xl font-bold tracking-tight">When Beacon connects</h2>
      <p class="leading-relaxed text-gray-200">
        The GitHub edition contacts GitHub when you check for updates. The Play
        build uses Google Play for updates and optional supporter purchases.
        Beacon remembers supporter status locally. Neither edition sends
        notification content to the project.
      </p>
      <div class="flex flex-wrap gap-2">
        <a
          class="lum-btn lum-grad-bg-lum-card-bg rounded-lum-2"
          href={repository + '/blob/beacon/PRIVACY.md'}
        >
          Project privacy policy <ArrowUpRight size={16} aria-hidden="true" />
        </a>
        <Link class="lum-btn lum-bg-transparent rounded-lum-2" href="/guide/">
          Setup guide
        </Link>
      </div>
    </section>
  </article>
));
