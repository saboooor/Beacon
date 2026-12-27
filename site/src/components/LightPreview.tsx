import { component$, useSignal, useTask$ } from '@qwik.dev/core';
import { ButtonContainer, RangeInput } from '@luminescent/ui-qwik';
import Pause from 'lucide-icons-qwik/icons/Pause';
import Play from 'lucide-icons-qwik/icons/Play';
import { type Pattern, frames, patterns } from '~/lights';
import { CameraBar } from './CameraBar';

export const LightPreview = component$(() => {
  const ring = useSignal<HTMLDivElement>();
  const pattern = useSignal<Pattern>('rainbow');
  const duration = useSignal(3000);
  const paused = useSignal(false);
  const ready = useSignal(false);

  // Keep the server-rendered illustration still until it enters the viewport.
  useTask$(({ track, cleanup }) => {
    if (!track(ready) || !ring.value) return;
    const mode = track(pattern);
    const interval = track(duration);
    const element = ring.value;
    const animations = Array.from(
      element.querySelectorAll('[data-led]'),
      (led, index) =>
        led.animate(frames(mode, index), {
          duration: interval,
          iterations: Infinity,
        })
    );
    const observer = new IntersectionObserver(([entry]) => {
      for (const animation of animations) {
        if (entry.isIntersecting && !paused.value) animation.play();
        else animation.pause();
      }
    });
    observer.observe(element);
    if (paused.value) animations.forEach((animation) => animation.pause());
    cleanup(() => {
      observer.disconnect();
      animations.forEach((animation) => animation.cancel());
    });
  });

  return (
    <div
      onQvisible$={() => {
        paused.value = window.matchMedia(
          '(prefers-reduced-motion: reduce)'
        ).matches;
        ready.value = true;
      }}
      class="relative isolate w-full max-w-xl justify-self-center"
    >
      <div class="absolute inset-x-8 top-[12%] -z-10 h-1/2 rounded-full bg-linear-to-r from-blue-500/25 via-cyan-400/20 to-fuchsia-400/25 blur-3xl" />
      <div ref={ring}>
        <CameraBar />
      </div>
      <div class="lum-card lum-grad-bg-lum-card-bg rounded-lum-3 relative mx-auto -mt-7 max-w-[27rem] gap-3.5 p-4 backdrop-blur-xl sm:-mt-14 sm:p-5">
        <div class="flex items-center justify-between gap-3">
          <h2 class="font-semibold">Light preview</h2>
          <button
            type="button"
            class="lum-btn lum-bg-transparent hover:lum-bg-nav-bg rounded-lum-1 -my-1 p-2 text-sm"
            onClick$={() => {
              paused.value = !paused.value;
              for (const animation of ring.value?.getAnimations({
                subtree: true,
              }) ?? []) {
                if (paused.value) animation.pause();
                else animation.play();
              }
            }}
          >
            {paused.value ? (
              <Play size={16} aria-hidden="true" />
            ) : (
              <Pause size={16} aria-hidden="true" />
            )}
            {paused.value ? 'Play' : 'Pause'}
          </button>
        </div>
        <ButtonContainer role="group" aria-label="Light pattern" class="w-full">
          {patterns.map(({ name, value }) => (
            <button
              key={value}
              type="button"
              aria-pressed={pattern.value === value}
              class="min-h-10 justify-center! px-1! text-xs font-semibold aria-pressed:lum-grad-bg-lum-accent! aria-pressed:text-gray-950! sm:text-sm"
              onClick$={() => {
                pattern.value = value;
              }}
            >
              {name}
            </button>
          ))}
        </ButtonContainer>
        <div class="flex items-center gap-3 text-sm text-gray-200">
          <label for="cycle">Cycle</label>
          <RangeInput
            id="cycle"
            outerProps={{ class: 'min-w-0 flex-1' }}
            min={3}
            max={12}
            step={1}
            value={duration.value / 500}
            aria-valuetext={`${duration.value / 1000} seconds`}
            onInput$={(_, input) => {
              duration.value = input.valueAsNumber * 500;
            }}
          />
          <output for="cycle" class="min-w-9 text-right tabular-nums">
            {(duration.value / 1000).toFixed(1)} s
          </output>
        </div>
        <span aria-live="polite" class="sr-only">
          {pattern.value === 'alerts'
            ? 'Two pending alerts take turns, teal then amber.'
            : `${pattern.value} on eight LEDs.`}
        </span>
      </div>
    </div>
  );
});
