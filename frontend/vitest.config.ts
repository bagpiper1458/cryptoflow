import { defineConfig } from 'vitest/config'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [
    react(),
  ],

  test: {
    environment: 'node',

    environmentOptions: {
      jsdom: {
        url: 'http://cryptoflow.test/',
      },
    },

    include: [
      'src/**/*.test.ts',
      'src/**/*.test.tsx',
    ],

    coverage: {
      provider: 'v8',

      include: [
        'src/**/*.{ts,tsx}',
      ],

      exclude: [
        '**/*.test.ts',
        '**/*.test.tsx',
        '**/*.spec.ts',
        '**/*.spec.tsx',
        'src/test/**',
        'src/types/**',
        'src/data/**',
      ],

      reporter: [
        'text',
        'html',
        'json',
        'lcov',
      ],

      reportsDirectory: './coverage',

      // Frontend coverage quality gates.
      thresholds: {
        statements: 70,
        branches: 70,
        functions: 60,
        lines: 70,

        perFile: false,
        autoUpdate: false,
      },
    },
  },
})