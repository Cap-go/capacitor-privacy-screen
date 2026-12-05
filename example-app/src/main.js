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

const setOutput = (value) => {
  output.textContent = typeof value === 'string' ? value : JSON.stringify(value, null, 2);
};

const setStatus = (enabled) => {
  statusBadge.textContent = enabled ? 'Enabled' : 'Disabled';
  statusBadge.dataset.enabled = String(enabled);
};

const refreshStatus = async () => {
  try {
    const result = await PrivacyScreen.isEnabled();
    setStatus(result.enabled);
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
};

enableButton.addEventListener('click', async () => {
  try {
    const result = await PrivacyScreen.enable({ ios: { blurEffect: blurEffectSelect.value } });
    setStatus(result.enabled);
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

disableButton.addEventListener('click', async () => {
  try {
    const result = await PrivacyScreen.disable();
    setStatus(result.enabled);
    setOutput(result);
  } catch (error) {
    setOutput(`Error: ${error?.message ?? error}`);
  }
});

blurEffectSelect.addEventListener('change', async () => {
  if (statusBadge.dataset.enabled !== 'true') {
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
