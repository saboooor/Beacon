import { component$, useSignal } from '@qwik.dev/core';
import { Link, type DocumentHead } from '@qwik.dev/router';
import ArrowRight from 'lucide-icons-qwik/icons/ArrowRight';
import ArrowUpRight from 'lucide-icons-qwik/icons/ArrowUpRight';
import AudioLines from 'lucide-icons-qwik/icons/AudioLines';
import BatteryCharging from 'lucide-icons-qwik/icons/BatteryCharging';
import BellRing from 'lucide-icons-qwik/icons/BellRing';
import FlaskConical from 'lucide-icons-qwik/icons/FlaskConical';
import Moon from 'lucide-icons-qwik/icons/Moon';
import ShieldCheck from 'lucide-icons-qwik/icons/ShieldCheck';
import Sparkles from 'lucide-icons-qwik/icons/Sparkles';
import { LightPreview } from '~/components/LightPreview';
import { models, repository } from '~/content';
import Apps from '../../../docs/media/screen-apps.JPEG?url';
import Style from '../../../docs/media/screen-style1.JPEG?url';
import Media from '../../../docs/media/screen-style2.JPEG?url';
import Settings from '../../../docs/media/screen-settings.JPEG?url';

export const head: DocumentHead = {
  title: 'Beacon — Custom LED alerts for Pixel 11 Pro',
  meta: [
    {
      name: 'description',
      content:
        'Give apps and chats their own light patterns on the eight rear LEDs of your Pixel 11 Pro. Try the preview and learn how to set up Beacon.',
    },
  ],
};

const features = [
  {
    name: 'Recognize a message',
    short: 'Alerts',
    icon: BellRing,
    detail:
      'Give a chat a teal wave and your email an amber pulse. Pending alerts can take turns without a dark gap, then stop when you unlock.',
    image: Apps,
    alt: 'Beacon Apps tab with individual app rules and their light patterns',
  },
  {
    name: 'Make a pattern yours',
    short: 'Styles',
    icon: Sparkles,
    detail:
      'Try a comet, a heartbeat or a moving gradient. Set a color for each LED, tune the speed and save a preset to share.',
    image: Style,
    alt: 'Beacon Style tab showing the effect tester and saved presets',
  },
  {
    name: 'Match your music',
    short: 'Music',
    icon: AudioLines,
    detail:
      'Use colors from the album cover. Fill the ring with a volume meter, pulse it to the bass or assign a frequency range to each LED.',
    image: Media,
    alt: 'Album artwork, an extracted color palette and a custom battery gauge in Beacon',
  },
  {
    name: 'Choose when to go dark',
    short: 'Quiet',
    icon: Moon,
    detail:
      'Set quiet hours by day, pause in Battery Saver or only let alerts light up when your phone is face down.',
    image: Settings,
    alt: 'Beacon settings with auto-off, face-down and quiet hours controls',
  },
];

export default component$(() => {
  const selected = useSignal(0);
  const feature = features[selected.value];

  return (
    <>
      <section class="grid items-center gap-5 pt-3 sm:gap-12 lg:grid-cols-[1fr_1.04fr] lg:gap-4 lg:pt-16 lg:pb-10">
        <div class="flex flex-col items-start">
          <p class="mb-5 flex items-center gap-2 text-sm font-semibold text-cyan-200">
            <FlaskConical size={17} aria-hidden="true" /> Experimental · Android
            17
          </p>
          <h1 class="text-[clamp(2.65rem,5.2vw,4.45rem)] leading-[1.02] font-bold tracking-[-.06em] text-white">
            Give every alert
            <br />
            <span class="bg-linear-to-r from-cyan-200 via-blue-200 to-pink-200 bg-clip-text text-transparent">
              its own light.
            </span>
          </h1>
          <p class="mt-5 max-w-[26rem] text-base leading-relaxed text-gray-200 sm:text-xl">
            Tell who’s messaging without turning your phone over. Beacon puts
            colors and patterns on the eight rear LEDs of your Pixel 11 Pro.
          </p>
          <div class="mt-6 flex flex-wrap items-center gap-2 sm:mt-8 sm:gap-3">
            <Link
              href="/guide/"
              class="lum-btn lum-grad-bg-lum-accent text-gray-950! rounded-lum-2 px-3 py-3 text-sm sm:px-5 sm:text-base font-bold"
            >
              Set up Beacon <ArrowRight size={19} aria-hidden="true" />
            </Link>
            <a
              href={repository}
              class="lum-btn lum-grad-bg-lum-card-bg rounded-lum-2 px-3 py-3 text-sm sm:px-5 sm:text-base"
            >
              View source <ArrowUpRight size={17} aria-hidden="true" />
            </a>
          </div>
        </div>
        <LightPreview />
      </section>

      <div class="mt-16 flex flex-wrap items-center justify-center gap-x-6 gap-y-2 border-y border-white/10 py-5 text-sm text-gray-200 sm:text-base">
        <span class="font-semibold text-gray-400">Supported devices</span>
        {models.map((model) => (
          <span key={model}>{model}</span>
        ))}
      </div>

      <section
        id="lights"
        class="mt-20 grid scroll-mt-28 items-center gap-5 lg:mt-28 lg:grid-cols-2 lg:gap-10"
      >
        <div>
          <h2 class="text-4xl font-bold tracking-tight sm:text-5xl">
            A light you can read.
          </h2>
          <p class="mt-4 mb-7 text-lg leading-relaxed text-gray-300">
            Pick an example to see it in the app.
          </p>
          <div
            class="grid grid-cols-4 gap-1.5 lg:grid-cols-1 lg:gap-2"
            role="group"
            aria-label="App screenshots"
          >
            {features.map(({ name, short, icon: Icon, detail }, index) => (
              <button
                key={name}
                type="button"
                aria-pressed={selected.value === index}
                aria-controls="screen"
                class={{
                  'lum-card rounded-lum-2 items-center! gap-1.5 p-2.5 text-left lg:flex-row! lg:items-start! lg:gap-4 lg:p-4': true,
                  'lum-grad-bg-lum-accent/15': selected.value === index,
                  'lum-bg-transparent hover:lum-bg-lum-card-bg':
                    selected.value !== index,
                }}
                onClick$={() => {
                  selected.value = index;
                }}
              >
                <Icon
                  size={22}
                  class="mt-0.5 shrink-0 text-cyan-200"
                  aria-hidden="true"
                />
                <span class="text-sm font-semibold lg:hidden">{short}</span>
                <span class="hidden flex-col gap-1.5 lg:flex">
                  <span class="text-lg font-semibold">{name}</span>
                  <span class="leading-relaxed text-gray-200">{detail}</span>
                </span>
              </button>
            ))}
          </div>
        </div>
        <div
          id="screen"
          class="relative isolate flex flex-col items-center justify-center gap-6"
          aria-live="polite"
        >
          <div class="flex min-h-28 flex-col gap-1.5 sm:min-h-20 lg:hidden">
            <h3 class="text-lg font-semibold">{feature.name}</h3>
            <p class="leading-relaxed text-gray-200">{feature.detail}</p>
          </div>
          <div class="absolute inset-x-14 inset-y-12 -z-10 rounded-full bg-linear-to-tr from-cyan-500/15 to-violet-400/20 blur-3xl" />
          <img
            src={feature.image}
            width="1000"
            height="2226"
            class="h-auto w-64 rounded-[2.4rem] border-[6px] border-gray-700 bg-gray-950 shadow-2xl sm:w-72"
            loading="lazy"
            alt={feature.alt}
          />
        </div>
      </section>

      <section class="mt-20 grid gap-5 sm:grid-cols-2 lg:mt-28">
        <div class="lum-card lum-grad-bg-lum-card-bg rounded-lum-3 items-start! gap-4 p-7 sm:p-9">
          <BatteryCharging size={30} class="text-cyan-200" aria-hidden="true" />
          <h2 class="text-2xl font-bold tracking-tight">
            See how far it’s charged
          </h2>
          <p class="leading-relaxed text-gray-200">
            Fill the ring as the battery charges. Choose a brief signal or a
            continuous gauge with a gently pulsing edge.
          </p>
          <Link
            href="/guide/#signals"
            class="lum-btn lum-bg-transparent -ml-2 mt-auto p-2 text-cyan-200!"
          >
            Set up device signals <ArrowRight size={17} aria-hidden="true" />
          </Link>
        </div>
        <div class="lum-card lum-grad-bg-lum-card-bg rounded-lum-3 items-start! gap-4 p-7 sm:p-9">
          <ShieldCheck size={30} class="text-pink-200" aria-hidden="true" />
          <h2 class="text-2xl font-bold tracking-tight">
            Keep your rules on your phone
          </h2>
          <p class="leading-relaxed text-gray-200">
            Beacon matches notifications on your device. You decide which
            permissions to grant and when to export a backup.
          </p>
          <Link
            href="/privacy/"
            class="lum-btn lum-bg-transparent -ml-2 mt-auto p-2 text-pink-200!"
          >
            What Beacon can read <ArrowRight size={17} aria-hidden="true" />
          </Link>
        </div>
      </section>
    </>
  );
});
