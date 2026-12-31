# Power Nap

Power Nap tidies idle apps, sleeps the device for a few seconds, and wakes it again. A second button can start a full reboot.

## What it does

- Power Nap stops idle third-party apps, except the launcher, VPN apps, accessibility apps, and device-admin apps.
- It then sleeps the device and wakes it about 7 seconds later.
- Full Reboot opens Settings and presses the device's own Reboot choice, where that screen offers one. This was tested on NVIDIA Shield. The Full Reboot button is shown only when the Android TV Settings app is present.
- The screen follows the device rotation.
- If the helper is off, Power Nap opens a setup screen. It first tries to open Accessibility. If that screen cannot be opened directly, it explains how to turn the helper on from Settings.

## What it is for

It is for a device that has been left running and needs a quick refresh, with a full reboot available as the second choice. The buttons work with a TV remote. It installs on Android 9 and newer.

## Install

1. Download `PowerNap_1.3.apk` from the Releases page.
2. Install it.
3. Open Power Nap and follow the setup screen to turn on its helper.

## What it does not do

It does not stop the launcher, VPN apps, apps with an accessibility service turned on, or device-admin apps. It acts only when you press a button in the app.
