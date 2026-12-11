# @capgo/capacitor-privacy-screen

Keep sensitive screens private in your Capacitor app: block screenshots and screen recording on Android and hide your content in the iOS app switcher. Built for banking, health and messaging apps.

<a href="https://capgo.app/?ref=plugin_privacy_screen"><img src="https://capgo.app/readme-banner.svg?repo=Cap-go/capacitor-privacy-screen" alt="Capgo - Build Capacitor apps with AI, ship updates instantly" /></a>

<div align="center">
  <p><b>Capgo</b>: push fixes to your Capacitor users in minutes, build signed iOS and Android apps without a Mac, and roll back in one click.</p>
  <h2><a href="https://capgo.app/register/?ref=plugin_privacy_screen">➡️ Get started for free</a></h2>
  <p>14-day unlimited free trial. No credit card required</p>
</div>

> 🤖 **Building with an AI coding agent?** Install [Capgo skills](https://capgo.app/skills/?ref=plugin_privacy_screen) so Claude Code, Codex, Cursor, Copilot, or Gemini CLI know how to install and use `@capgo/capacitor-privacy-screen` in your Capacitor app: `npx skills add Cap-go/capgo-skills`. Then ask your agent: *"Add @capgo/capacitor-privacy-screen to my Capacitor app and wire it up."* [Agent setup guides](https://capgo.app/agents/?ref=plugin_privacy_screen) · [Hosted MCP](https://capgo.app/docs/ai/mcp/?ref=plugin_privacy_screen)

<p align="center">
  <img src="https://raw.githubusercontent.com/Cap-go/capacitor-privacy-screen/main/assets/github-social-preview.png" alt="@capgo/capacitor-privacy-screen for Capacitor apps" width="300" />
</p>

## Built and maintained with AI

We build, improve and fix our plugins with heavy use of AI, so issues usually get fixed in under a day and pull requests get feedback the same day. A human still reviews, tests and merges 50+ pull requests daily.

- Most plugin issues get a fix pull request the same day, often within a couple of hours, and are usually resolved in one to two days.
- Every pull request goes through our AI review system, usually within minutes.
- Our AI pre-checks tests, code review, conventions and security, then a human reviews, tests and merges.
- A human, Martin, reviews, tests and merges 50+ pull requests every day.
- In the last 90 days, 95% of plugin issues were resolved.

[Learn more about how we build with AI](https://capgo.app/docs/plugins/ai-engineering/)

## Key features

- **Foldable ready**: tested on iPhone Duo. See [Foldables, tablets and split screen](#foldables-tablets-and-split-screen).
- **Enable and disable**: `enable()` and `disable()` turn protection on and off at runtime.
- **Android**: sets `FLAG_SECURE`, which blocks screenshots and screen recording, with a configurable overlay in recent apps.
- **iOS**: hides app content from the app switcher snapshot with a light or dark blur, or your launch screen.
- **Pixel live Recents preview**: opt-in `hideContentOnFocusLoss` hides the app with an opaque overlay as soon as the window loses focus, so Pixel Launcher cannot show live content during the Recents gesture.
- **State**: `isEnabled()` reports the current state.
- **Platforms**: iOS and Android. A Capacitor port of PrivacyScreenPlugin. Web only tracks the enabled state.

Protect sensitive app content from appearing in Android screenshots and iOS app-switcher previews.

Capgo's Privacy Screen plugin is a Capacitor port of [PrivacyScreenPlugin](https://github.com/martinkasa/PrivacyScreenPlugin) with a modern native implementation for Capacitor 9.

## Documentation

The most complete doc is available here: https://capgo.app/docs/plugins/privacy-screen/

## Compatibility

| Plugin version | Capacitor compatibility | Maintained |
| -------------- | ----------------------- | ---------- |
| v9.\*.\* | v9.\*.\* | ✅ |
| v8.\*.\* | v8.\*.\* | On demand |
| v7.\*.\*       | v7.\*.\*                | On demand   |
| v6.\*.\*       | v6.\*.\*                | ❌          |

> **Note:** The major version of this plugin follows the major version of Capacitor. Use the version that matches your Capacitor installation. Only the latest major version is actively maintained.

## Migrating from v8 to v9

v9 of `@capgo/capacitor-privacy-screen` targets Capacitor 9. Update Capacitor and this plugin together, then sync the native projects:

```bash
npm install @capacitor/core@^9.0.0 @capacitor/cli@^9.0.0 @capacitor/ios@^9.0.0 @capacitor/android@^9.0.0 @capgo/capacitor-privacy-screen@^9.0.0
npx cap sync
```

Capacitor 9 needs Node.js 24+, iOS 16+ (Xcode 27) and Android minSdk 26 / compileSdk 37. Follow the official [Capacitor 9 update guide](https://capacitorjs.com/docs/updating/9-0) for the app side changes.

APIs that were deprecated in v8 are removed in v9:

- `preventScreenshots` option (it was already ignored): call `disable()` before a screen that allows screenshots and `enable()` after it.

## Foldables, tablets and split screen

The privacy overlay covers the whole screen, folded or unfolded. On Android 11 (API 30) and later it also covers camera cutouts on every edge. On Android 9 and 10 it covers cutouts on the short edges only.

- **iPhone Duo**: tested on the iPhone Duo simulator (iOS 27.2) on the folded cover screen, the unfolded inner screen, and through a live fold and unfold.
- **Android foldables (Galaxy Z Fold, Pixel Fold), tablets and multi-window**: the dim and splash privacy dialogs fill the whole window and draw into the display cutout (every edge on Android 11 and later, short edges only on Android 9 and 10), for example when the app is paused in split screen on an unfolded foldable.

## Install

You can use our AI-Assisted Setup to install the plugin. Add the Capgo skills to your AI tool using the following command:

```bash
npx skills add https://github.com/cap-go/capacitor-skills --skill capacitor-plugins
```

Then use the following prompt:

```text
Use the `capacitor-plugins` skill from `cap-go/capacitor-skills` to install the `@capgo/capacitor-privacy-screen` plugin in my project.
```

If you prefer Manual Setup, install the plugin by running the following commands and follow the platform-specific instructions below:

```bash
npm install @capgo/capacitor-privacy-screen
npx cap sync
```

## Configuration

Protection is disabled by default. Enable it on native startup with Capacitor config:

```ts
import type { CapacitorConfig } from '@capacitor/cli';

const config: CapacitorConfig = {
  appId: 'com.example.app',
  appName: 'Example',
  webDir: 'dist',
  plugins: {
    PrivacyScreen: {
      enabled: true,
      android: {
        dimBackground: true,
        privacyModeOnActivityHidden: 'splash',
      },
      ios: {
        blurEffect: 'dark',
      },
    },
  },
};

export default config;
```

## Usage

```ts
import { PrivacyScreen } from '@capgo/capacitor-privacy-screen';

await PrivacyScreen.enable({
  android: {
    dimBackground: true,
    privacyModeOnActivityHidden: 'splash',
  },
  ios: {
    blurEffect: 'dark',
  },
});

const { enabled } = await PrivacyScreen.isEnabled();

await PrivacyScreen.disable();

await PrivacyScreen.enable();

// Perform a flow where screenshots or previews should be protected.

await PrivacyScreen.disable();
```

Use JavaScript calls when protection should only apply to specific screens or flows.

### Hide the live Recents preview on Pixel (Android)

`FLAG_SECURE` blocks screenshots and task snapshots, but Pixel Launcher still shows the live app window while the Recents gesture is in progress. Turn on `hideContentOnFocusLoss` to cover the app with an opaque overlay (your theme `windowBackground`, or black) the moment the window loses focus. It is removed as soon as focus returns.

```ts
await PrivacyScreen.enable({
  android: {
    hideContentOnFocusLoss: true,
  },
});
```

It is off by default because dialogs (HTML `<select>`, `alert()`), permission prompts and the notification shade also take focus, so the content is hidden behind them too. The overlay is skipped in multi-window mode.

## Behavior

- Android uses `WindowManager.LayoutParams.FLAG_SECURE`, which hides app content from screenshots, screen recording, and supported recent-apps previews.
- Android can show a temporary dim or splash overlay for recent-apps and activity-hidden states.
- Android can optionally hide the content with an opaque overlay as soon as the window loses focus (`hideContentOnFocusLoss`), because some launchers (for example Pixel) show the live app window during the Recents gesture. Because dialogs and the notification shade also take focus, this is opt-in. While this overlay is visible, it takes precedence over `privacyModeOnActivityHidden`: the configured DIM/SPLASH dialog is skipped while the overlay already hides the window, and is shown if the overlay hides while the activity is still paused (for example in multi-window mode).
- iOS places app content in a secure rendering subtree while enabled and adds a temporary overlay while the app resigns active so the app-switcher snapshot does not expose your content, with optional light or dark blur.
- Web keeps an in-memory enabled flag for API parity, but browsers cannot enforce native privacy-screen behavior.

## API

<docgen-index>

* [`enable(...)`](#enable)
* [`disable()`](#disable)
* [`isEnabled()`](#isenabled)
* [`getPluginVersion()`](#getpluginversion)
* [Interfaces](#interfaces)

</docgen-index>

<docgen-api>
<!--Update the source file JSDoc comments and rerun docgen to update the docs below-->

Capacitor API for protecting app content from screenshots, screen recording, and native app-switcher previews.

### enable(...)

```typescript
enable(config?: PrivacyScreenConfig | undefined) => Promise<PrivacyScreenActionResult>
```

Enables privacy screen protection.

On Android this sets `FLAG_SECURE`, which also blocks screenshots and screen recording.
On iOS this places app content in a secure rendering subtree while enabled
and adds an overlay while the app is backgrounded so app content does not
appear in the app-switcher snapshot.

| Param        | Type                                                                | Description                          |
| ------------ | ------------------------------------------------------------------- | ------------------------------------ |
| **`config`** | <code><a href="#privacyscreenconfig">PrivacyScreenConfig</a></code> | Optional platform-specific behavior. |

**Returns:** <code>Promise&lt;<a href="#privacyscreenactionresult">PrivacyScreenActionResult</a>&gt;</code>

--------------------


### disable()

```typescript
disable() => Promise<PrivacyScreenActionResult>
```

Disables privacy screen protection.

Use this only when you explicitly want the current screen to remain visible in system previews.

**Returns:** <code>Promise&lt;<a href="#privacyscreenactionresult">PrivacyScreenActionResult</a>&gt;</code>

--------------------


### isEnabled()

```typescript
isEnabled() => Promise<PrivacyScreenStatus>
```

Returns the current enabled state.

**Returns:** <code>Promise&lt;<a href="#privacyscreenstatus">PrivacyScreenStatus</a>&gt;</code>

--------------------


### getPluginVersion()

```typescript
getPluginVersion() => Promise<PluginVersionResult>
```

Returns the native implementation version marker.

**Returns:** <code>Promise&lt;<a href="#pluginversionresult">PluginVersionResult</a>&gt;</code>

--------------------


### Interfaces


#### PrivacyScreenActionResult

Result returned when privacy protection is toggled.

| Prop          | Type                 | Description                             |
| ------------- | -------------------- | --------------------------------------- |
| **`success`** | <code>boolean</code> | Whether the native operation completed. |


#### PrivacyScreenConfig

Native startup and runtime configuration for privacy protection.

| Prop          | Type                                                                                                                                   | Description                                                                                                           | Default            |
| ------------- | -------------------------------------------------------------------------------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------- | ------------------ |
| **`enabled`** | <code>boolean</code>                                                                                                                   | Enable privacy protection automatically when the native plugin loads. This option is read from Capacitor config only. | <code>false</code> |
| **`android`** | <code>{ dimBackground?: boolean; privacyModeOnActivityHidden?: 'none' \| 'dim' \| 'splash'; hideContentOnFocusLoss?: boolean; }</code> | Android-only behavior.                                                                                                |                    |
| **`ios`**     | <code>{ blurEffect?: 'none' \| 'light' \| 'dark'; }</code>                                                                             | iOS-only behavior.                                                                                                    |                    |


#### PrivacyScreenStatus

Current privacy screen state.

| Prop          | Type                 | Description                                      |
| ------------- | -------------------- | ------------------------------------------------ |
| **`enabled`** | <code>boolean</code> | Whether privacy protection is currently enabled. |


#### PluginVersionResult

Plugin version payload.

| Prop          | Type                | Description                                                 |
| ------------- | ------------------- | ----------------------------------------------------------- |
| **`version`** | <code>string</code> | Version identifier returned by the platform implementation. |

</docgen-api>
