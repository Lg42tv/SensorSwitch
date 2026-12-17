<h1 align="center">Sensor Switch</h1>

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="130">
</p>

## Overview

Sensor Switch cuts off the camera, the microphone and every other sensor with one tap. While it is on, apps cannot use the camera, they record only silence from the microphone, and motion, orientation and light sensors stop reporting data. It is the same thing as the "Sensors off" option in Developer options, but Xiaomi removed it to spy on you. It uses [Shizuku](https://shizuku.rikka.app/) to get the access it needs.

Works on Android 8.0 and newer.

<br>

  <table align="center">
  <tr>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="150"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="150"></td>
  </tr>
</table>

## Download

[<img src="https://raw.githubusercontent.com/ImranR98/Obtainium/main/assets/graphics/badge_obtainium.png" alt="Get it on Obtainium" height="70" width="200">](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/Lg42tv/SensorSwitch)
<p align="left">
  <a href="https://github.com/lg42tv/sensorswitch/releases/latest">
    <img src="https://img.shields.io/badge/Download-181717?style=for-the-badge&logo=github&logoColor=white" height="70" width="200">
  </a>
</p>

## Features

**Blocks what matters most**

- Camera: apps cannot open it
- Microphone: apps record silence
- Also stops motion, orientation, light and the other sensors

**Easy Switch**

- One big On / Off toggle.
- Quick Settings tile
- Home screen widget

**Always know the state**

- Status bar icon while Sensor Switch is on.

**Automatic**

- Allowed apps: pick apps from a list. While one of them is open, the sensors are allowed. When you leave it, Sensor Switch turns back on.
- Turn off automatically: pick a time or enter your own, and Sensor Switch turns itself off again.
- Start on boot: after a restart, turns Sensor Switch back on once Shizuku is running.
- Automation: other apps (Tasker, Automate, adb) can turn Sensor Switch on or off with an intent.

**Private by design**

- No ads, no tracking and no internet permission

## Setup

1. Install [Shizuku](https://github.com/thedjchi/Shizuku) (thedjchi's fork is recommended) and start it.
2. Open Sensor Switch and tap **Grant permission** when it asks.
3. Use the toggle, or add the tile or the widget with the buttons at the bottom.

Shizuku has to be running each time you use Sensor Switch. After a reboot you usually have to start it again.

## Things to know

- While Sensor Switch is on, apps lose the camera and get silence from the microphone. Phone calls can still use the microphone. Auto-rotate, step counting, the compass and the proximity sensor during calls may stop working too. Turn it off to get everything back.
- Turn off automatically runs a small background service with a notification that counts down the time left. For timers up to 2 hours it keeps the CPU awake so it ends on time while the screen is off, which uses a little battery.
- Start on boot needs Shizuku to be started after the restart. Sensor Switch waits for it for up to 30 minutes and shows a "Waiting for Shizuku" notification meanwhile. On Xiaomi phones, also allow Autostart for Sensor Switch in the system settings, or Android will not run it at boot.
- This follows Android's own "Sensors off" behavior, but phone makers can change it. Check that the camera and microphone really are blocked on your phone.

## Automation

Launcher shortcuts need no setup: long-press the app icon.

Other apps can send one of these actions to the receiver `privacy.sensorswitch/.AutomationReceiver`. First switch on **Allow automation** in Settings, because any app could send a broadcast.

| Action | What it does |
| --- | --- |
| `privacy.sensorswitch.action.TURN_ON` | Turns Sensor Switch on (sensors blocked) |
| `privacy.sensorswitch.action.TURN_OFF` | Turns Sensor Switch off |
| `privacy.sensorswitch.action.TOGGLE` | Switches to the other state |

From adb:

```
adb shell am broadcast -a privacy.sensorswitch.action.TURN_ON -n privacy.sensorswitch/.AutomationReceiver
```

In Tasker, use Send Intent with the action above, Package `privacy.sensorswitch`, Class `privacy.sensorswitch.AutomationReceiver` and Target set to Broadcast Receiver.

Shizuku has to be running for shortcuts and intents too. The timer from Settings applies when you turn Sensor Switch on this way.

## Credits

- [Shizuku](https://github.com/RikkaApps/Shizuku) by RikkaApps (Apache License 2.0) gives the app the access it needs.

## AI use

This app was written by AI (Claude) and tested by me on my own phone.

## Libraries

- [Shizuku API](https://github.com/RikkaApps/Shizuku-API) (MIT License)
- [Kotlin](https://kotlinlang.org/) standard library and [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) (Apache License 2.0)
- [Material Components for Android](https://github.com/material-components/material-components-android) (Apache License 2.0)

## License

[Licensed under GPL v3](LICENSE)
