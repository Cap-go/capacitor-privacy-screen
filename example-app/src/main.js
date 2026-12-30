// @capgo/capacitor-updater has no Capacitor 9 release yet. No-op stand-in for the example app until it does.
const CapacitorUpdater = {
  notifyAppReady: async () => undefined,
};
import { Capacitor } from '@capacitor/core';
import { SplashScreen } from '@capacitor/splash-screen';
import config from '../capacitor.config';
import './style.css';
import { PrivacyScreen } from '@capgo/capacitor-privacy-screen';

const output = document.getElementById('plugin-output');
const statusBadge = document.getElementById('status-badge');
const enableButton = document.getElementById('enable-protection');
const disableButton = document.getElementById('disable-protection');
const refreshButton = document.getElementById('refresh-status');
const versionButton = document.getElementById('get-version');
const blurEffectSelect = document.getElementById('blur-effect');
const hideContentOnFocusLossToggle = document.getElementById('hide-content-on-focus-loss');
const HIDE_CONTENT_ON_FOCUS_LOSS_KEY = 'hideContentOnFocusLoss';
// Returns null when no choice was saved. Storage can be denied by browser policy (SecurityError).
const readStoredHideContentOnFocusLoss = () => {
  try {
    return localStorage.getItem(HIDE_CONTENT_ON_FOCUS_LOSS_KEY);
  } catch {
    return null;
  }
};
// Without a saved choice, show the configured value: every enable() call sends this checkbox, so a wrong
// default would turn off the configured protection when another control (blur effect) changes.
const storedHideContentOnFocusLoss = readStoredHideContentOnFocusLoss();
hideContentOnFocusLossToggle.checked =
  storedHideContentOnFocusLoss === null
    ? config.plugins?.PrivacyScreen?.android?.hideContentOnFocusLoss === true
    : storedHideContentOnFocusLoss === 'true';

// Last state the user asked for. Set synchronously on click so a blur-effect change made while a
// disable() call is still pending can never re-enable protection.
let protectionRequested = false;
// Bumped on every enable/disable request so a refresh or request that started earlier cannot
// overwrite the newer one.
let requestGeneration = 0;

const setOutput = (value) => {
  output.textContent = typeof value === 'string' ? value : JSON.stringify(value, null, 2);
};

const setStatus = (enabled) => {
  statusBadge.textContent = enabled ? 'Enabled' : 'Disabled';
  statusBadge.dataset.enabled = String(enabled);
};

// enable() replaces every android option, and omitted ones fall back to their defaults, so keep the ones
// set in the native config and only override the option this page controls.
const enableOptions = () => ({
  android: { ...config.plugins?.PrivacyScreen?.android, hideContentOnFocusLoss: hideContentOnFocusLossToggle.checked },
  ios: { blurEffect: blurEffectSelect.value },
});

const refreshStatus = async () => {
  const generation = requestGeneration;
  try {
    const result = await PrivacyScreen.isEnabled();
    if (generation !== requestGeneration) {
      // An Enable/Disable click happened while this refresh was in flight; its result is newer.
      return;
    }
    protectionRequested = result.enabled;
    setStatus(result.enabled);
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
};

// After a failed Enable/Disable the badge may no longer match native state (a concurrent refresh was
// discarded), so re-read it. Skip if another click has happened since, as that click owns the state.
const resyncAfterFailure = async () => {
  const generation = requestGeneration;
  try {
    const result = await PrivacyScreen.isEnabled();
    if (generation === requestGeneration) {
      protectionRequested = result.enabled;
      setStatus(result.enabled);
    }
  } catch {
    // Keep the original error in the output box.
  }
};

// Runs one enable/disable request. A result that completes after a newer request started is
// discarded, so a late enable() can never overwrite the status of a later disable() (or the reverse).
const runProtectionRequest = async (request) => {
  requestGeneration += 1;
  const generation = requestGeneration;
  try {
    const result = await request();
    if (generation !== requestGeneration) {
      return;
    }
    setStatus(result.enabled);
    setOutput(result);
  } catch (error) {
    if (generation !== requestGeneration) {
      return;
    }
    setOutput(`Error: ${error?.message ?? error}`);
    await resyncAfterFailure();
  }
};

enableButton.addEventListener('click', async () => {
  protectionRequested = true;
  await runProtectionRequest(() => PrivacyScreen.enable(enableOptions()));
});

disableButton.addEventListener('click', async () => {
  protectionRequested = false;
  await runProtectionRequest(() => PrivacyScreen.disable());
});

// Re-apply the options while protection is on, so a changed control takes effect right away.
const reapplyOptions = async () => {
  if (!protectionRequested) {
    return;
  }
  await runProtectionRequest(() => PrivacyScreen.enable(enableOptions()));
};

blurEffectSelect.addEventListener('change', reapplyOptions);

hideContentOnFocusLossToggle.addEventListener('change', async () => {
  const checked = hideContentOnFocusLossToggle.checked;
  try {
    localStorage.setItem(HIDE_CONTENT_ON_FOCUS_LOSS_KEY, String(checked));
  } catch (error) {
    // Keep the checkbox, native and the value a reload restores aligned: revert and apply nothing.
    hideContentOnFocusLossToggle.checked = !checked;
    setOutput(`Error: could not save hideContentOnFocusLoss, option not changed: ${error?.message ?? error}`);
    return;
  }
  // The option is Android only. enable() also sends the blur select, which does not reflect a configured
  // ios.blurEffect, so re-applying on iOS would replace that value for nothing.
  if (Capacitor.getPlatform() === 'android') {
    await reapplyOptions();
  }
});

refreshButton.addEventListener('click', refreshStatus);

versionButton.addEventListener('click', async () => {
  try {
    const result = await PrivacyScreen.getPluginVersion();
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

// Native keeps its options across a web reload, so on Android, once the state is known, apply the
// restored hideContentOnFocusLoss toggle if protection is already on. enableOptions() keeps the other android
// options from the native config. Skipped if an Enable/Disable
// click happened meanwhile. Not done without a saved toggle choice, so the toggle's default never replaces
// a configured hideContentOnFocusLoss. Not done on iOS: the blur select is not persisted, so a startup enable()
// would replace a configured ios.blurEffect with the select's default.
const initialize = async () => {
  const generation = requestGeneration;
  await refreshStatus();
  if (
    Capacitor.getPlatform() === 'android' &&
    generation === requestGeneration &&
    readStoredHideContentOnFocusLoss() !== null
  ) {
    await reapplyOptions();
  }
};

initialize();

if (Capacitor.isNativePlatform()) {
  // launchAutoHide is false in capacitor.config.ts, so the demo must hide the splash itself.
  SplashScreen.hide().catch((error) => {
    console.error('SplashScreen.hide failed', error);
  });
  CapacitorUpdater.notifyAppReady().catch((error) => {
    console.error('Capgo notifyAppReady failed', error);
  });
}
