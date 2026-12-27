import assert from 'node:assert/strict';
import { existsSync, readFileSync } from 'node:fs';
import test from 'node:test';

const routes = ['/', '/guide/', '/support/', '/privacy/'];
const page = (path) => readFileSync(`dist${path}index.html`, 'utf8');

for (const route of routes) {
  test(`${route} has a title, one heading and working local links`, () => {
    const html = page(route);
    assert.match(html, /<title[^>]*>[^<]*Beacon/);
    assert.equal(html.match(/<h1\b/g)?.length, 1);
    assert.doesNotMatch(
      html,
      /(?:fonts\.googleapis\.com|play\.google\.com|com\.highlight\.studio)/
    );
    for (const [, target] of html.matchAll(/(?:href|src)="([^"]+)"/g)) {
      if (!target.startsWith('/') && !target.startsWith('#')) continue;
      const [pathname, fragment] = target.split('#');
      const path = pathname || route;
      if (path.endsWith('/')) {
        assert.ok(routes.includes(path), path);
        if (fragment)
          assert.ok(page(path).includes(`id="${fragment}"`), target);
      } else {
        assert.ok(existsSync('dist' + path), target);
      }
    }
  });
}

test('the preview includes eight LEDs and a bounded number of slider marks', () => {
  const html = page('/');
  assert.equal(html.match(/data-led="/g)?.length, 8);
  // Luminescent renders one tick per range unit, regardless of input step.
  assert.ok(html.match(/<div\b/g).length < 150);
  assert.ok(html.includes('q-e:qvisible='));
});

test('unknown pages have a recovery link and stay out of search', () => {
  const missing = readFileSync('dist/404.html', 'utf8');
  assert.match(missing, /name="robots" content="noindex"/);
  assert.match(missing, /href="\/"/);
  assert.match(missing, /Back to Beacon/);
  assert.doesNotMatch(missing, /rel="canonical"/);
});

test('published builds use one origin and list the same pages as the navigation', () => {
  const origin = process.env.VITE_SITE_ORIGIN;
  if (!origin && !existsSync('dist/sitemap.xml')) {
    for (const route of routes) {
      assert.doesNotMatch(page(route), /rel="canonical"/);
    }
    return;
  }
  const sitemap = readFileSync('dist/sitemap.xml', 'utf8');
  const locations = [...sitemap.matchAll(/<loc>(.*?)<\/loc>/g)].map(
    (match) => match[1]
  );
  const base = origin || new URL(locations[0]).origin;
  assert.equal(locations.length, routes.length);
  assert.deepEqual(
    new Set(locations),
    new Set(routes.map((route) => new URL(route, base).href))
  );
  for (const route of routes) {
    const links = page(route).matchAll(
      /<link\b(?=[^>]*\brel="canonical")[^>]*\bhref="([^"]+)"/g
    );
    assert.deepEqual(
      [...links].map((match) => match[1]),
      [new URL(route, base).href]
    );
  }
});
