import { beforeEach, describe, expect, mock, test } from 'bun:test';

const configuredAndroid = { dimBackground: true, privacyModeOnActivityHidden: 'splash' };
const enableCalls = [];
let stored;

mock.module('../capacitor.config', () => ({
  default: { plugins: { PrivacyScreen: { enabled: true, android: configuredAndroid } } },
}));
mock.module('@capacitor/core', () => ({
  Capacitor: { getPlatform: () => 'android', isNativePlatform: () => false },
}));
mock.module('@capacitor/splash-screen', () => ({ SplashScreen: {} }));
mock.module('@capgo/capacitor-privacy-screen', () => ({
  PrivacyScreen: {
    isEnabled: async () => ({ enabled: true }),
    enable: async (options) => {
      enableCalls.push(options);
      return { enabled: true, success: true };
    },
  },
}));

const element = () => ({ dataset: {}, value: 'none', checked: false, addEventListener: () => {} });
globalThis.document = { getElementById: element };
globalThis.localStorage = { getItem: () => stored };

describe('startup with a saved hideContentOnFocusLoss toggle', () => {
  beforeEach(() => {
    enableCalls.length = 0;
  });

  for (const saved of ['true', 'false']) {
    test(`saved '${saved}' keeps the configured android modes`, async () => {
      stored = saved;
      await import(`../src/main.js?saved=${saved}`);
      await new Promise((resolve) => setTimeout(resolve, 0));

      expect(enableCalls).toHaveLength(1);
      expect(enableCalls[0].android).toEqual({ ...configuredAndroid, hideContentOnFocusLoss: saved === 'true' });
    });
  }
});
