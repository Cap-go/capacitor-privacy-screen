// @capgo/capacitor-updater has no Capacitor 9 release yet. No-op stand-in for the example app until it does.
const CapacitorUpdater = {
  notifyAppReady: async () => undefined,
};
import { Capacitor } from '@capacitor/core';
import { SplashScreen } from '@capacitor/splash-screen';
import './style.css';
import { PrivacyScreen } from '@capgo/capacitor-privacy-screen';

const output = document.getElementById('plugin-output');
const statusBadge = document.getElementById('status-badge');
const enableButton = document.getElementById('enable-protection');
const disableButton = document.getElementById('disable-protection');
const refreshButton = document.getElementById('refresh-status');
const versionButton = document.getElementById('get-version');
const blurEffectSelect = document.getElementById('blur-effect');

// Last state the user asked for. Set synchronously on click so a blur-effect change made while a
// disable() call is still pending can never re-enable protection.
let protectionRequested = false;
// Bumped on every Enable/Disable click so a refresh that started earlier cannot overwrite the request.
let requestGeneration = 0;

const setOutput = (value) => {
  output.textContent = typeof value === 'string' ? value : JSON.stringify(value, null, 2);
};

const setStatus = (enabled) => {
  statusBadge.textContent = enabled ? 'Enabled' : 'Disabled';
  statusBadge.dataset.enabled = String(enabled);
};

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

enableButton.addEventListener('click', async () => {
  protectionRequested = true;
  requestGeneration += 1;
  try {
    const result = await PrivacyScreen.enable({ ios: { blurEffect: blurEffectSelect.value } });
    setStatus(result.enabled);
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

disableButton.addEventListener('click', async () => {
  protectionRequested = false;
  requestGeneration += 1;
  try {
    const result = await PrivacyScreen.disable();
    setStatus(result.enabled);
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

blurEffectSelect.addEventListener('change', async () => {
  if (!protectionRequested) {
    return;
  }
  try {
    const result = await PrivacyScreen.enable({ ios: { blurEffect: blurEffectSelect.value } });
    setStatus(result.enabled);
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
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

refreshStatus();

if (Capacitor.isNativePlatform()) {
  // launchAutoHide is false in capacitor.config.ts, so the demo must hide the splash itself.
  SplashScreen.hide().catch((error) => {
    console.error('SplashScreen.hide failed', error);
  });
  CapacitorUpdater.notifyAppReady().catch((error) => {
    console.error('Capgo notifyAppReady failed', error);
  });
}
