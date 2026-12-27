import assert from 'node:assert/strict';
import test from 'node:test';
import { count, frames, light, patterns } from '../src/lights.ts';

test('the cycle wraps cleanly on all eight emitters', () => {
  assert.equal(count, 8);
  for (const { value } of patterns) {
    for (let i = 0; i < count; i++) {
      const cycle = frames(value, i);
      assert.deepEqual(cycle[0].color, cycle.at(-1).color);
      assert.deepEqual(cycle[0].opacity, cycle.at(-1).opacity);
      for (const frame of cycle) {
        assert.ok(frame.opacity >= 0 && frame.opacity <= 1);
        assert.ok(frame.color);
      }
    }
  }
});

test('a comet wraps clockwise with two trailing lights and a dark remainder', () => {
  for (let i = 0; i < count; i++) {
    const phase = i / count;
    assert.equal(light('comet', i, phase).opacity, 1);
    assert.ok(
      Math.abs(light('comet', (i + 7) % count, phase).opacity - 2 / 3) < 1e-8
    );
    assert.equal(light('comet', (i + 1) % count, phase).opacity, 0);
  }
});

test('the two alerts exchange colors at the boundary without dimming', () => {
  for (let i = 0; i < count; i++) {
    const cycle = frames('alerts', i);
    assert.deepEqual(
      cycle.map((frame) => frame.offset),
      [0, 0.5, 1]
    );
    assert.ok(
      cycle.every((frame) => frame.opacity === 1 && frame.easing === 'step-end')
    );
    assert.notEqual(
      light('alerts', i, 0.499).color,
      light('alerts', i, 0.5).color
    );
  }
});

test('rainbow spreads around the ring and wave keeps the renderer’s 8% floor', () => {
  assert.equal(
    new Set(
      Array.from({ length: count }, (_, i) => light('rainbow', i, 0).color)
    ).size,
    count
  );
  assert.ok(Math.abs(light('wave', 6, 0).opacity - 0.08) < 1e-8);
  assert.equal(light('wave', 2, 0).opacity, 1);
});
