import { beforeEach, describe, expect, mock, test } from 'bun:test';

const configuredAndroid = { dimBackground: true, privacyModeOnActivityHidden: 'splash', hideContentOnFocusLoss: true };
const enableCalls = [];
let stored;
let platform = 'android';

mock.module('../capacitor.config', () => ({
  default: { plugins: { PrivacyScreen: { enabled: true, android: configuredAndroid, ios: { blurEffect: 'dark' } } } },
}));
mock.module('@capacitor/core', () => ({
  Capacitor: { getPlatform: () => platform, isNativePlatform: () => false },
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

let elements;
const element = () => {
  const listeners = {};
  return {
    dataset: {},
    value: 'none',
    checked: false,
    addEventListener: (type, listener) => {
      listeners[type] = listener;
    },
    dispatch: (type) => listeners[type](),
  };
};
globalThis.document = { getElementById: (id) => (elements[id] ??= element()) };
globalThis.localStorage = {
  getItem: () => stored,
  setItem: (_key, value) => {
    stored = value;
  },
};

describe('startup with a saved hideContentOnFocusLoss toggle', () => {
  beforeEach(() => {
    enableCalls.length = 0;
    elements = {};
    platform = 'android';
    configuredAndroid.hideContentOnFocusLoss = true;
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

  // The page is imported once per case, so each query string must be unique.
  for (const { saved, configured, expected } of [
    { saved: null, configured: true, expected: true },
    { saved: null, configured: undefined, expected: false },
    { saved: 'true', configured: false, expected: true },
    { saved: 'false', configured: true, expected: false },
  ]) {
    test(`blur change sends ${expected} with saved ${saved} and configured ${configured}`, async () => {
      stored = saved;
      configuredAndroid.hideContentOnFocusLoss = configured;
      await import(`../src/main.js?blur&saved=${saved}&configured=${configured}`);
      await new Promise((resolve) => setTimeout(resolve, 0));
      // Without a saved choice startup must leave the native options alone.
      expect(enableCalls).toHaveLength(saved === null ? 0 : 1);
      expect(elements['hide-content-on-focus-loss'].checked).toBe(expected);

      elements['blur-effect'].value = 'dark';
      await elements['blur-effect'].dispatch('change');

      expect(enableCalls.at(-1)).toEqual({
        android: { ...configuredAndroid, hideContentOnFocusLoss: expected },
        ios: { blurEffect: 'dark' },
      });
    });
  }

  for (const { on, live } of [
    { on: 'ios', live: false },
    { on: 'android', live: true },
  ]) {
    test(`toggle change on ${on} while enabled ${live ? 're-applies the options' : 'keeps the configured blur'}`, async () => {
      platform = on;
      stored = null;
      await import(`../src/main.js?toggle&platform=${on}`);
      await new Promise((resolve) => setTimeout(resolve, 0));
      expect(elements['status-badge'].dataset.enabled).toBe('true');
      expect(enableCalls).toHaveLength(0);

      elements['hide-content-on-focus-loss'].checked = false;
      await elements['hide-content-on-focus-loss'].dispatch('change');

      expect(stored).toBe('false');
      expect(enableCalls.map((options) => options.android)).toEqual(
        live ? [{ ...configuredAndroid, hideContentOnFocusLoss: false }] : [],
      );

      // An explicit Enable still sends the options on both platforms.
      await elements['enable-protection'].dispatch('click');
      expect(enableCalls).toHaveLength(live ? 2 : 1);
      expect(enableCalls.at(-1).android.hideContentOnFocusLoss).toBe(false);
    });
  }
});
