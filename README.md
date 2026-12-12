# CalMe-Demo

CalMe-Demo is a meal logging and health goal tracking app for Android and iOS. It shares its UI and application logic through Kotlin Multiplatform and Compose Multiplatform.

## Current features

- **Today:** View logged calories and protein; add, edit, and delete meals.
- **Meal estimates:** Ask OpenAI or Claude to estimate calories and protein from a meal description, review the portion, and apply or edit the numbers before saving.
- **Reports:** Switch between daily, weekly, and monthly views.
- **Goals:** Enter weight, height, calorie, and protein goals, then view an updated BMI assessment.
- **Adaptive layout:** Use `WindowSizeClass` to choose navigation and page layouts for phones, tablets, and foldables.

> Data currently lives in ViewModels and resets when the app is closed. Reports display sample values, and the notification switch does not schedule notifications. Goals entered on the Goals page do not yet change the calculations on the Today page.

## Project structure

| Path | Purpose |
| --- | --- |
| `androidApp/` | Android app entry point and resources |
| `iosApp/` | iOS app entry point and Xcode project |
| `server/` | Optional local Node.js server for food estimates |
| `shared/src/` | Shared UI, ViewModels, state, and logic |
| `shared/src/screen/` | Today, Reports, and Goals screens |
| `shared/src/component/` | Shared components and `BaseNavDisplay` |
| `shared/src/theme/` | App colors and typography |
| `shared/composeResources/` | Fonts and icons |

The project uses [Kotlin Toolchain (Amper)](https://kotlin-toolchain.org/dev/) for module and dependency configuration in `project.yaml`, `*/module.yaml`, and `libs.versions.toml`. It uses Navigation 3, Material 3 Adaptive, Koin, Noto Sans Thai, and DM Sans.

The Android application ID and iOS bundle ID are both `com.eb1xnr007.calme.demo`.

## Getting started

Install the Android SDK to build Android and Xcode to build iOS. The `kotlin` script in the project root bootstraps the pinned Kotlin Toolchain on first use.

```sh
cd CalMe-Demo
./kotlin build -m androidApp
./kotlin run -m androidApp
```

On macOS, point `DEVELOPER_DIR` at the full Xcode installation when building or running iOS, especially if `xcode-select` points to Command Line Tools:

```sh
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer ./kotlin build -m iosApp
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer ./kotlin run -m iosApp
```

You can also open the project in Android Studio and use its run configurations.

## Optional AI meal estimates

Manual entry works without a server. For estimates, use [Node.js 24.2 or later](https://nodejs.org/api/esm.html#importmetamain) and an API key for at least one provider. No npm install is needed.

1. From the repository root, copy `server/.env.example` to `server/.env` on first setup. Fill in `OPENAI_API_KEY`, `ANTHROPIC_API_KEY`, or both. Keep this ignored file on the server. Never put provider keys in mobile resources or Kotlin code.
2. Start the server and leave it running. Restart after changing the environment file.

   ```sh
   node --env-file=server/.env server/server.mjs
   ```

3. Use the iOS simulator on the same Mac. For an Android emulator or USB-connected Android device, run `adb reverse tcp:8787 tcp:8787` after connecting. Remove the mapping with `adb reverse --remove tcp:8787` when finished.
4. On Today, add or edit a meal. Enter a name and quantity such as `ข้าวกะเพราไก่ 1 จาน ไข่ดาว 1 ฟอง`. Tap the configured provider, review the assumed portion and totals, then tap **ใช้ค่าประมาณนี้** to fill both fields. Correct the values as needed and save. The estimates are approximate.

Each provider button tap sends the text in the meal field (up to 300 characters) to the local server and the chosen provider. Avoid personal information in this field. Goals, weight, meal history, and manually entered totals stay on the device. The server does not log or persist meals. Provider usage may incur API charges. There is no automatic retry or switch to another provider.

The server uses [OpenAI Responses structured outputs](https://developers.openai.com/api/docs/guides/structured-outputs) and [Claude Messages structured outputs](https://platform.claude.com/docs/en/build-with-claude/structured-outputs). Override the default models with `OPENAI_MODEL` and `ANTHROPIC_MODEL` in `server/.env` if needed. Choose models supporting the corresponding JSON schema format.

This demo listens only on `127.0.0.1:8787`, with a limit of 10 requests per minute across both providers. It has no user authentication. Use trusted development devices only. For physical iPhones or a remote deployment, provide an authenticated HTTPS backend with per-user quotas and configure the endpoint in `shared/src/di/AppModule.kt` when creating `CalMeFoodAnalyzer`. Do not expose the local server publicly.

## Build checks

The server and shared tests use simulated provider results and require no API keys.

```sh
node --test server/analysis.test.mjs
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer ./kotlin test -m shared
./kotlin build -m androidApp
DEVELOPER_DIR=/Applications/Xcode.app/Contents/Developer ./kotlin build -m iosApp
```

Both targets have been built successfully on macOS. The foldable layout has not yet been tested on physical hardware.
