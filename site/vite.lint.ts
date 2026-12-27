import { strict } from 'oxlint-plugin-qwik';
import type { UserConfig } from 'vite-plus';

export const lint: UserConfig['lint'] = {
  extends: [strict],
  options: {
    typeAware: true,
    typeCheck: true,
  },
  overrides: [
    {
      files: ['src/**/*.tsx'],
      rules: {
        'qwik/jsx-a-tag': 'off',
      },
    },
  ],
};

export const fmt: UserConfig['fmt'] = {
  printWidth: 80,
  sortPackageJson: false,
  singleQuote: true,
  trailingComma: 'es5',
  ignorePatterns: ['pnpm-lock.yaml', 'dist', 'server', 'tmp'],
};
