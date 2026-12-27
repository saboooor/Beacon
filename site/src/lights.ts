export const patterns = [
  { name: 'Rainbow', value: 'rainbow' },
  { name: 'Comet', value: 'comet' },
  { name: 'Wave', value: 'wave' },
  { name: 'Alerts', value: 'alerts' },
] as const;

export type Pattern = (typeof patterns)[number]['value'];
export const count = 8;

// Fractions of one cycle, clockwise from the top of the ring.
// Match Renderer.frame before device brightness and runtime safety limits.
export function light(pattern: Pattern, index: number, phase: number) {
  const p = phase % 1;
  const offset = index / count;
  switch (pattern) {
    case 'rainbow':
      return { color: `hsl(${((p + offset) % 1) * 360} 100% 50%)`, opacity: 1 };
    case 'comet': {
      const distance = (p * count - index + count) % count;
      return { color: '#77edff', opacity: Math.max(0, 1 - distance / 3) };
    }
    case 'wave':
      return {
        color: '#c5a4ff',
        opacity: 0.54 + 0.46 * Math.sin(2 * Math.PI * (p + offset)),
      };
    case 'alerts':
      return { color: p < 0.5 ? '#48e1d2' : '#ffbb54', opacity: 1 };
  }
}

export function frames(pattern: Pattern, index: number) {
  // Discrete changes keep the two pending alerts distinct and leave no dark frame.
  if (pattern === 'alerts') {
    return [0, 0.5, 1].map((offset) => ({
      offset,
      easing: 'step-end',
      ...light(pattern, index, offset),
    }));
  }
  return Array.from({ length: 49 }, (_, step) =>
    light(pattern, index, step / 48)
  );
}
