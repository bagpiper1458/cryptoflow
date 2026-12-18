import {
  defineConfig,
  devices,
} from '@playwright/test'

export default defineConfig({
  testDir: './e2e',

  fullyParallel: false,

  forbidOnly: true,

  workers: 1,

  retries: 0,

  timeout: 30_000,

  expect: {
    timeout: 10_000,
  },

  reporter: [
    ['list'],
    ['html', { open: 'never' }],
  ],

  use: {
    baseURL: 'http://127.0.0.1:5174',

    trace: 'retain-on-failure',

    screenshot: 'only-on-failure',

    video: 'off',
  },

  projects: [
    {
      name: 'chromium',

      use: {
        ...devices['Desktop Chrome'],
      },
    },
  ],

  webServer: {
    command: 'npm run dev -- --config vite.e2e.config.ts',

    url: 'http://127.0.0.1:5174',

    reuseExistingServer: false,

    timeout: 60_000,
  },
})