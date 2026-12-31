# Power Nap

A small app for Android TV that freshens up a device that has been running too long. It closes apps, sleeps the device for a few seconds and wakes it again, or restarts it completely. You can choose apps to be shut down fully so they stop running in the background.

It is made for a TV remote and tested on NVIDIA Shield (Android 11). It needs Android 9 or newer.

## Set up

1. Download `PowerNap_1.5.apk` from the [Releases page](https://github.com/carrmic/power-nap/releases/latest) and install it.
2. Open Power Nap. The first time, it shows **One setting needed**.
3. Choose **Open Accessibility**, turn on **Power Nap**, then press Back to return.
   - If the device can't open Accessibility directly, choose **Open Settings**, then **Device Preferences > Accessibility**, and turn on Power Nap there.

This helper is what lets Power Nap put the device to sleep and press Reboot and Force stop for you. It acts only when you press a button in the app.

## The main screen

| Button | What it does |
|---|---|
| **Power Nap** | Closes apps, sleeps the device, and wakes it about 7 seconds later |
| **Full Reboot** | Force stops the apps you checked for it, then restarts the device |
| **Choose apps to close** | Opens the list of apps and the quiet option |

Press **Back** to leave without doing anything.

### Power Nap

1. **Force stops** the apps checked in the Power Nap column.
2. **Soft-closes** your other installed apps if they are idle in the background.
3. Sleeps the device, then wakes it. You see "Awake again" for a moment.

Try this first when an app is acting up or the device feels slow.

### Full Reboot

Force stops the apps checked in the Full Reboot column, then restarts the device. Those apps stay off after the restart, so fewer apps compete to start at once.

This only happens when you restart from Power Nap, not from the device's own menu or after a power cut. The button is shown only on devices with the Android TV Settings app.

## Choose apps to close

Each app has two checkboxes: **Power Nap** and **Full Reboot**. Check either one, both, or neither. Nothing is checked to begin with. Changes are saved right away and used the next time you press that button.

### Soft close and force stop

| | Soft close | Force stop |
|---|---|---|
| Used for | Unchecked apps, during a Power Nap | Checked apps |
| Closes an app that is busy, such as playing music | Usually not | Yes |
| App can start itself again | Yes, at any time | Normally not until you open it |
| Stays off after a restart | No | Yes |
| Keeps your sign-in and saved data | Yes | Yes |

**Good apps to check:** ones you only need when you open them, especially those that start themselves with the device.

**Leave unchecked:** apps that should work in the background. A force stopped app can't record, update its guide, download or send notifications until you open it. Also leave an app's Power Nap box unchecked if you nap to fix it and want the best chance of returning to where you were.

### Close apps quietly in the background

This option is at the top of the list and is off to begin with.

- **Off:** Power Nap opens each checked app's info page and presses Force stop, then OK. You see the pages go by, about a second per app. Apps that are already stopped are skipped.
- **On:** the apps close with nothing showing on screen. Their cards are also removed from the recent apps list, and Full Reboot restarts without opening Settings.

To turn it on:

1. Turn on **Network debugging** in the device's **Developer options**. If you don't see Developer options, go to **Settings > Device Preferences > About** and press **Build** seven times.
2. In Power Nap, check **Close apps quietly in the background**.
3. When the device asks **Allow Network debugging?**, check **Always allow from this computer**, then choose **Allow**. "This computer" means Power Nap.

If Network debugging is ever unavailable, Power Nap says so and closes the apps on screen instead.

**What this allows:** Network debugging gives strong control over a device. Power Nap uses it only to force stop the apps you checked, remove their cards and restart. It connects only to the device it is running on, never to another device or the internet. Leaving Network debugging on also lets computers on your network ask to connect, so approve only ones you recognize.

This option works with Network debugging on port 5555, as on the Shield. It does not work with the Wireless debugging found on newer phones, which uses pairing and a changing port.

## Apps it never closes

These are left out of the list and are never soft-closed or force stopped:

- Power Nap itself
- Your current launcher (home screen)
- VPN apps
- Apps with an accessibility service turned on
- Device administrator apps
- System apps that came with the device

They are detected each time, so a new launcher or VPN app is protected automatically.

## If something doesn't work

- **"One setting needed" comes back:** the helper was turned off. Turn Power Nap on again in Accessibility.
- **"Couldn't connect" on the quiet option:** check that Network debugging is on, then check the box again.
- **"Couldn't close" an app:** Power Nap skips it and carries on with the nap or restart.
- **An app is still in the recent apps list:** that list shows apps used recently, not apps that are running. Cards are removed only for checked apps, and only with the quiet option on.
- **A checked app is running again:** opening it lets it start itself again. It is stopped again at your next nap or reboot from Power Nap.

## Permissions

| Permission | Why |
|---|---|
| Accessibility service | Sleep the device; press Reboot, Force stop and OK for you |
| Close background apps | The soft close |
| See installed apps | Show the app list |
| Wake lock | Turn the screen back on after a nap |
| Network | Only the quiet option, to connect to the device itself |

## Build it yourself

`Build.ps1` builds the app on Windows using Android Studio and the Android SDK (build tools 36.0.0, platform 35). It makes an unsigned APK. Give it your own key with `-KeyStore` and `-KeyPass` to sign it. An app signed with a different key can't be installed over the released one; uninstall that first.
