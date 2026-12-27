import { component$ } from '@qwik.dev/core';
import { Link, type DocumentHead } from '@qwik.dev/router';
import ArrowRight from 'lucide-icons-qwik/icons/ArrowRight';
import ArrowUpRight from 'lucide-icons-qwik/icons/ArrowUpRight';
import ChevronDown from 'lucide-icons-qwik/icons/ChevronDown';
import { issues } from '~/content';

export const head: DocumentHead = {
  title: 'Beacon support and troubleshooting',
  meta: [
    {
      name: 'description',
      content:
        'Find out why a light stayed dark, dimmed or kept playing. Recover the LED connection and keep your rules when updating Beacon.',
    },
  ],
};

const questions = [
  {
    title: 'The preview works. Why are the real lights off?',
    answer:
      'An on-screen preview works without a connection. Check the connection in Settings and try a short test in Style. If you restarted the phone, start Shizuku again or run the ADB command from this installation. For root, check the grant in your root manager.',
  },
  {
    title: 'Why didn’t a notification light up?',
    answer:
      'Check the main switch and notification access. In Settings, open the notification inspector and find the alert. Look for a different rule winning, Do Not Disturb, quiet hours or a screen or face-down condition. An ongoing media notification is handled separately.',
  },
  {
    title: 'How do I get the music visualizer working?',
    answer:
      'In Style, open Now playing media, choose Meter, Bands or Bass and try Preview sample. For live music, enable Show while playing and grant notification and audio access. Android labels the audio permission Microphone. Beacon uses playback only. If the player gives no signal, try the optional Shizuku fallback or switch the visualizer off to keep the album colors.',
  },
  {
    title: 'Why do the lights get dimmer?',
    answer:
      'Some patterns fade as they move. In Apps, Notification brightness boost raises the lit parts of an alert. At 100% the brightest LED reaches the rule’s brightness and dark frames stay dark. With safety limits on, sustained light still tapers after ten seconds and the LEDs periodically rest.',
  },
  {
    title: 'Can two chats take turns without a pause?',
    answer:
      'Choose Stay on until dismissed on both notification rules. Adjust the rotation interval in Settings. Beacon hands off directly between eligible alerts. A blink or a fade can still include dark frames. Enable the unlock option on each rule that should stop when you unlock.',
  },
  {
    title: 'Why is a light still on after I switch Beacon off?',
    answer:
      'Stop continuous charging and media lighting in Style. They can run independently of the main switch. Wait for cleanup, then use Retry LED cleanup in Settings if needed. Check the rear LEDs yourself. Android can report black while a physical LED is still lit.',
  },
  {
    title: 'How do I update without losing my rules?',
    answer:
      'Use the same edition and signing key. If Android reports a signature conflict, leave the installed app in place. Export app rules and presets separately before changing editions. The GitHub and Play builds use separate storage and permission grants.',
  },
];

export default component$(() => (
  <article class="mx-auto max-w-3xl">
    <p class="mb-4 font-semibold text-cyan-200">Support</p>
    <h1 class="text-5xl leading-[1.05] font-bold tracking-tight sm:text-6xl">
      Check your lights.
    </h1>
    <p class="mt-5 text-lg leading-relaxed text-gray-200">
      Start with the symptom you see on your Pixel.
    </p>
    <div class="mt-10 flex flex-col gap-3">
      {questions.map(({ title, answer }) => (
        <details key={title} class="lum-bg-lum-card-bg rounded-lum-2 group">
          <summary class="flex cursor-pointer list-none items-center justify-between gap-4 p-5 text-lg font-semibold">
            {title}
            <ChevronDown
              size={20}
              class="shrink-0 text-cyan-200 group-open:rotate-180"
              aria-hidden="true"
            />
          </summary>
          <p class="px-5 pb-5 leading-relaxed text-gray-200">{answer}</p>
        </details>
      ))}
    </div>
    <section class="mt-12 space-y-4">
      <h2 class="text-3xl font-bold tracking-tight">Report a problem</h2>
      <p class="leading-relaxed text-gray-200">
        Include your Pixel model, Android version, Beacon edition, connection
        method and what you saw on the rear LEDs. For a stuck light, use Copy
        LED diagnostics in Settings. Remove personal information before posting.
        Keep notification text and rule backups private.
      </p>
      <div class="flex flex-wrap gap-2">
        <a
          class="lum-btn lum-grad-bg-lum-accent rounded-lum-2 text-gray-950!"
          href={issues}
        >
          GitHub issues <ArrowUpRight size={16} aria-hidden="true" />
        </a>
        <Link
          class="lum-btn lum-grad-bg-lum-card-bg rounded-lum-2"
          href="/guide/"
        >
          Setup guide <ArrowRight size={16} aria-hidden="true" />
        </Link>
      </div>
    </section>
  </article>
));
