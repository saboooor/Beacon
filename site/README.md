# Beacon website

The home page includes an eight-LED preview. The setup, support and privacy pages cover
both Android editions. The preview runs locally and never connects to a phone.

Use Node 26 and pnpm 11 from this directory. The site imports the existing
logo and screenshots from `../docs/media/`, so keep the repository layout.

```sh
pnpm install --frozen-lockfile
pnpm run dev
```

## Checks

```sh
pnpm run build.types
pnpm run lint
pnpm run fmt.check
pnpm run test
pnpm run build
pnpm run test:static
```

The build also runs the type checker and linter. The website workflow runs these checks
for site and shared media changes. It uses an example HTTPS origin to test the sitemap.

Qwik Router generates the static pages in `dist/`. Serve that directory at
the site root. Set `VITE_SITE_ORIGIN` to the public HTTPS origin before a
production build to include canonical links and a sitemap. A local build omits
both. Building never publishes the site.

Use Luminescent UI components and Tailwind utilities for new controls. The
global stylesheet follows the Luminara website layout and bundles Figtree
locally. Run `pnpm run fmt` to apply the shared formatting conventions.

## Static hosting

The optional Wrangler configuration serves `dist/`, keeps trailing slashes
on routes and uses the generated 404 page for unknown paths. It has no account
or custom domain configured. Run `pnpm exec wrangler deploy --dry-run` after
building to validate the package locally. The `deploy` script publishes to
the configured account and should only be run for an intentional release.
