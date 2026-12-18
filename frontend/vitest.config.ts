import { defineConfig } from 'vitest/config'

export default defineConfig({
  test: {
    environment: 'node',

    include: [
      'src/utils/**/*.test.ts',
    ],

    coverage: {
      provider: 'v8',

      include: [
        'src/utils/**/*.ts',
      ],

      exclude: [
        '**/*.test.ts',
        '**/*.spec.ts',
      ],

      reporter: [
        'text',
        'html',
        'json',
        'lcov',
      ],

      reportsDirectory: './coverage',
    },
  },
})