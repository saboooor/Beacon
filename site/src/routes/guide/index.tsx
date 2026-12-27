import { component$, useSignal } from '@qwik.dev/core';
import { Link, type DocumentHead } from '@qwik.dev/router';
import { ButtonContainer } from '@luminescent/ui-qwik';
import ArrowRight from 'lucide-icons-qwik/icons/ArrowRight';
import ArrowUpRight from 'lucide-icons-qwik/icons/ArrowUpRight';
import GitBranch from 'lucide-icons-qwik/icons/GitBranch';
import ShieldCheck from 'lucide-icons-qwik/icons/ShieldCheck';
import { models, releases, repository } from '~/content';

export const head: DocumentHead = {
  title: 'Set up Beacon on Pixel 11 Pro',
  meta: [
    {
      name: 'description',
      content:
        'Build or update Beacon, connect the LED renderer through Shizuku, ADB or root and test your first light rule.',
    },
  ],
};

const methods = [
  {
    name: 'Shizuku',
    value: 'shizuku',
    body: 'Start Shizuku using wireless debugging or a computer. Open Beacon, choose Shizuku in Settings and approve the request in Shizuku. Start Shizuku again after a reboot.',
    href: 'https://shizuku.rikka.app/guide/setup/',
    link: 'Shizuku setup',
  },
  {
    name: 'ADB',
    value: 'adb',
    body: 'Open Beacon once. Under Settings, select ADB and copy the command for your computer’s shell. Run it with the phone connected and USB debugging authorized. Use the command from your installed build again after rebooting or updating.',
    href: repository + '#adb',
    link: 'ADB instructions',
  },
  {
    name: 'Root',
    value: 'root',
    body: 'On an already rooted phone, open Beacon and turn on the main switch at the top right. Approve Beacon in your root manager and wait for the connection indicator. If you prefer to leave the phone unrooted, use Shizuku or ADB.',
    href: repository,
    link: 'Read the project guide',
  },
];

export default component$(() => {
  const selected = useSignal(methods[0]);
  return (
    <article class="mx-auto max-w-3xl">
      <p class="mb-4 font-semibold text-cyan-200">Setup guide</p>
      <h1 class="text-5xl leading-[1.05] font-bold tracking-tight sm:text-6xl">
        Your first light.
      </h1>
      <p class="mt-5 text-lg leading-relaxed text-gray-200">
        Beacon is experimental. You’ll need a {models.slice(0, 2).join(', ')} or{' '}
        {models[2]} running Android 17 and one way to connect to the LEDs.
      </p>

      <section class="mt-12 space-y-5">
        <h2 class="text-3xl font-bold tracking-tight">
          1. Get the right build
        </h2>
        <p class="leading-relaxed text-gray-200">
          Check the project’s releases for a signed Beacon APK. If none is
          available, clone the repository and build the GitHub edition with JDK
          21 and the Android 37.0 SDK.
        </p>
        <div class="flex flex-wrap gap-3">
          <a
            class="lum-btn lum-grad-bg-lum-accent text-gray-950! rounded-lum-2"
            href={releases}
          >
            Check releases <ArrowUpRight size={16} aria-hidden="true" />
          </a>
          <a
            class="lum-btn lum-grad-bg-lum-card-bg rounded-lum-2"
            href={repository}
          >
            <GitBranch size={16} aria-hidden="true" /> Source code
          </a>
        </div>
        <div class="lum-card lum-grad-bg-lum-card-bg rounded-lum-2 min-w-0 p-5">
          <h3 class="font-semibold">From the repository root</h3>
          <pre class="overflow-x-auto rounded-xl bg-black/30 p-4 text-sm leading-7 text-cyan-100">
            <code>./gradlew :app:assembleGithubDebug</code>
          </pre>
          <p class="text-sm leading-relaxed text-gray-200">
            The debug APK is in{' '}
            <code class="break-all">app/build/outputs/apk/github/debug/</code>.
            For a fresh install, use Android Studio or install it with{' '}
            <code>adb install</code> followed by the APK path.
          </p>
        </div>
        <p class="leading-relaxed text-gray-200">
          <strong class="text-white">Already have Beacon?</strong> Keep the same
          package and signing key. A local debug build cannot update a release
          signed by someone else. Export rules and presets before changing
          editions. Uninstalling clears the app’s local settings.
        </p>
        <p class="leading-relaxed text-gray-200">
          The separate Play build uses its own app ID, settings and Google Play
          update path. Only one LED renderer should be active at a time.
        </p>
      </section>

      <section class="mt-12 space-y-5">
        <h2 class="text-3xl font-bold tracking-tight">
          2. Connect to the LEDs
        </h2>
        <p class="leading-relaxed text-gray-200">
          Android needs a privileged helper to drive the rear lights. Choose one
          connection method in Settings.
        </p>
        <ButtonContainer
          role="group"
          aria-label="Connection method"
          class="w-full max-w-md"
        >
          {methods.map((method) => (
            <button
              key={method.value}
              type="button"
              aria-pressed={selected.value.value === method.value}
              class="min-h-10 justify-center! font-semibold aria-pressed:lum-grad-bg-lum-accent! aria-pressed:text-gray-950!"
              onClick$={() => {
                selected.value = method;
              }}
            >
              {method.name}
            </button>
          ))}
        </ButtonContainer>
        <div
          class="lum-card lum-grad-bg-lum-card-bg rounded-lum-2 items-start! gap-3 p-5"
          aria-live="polite"
        >
          <p class="leading-relaxed text-gray-100">{selected.value.body}</p>
          <a
            href={selected.value.href}
            class="lum-btn lum-bg-transparent -ml-2 p-2 text-cyan-200!"
          >
            {selected.value.link} <ArrowUpRight size={16} aria-hidden="true" />
          </a>
        </div>
      </section>

      <section class="mt-12 space-y-5">
        <h2 class="text-3xl font-bold tracking-tight">3. Try a rule</h2>
        <ol class="list-decimal space-y-4 pl-5 leading-relaxed text-gray-200 marker:text-cyan-200">
          <li>
            Turn on the main switch at the top right. In Style, try a short
            effect to check the connection. Pick Off as your main style if you
            only want rules to light up.
          </li>
          <li>
            Open Apps and add a notification rule. Grant notification access if
            you want Beacon to react to incoming alerts. Choose an app, a
            pattern and a color, then save.
          </li>
          <li>
            Tap the rule’s test button. To try the full notification path, add a
            rule for Beacon and use the test notification under Settings.
          </li>
        </ol>
        <Link
          href="/privacy/"
          class="lum-btn lum-grad-bg-lum-card-bg rounded-lum-2 inline-flex!"
        >
          <ShieldCheck size={18} aria-hidden="true" /> Review permissions{' '}
          <ArrowRight size={16} aria-hidden="true" />
        </Link>
      </section>

      <section id="signals" class="mt-12 scroll-mt-28 space-y-4">
        <h2 class="text-3xl font-bold tracking-tight">Device signals</h2>
        <p class="leading-relaxed text-gray-200">
          In Style, open Device signals and enable charging. Choose a short
          animation, a battery-level bar or a continuous gauge. A custom palette
          overrides the automatic color until you turn it off. Breathing pulses
          the leading LED of the continuous gauge.
        </p>
        <p class="leading-relaxed text-gray-200">
          Leave safety limits enabled while testing. If a light stays on, turn
          off the main switch, stop continuous charging and media lighting, and
          wait for cleanup. Use Retry LED cleanup in Settings if needed.
        </p>
        <Link
          class="lum-btn lum-bg-transparent -ml-2 inline-flex! p-2 text-cyan-200!"
          href="/support/"
        >
          Troubleshoot your lights <ArrowRight size={16} aria-hidden="true" />
        </Link>
      </section>
    </article>
  );
});
