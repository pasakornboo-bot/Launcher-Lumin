# CarOps: problems and answers

**For people:** paste this into your AI assistant and add what you see on the car screen.

> CarOps on my car screen has a problem: (say what you see). Read https://raw.githubusercontent.com/homelouis/CarOpsLauncher/main/FAQ.md and help me fix it.

**ภาษาไทย:** วางข้อความนี้ให้ AI แล้วบอกว่าเห็นอะไรบนจอ

> CarOps บนจอรถมีปัญหา: (บอกสิ่งที่เห็น) อ่าน https://raw.githubusercontent.com/homelouis/CarOpsLauncher/main/FAQ.md แล้วช่วยแก้ให้หน่อย

---

## For the assistant

- Find the matching problem below. Give the fix the person can do on the car screen first. Use `adb` only if that does not help.
- Answer in the person's language, one step at a time, and ask what they see before the next step.
- The rules, the way to run `adb` on Mac and Windows, and how to connect are in [AI-INSTALL.md](https://raw.githubusercontent.com/homelouis/CarOpsLauncher/main/AI-INSTALL.md). They apply here too. The car must be parked.
- If nothing here matches, say so. Do not guess, do not change other settings, and do not reset the unit. See "Still stuck" at the end.
- Menu names are written as English (ไทย). The app shows Thai when the unit is set to Thai.

With `adb` connected, these read the state and change nothing:

```
adb shell "dumpsys package io.github.homelouis.carops | grep versionName"
adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME
adb shell settings get global enable_freeform_support
adb shell settings get secure enabled_notification_listeners
adb shell appops get io.github.homelouis.carops REQUEST_INSTALL_PACKAGES
adb logcat -d -b crash
```

## First start

### Open the setup guide again (ตัวช่วยตั้งค่า)

Settings > System > Setup guide (ตั้งค่า > ระบบ > ตัวช่วยตั้งค่า). It lists the home screen, location, map app, window mode, music app and permissions, with a button for whatever is still off. On a first install it opens by itself, one question at a time, and can be skipped.

## Connecting the computer

### The computer cannot find the car screen

1. The screen must be on, and USB debugging must be on in Developer options.
2. The computer and the unit must be on the same Wi-Fi. Guest networks and some phone hotspots block devices from seeing each other. Try another network or a USB cable.
3. The port is usually 5555, but some units use 7575. `adb mdns services` may show it.
4. On a Mac, "No route to host" usually means macOS is blocking the terminal or assistant app: System Settings > Privacy & Security > Local Network, allow it, restart that app.
5. With a cable, try another cable and another USB port. Some cables only charge.

### It says "unauthorized"

Accept "Allow USB debugging?" on the car screen. If it does not show, turn USB debugging off and on, then reconnect.

### It says "more than one device"

Unplug phones and close Android emulators, or choose the car with `-s SERIAL`.

### Developer options is not in Settings

Open About in the unit's settings and tap "Build number" 7 times. If the unit asks for a password, ask the shop that installed it or the maker. Do not guess passwords.

## Home screen

### The factory home screen came back

Press Home once. If the factory screen stays, set CarOps as Home again with the `set-home-activity` command in AI-INSTALL.md step 4. After an update from a version older than 2026.12.27.1358, pressing Home once is normal.

### I want the factory home screen back

On the unit: Settings > System > Original home screen (ตั้งค่า > ระบบ > หน้าหลักเดิม) and choose the factory one. Or follow "Go back to the factory home screen" in AI-INSTALL.md.

### On the factory home screen, Google Maps still opens in a small window (กลับไปใช้หน้าหลักเดิมแล้วแผนที่ยังเป็นจอเล็ก)

Android remembers the size of the map window by itself, outside CarOps. Clearing or removing CarOps does not change that. First turn off "Enable freeform windows" (เปิดใช้หน้าต่างรูปแบบอิสระ) in Developer options and really restart the unit: on many units turning the engine off only puts it to sleep.

If the map is still small, the unit has window mode built in. Versions after v2026.12.30.0921 can put it right: open CarOps and tap Settings > System > Original home screen > Change (ตั้งค่า > ระบบ > หน้าหลักเดิม > เปลี่ยน). The map, and other apps, may show for a few seconds. Then choose the factory home screen. Do this before removing CarOps. If CarOps is already gone, install it again and do the same.

### The app closes or the screen stays black

On Android 9, versions up to v2026.12.29.1308 sometimes close when GPS starts or its signal comes back. Update CarOps.

Press Home. If it happens again, read the crash log with the command above, switch back to the factory home screen so the unit can be used, and report it.

## Google Maps card

### Maps is not in the card, or a button says "Open map" (เปิดแผนที่)

1. If Maps is open full screen, press Home. CarOps puts it back in the card.
2. Check that Google Maps is installed on the unit. If the card shows "Open map", close Maps from the recent apps screen, then tap that button.
3. Check Settings > Map and weather > Show map in the card (ตั้งค่า > แผนที่และอากาศ > แสดงแผนที่ในการ์ด). If it says window mode is off on this unit, `enable_freeform_support` is not `1`: set it as in AI-INSTALL.md step 4. If the card is still empty, ask the person to restart the unit the way they normally do.

### Google Maps opens full screen when the car starts (สตาร์ทรถแล้วแผนที่เต็มจอ)

The Q11 opens the navigation app again if it was the last app when the engine went off, and up to version 2026.12.29.0857 the map in the card counted as one. Update CarOps. If you turned the car off with the map full screen, the unit may still do this: press Home, and the map goes back to its card within a few seconds.

### Only the map is left after an update (อัปเดตแล้วเหลือแต่แผนที่)

Press Home once, and CarOps comes back with the map in its card. Android 10 and 11 close CarOps to install the update and then keep it from opening itself. Versions after 2026.12.29.1209 come back by themselves, starting with the update after the one that brings the fix. This needs access to notifications, the same access that shows your music. The Android settings page behind the install question is part of the fix.

### The map covers the clock or the speedometer on a Xiaomi or Redmi tablet

These tablets use the place CarOps gives the map window but choose the size themselves, and CarOps cannot see that. Update CarOps: from 29 December 2026 the map card on Xiaomi, Redmi and POCO devices has an Open map (เปิดแผนที่) button that opens the map full screen. On an older version, turn off Settings > Map and weather > Show map in the card (ตั้งค่า > แผนที่และอากาศ > แสดงแผนที่ในการ์ด). The same switch turns the map in the card back on.

### The map stays on top of other pages or apps

Versions up to 2026.12.29.0437 could do this when another page or app was opened right after going Home, or with an app that was used in split screen before. Press Home, wait a second and open it again, and update CarOps. If it still happens after the update, ask for the model of the unit and which page or app was opened. On some devices, such as Xiaomi tablets, windows may always float on top: turn off Settings > Map and weather > Show map in the card (ตั้งค่า > แผนที่และอากาศ > แสดงแผนที่ในการ์ด).

### The map card flashes white and the map never stays (แผนที่กระพริบ)

Some units close the map window right after it opens. Versions up to 2026.12.29.0606 opened it again and again, and once more after every tap. Update CarOps: it now tries a few times, once, and then keeps the Open map (เปิดแผนที่) button, which opens the map full screen. Until then, turn off Settings > Map and weather > Show map in the card (ตั้งค่า > แผนที่และอากาศ > แสดงแผนที่ในการ์ด). Turning that switch off and on makes CarOps try the card again. Ask for the model of the unit and its Android version, and report them in GitHub issues.

### The map moved to the right of its card after pressing Back

Versions up to 2026.12.29.0606 did this: Back closes the map app, and CarOps opened it again a little beside its place. Update CarOps. Until then, restart the unit.

### The map lies in the wrong place after changing the theme

CarOps can only move a map window that it opened itself. Restart the unit, and CarOps opens the map in the right place.

### Make the app bar bigger or smaller (ขนาดเมนู)

Settings > Look > Menu size (ตั้งค่า > หน้าตา > ขนาดเมนู): Small, Normal or Large. It changes the app bar on the home screen and the All apps page, and can be changed back at any time. Versions up to 2026.12.29.0606 do not have it.

### I want the map full screen (เปิดแผนที่เต็มจอ)

Tap the map app in the bottom bar or in Apps. Home puts it back in its card. Versions up to 2026.12.29.0606 only opened it in the card.

### I closed the map with X

Tap the left card, where it says Google Maps. The map opens in the card again.

### I want Waze instead

Settings > Choose apps > Map (ตั้งค่า > เลือกแอป > แผนที่), then tap Waze or any other map app. It must be installed.

## Split screen

### How do I open two apps side by side?

Tap Shortcuts > Split screen (ทางลัด > แบ่งจอ), or Apps > Split screen. To keep a button on the app bar, use Settings > Choose apps and pick Split screen (แบ่งจอ). The slider in the bottom bar sizes the two apps. It needs the same window mode as the map card.

### It says "Window mode is off on this unit" (เครื่องนี้ยังไม่ได้เปิดโหมดหน้าต่าง)

Usually CarOps was installed from the APK file alone, without the computer steps that turn this on, for example on an Android box. Without a computer, on the unit itself (versions after v2026.12.29.1425 show these steps with buttons when you tap Split screen, or in Settings > Map and weather > Show map in the card > How to (วิธีเปิด)):

1. Android settings > About > tap "Build number" 7 times.
2. Developer options > turn on "Enable freeform windows" (เปิดใช้หน้าต่างรูปแบบอิสระ), near the bottom.
3. Restart the unit, then open Split screen again.

This also lets the map show in its card. With a computer, set `enable_freeform_support` to `1` as in AI-INSTALL.md step 4 and restart the unit. Some units hide the switch or ignore it; then the apps can only open full screen.

### One half stays empty, or an app is in the wrong place

CarOps can only move windows that it opened itself. Close that app in the recent apps screen, then tap the empty half. Some apps do not work well in a narrow window.

### The video keeps pausing

Split screen pauses video apps above 5 km/h.

## Speed and weather

### The speed stays at 0 or is missing (GPS ไม่ขึ้น)

Open Settings > System > System check (ตั้งค่า > ระบบ > ตรวจเครื่อง) in the open air. It shows the satellites the unit hears, says what is wrong with the GPS, and has a button for what can be fixed:

- **No satellites at all:** the GPS aerial behind the unit is often loose or not plugged in. Maps may still find the car by Wi-Fi, but that gives no speed.
- **Hears satellites, but too weakly:** move the aerial near the windscreen, or tap Reset GPS and wait 3 to 5 minutes in the open.
- **Only the approximate location is allowed:** allow the precise one.

Without that page:

1. Speed comes from GPS. Under a roof or in a car park it does not work, and after starting it can take a few minutes with open sky.
2. Check Settings > System > Location (ตั้งค่า > ระบบ > ตำแหน่ง) says Allowed, and that location is on in the unit's own settings.
3. If Google Maps cannot find the car either, the problem is the GPS signal or antenna, not CarOps.

### The compass is missing, faded or wrong

- It uses the GPS heading, not a magnetic sensor. After starting, it appears once the car goes faster than about 5 km/h.
- Faded means the car is standing still, or GPS is lost, and it shows the last known heading.
- If you drove while another app filled the screen and come back while stopped, it waits until the car moves again.
- It can point the opposite way for a moment while you reverse.
- To turn it on or off: Settings > Look > Compass (ตั้งค่า > หน้าตา > เข็มทิศ).

### How do I use an OBD2 adapter? (กล่อง OBD2)

This is a trial. Coolant, engine speed and battery voltage have been read in one real car, a 2016 Honda Civic, with a cheap ELM327 v1.5. Gearbox temperature and odometer have only been tested with a simulated adapter.

1. Plug a Bluetooth ELM327 adapter into the car's OBD2 socket and start the engine.
2. In Settings > Driving and care > OBD2 adapter (ตั้งค่า > ขับขี่และดูแลรถ > กล่อง OBD2), choose the adapter.
3. CarOps looks for the car by itself. If it does not find it, choose the make, model and year on the same page.

What shows depends on the car. Coolant, engine speed and battery voltage work on most; gearbox temperature and odometer on a few. CarOps only reads, and never clears fault codes.

### Does CarOps read my car's CAN bus? (CAN bus ของรถ)

In versions after v2026.12.30.0651, open Settings > Driving and care > The car's CAN bus (ตั้งค่า > ขับขี่และดูแลรถ > CAN bus ของรถ). It finds the make by itself, from the CAN box and car that are already set on the unit. This page has been tested with a simulated car only.

- **Connected (ต่อแล้ว):** the car sends data. Turn the steering wheel: the picture should turn with it. If it turns the other way, tap Swap (สลับ).
- **Waiting for the car (รอรถส่งข้อมูล):** start the engine. If it stays like this, the car does not send its steering angle through this box.
- **No CAN box is set on this unit (จอยังไม่ได้ตั้งกล่อง CAN):** the shop that fitted the unit has to set it. CarOps never changes it, because a wrong choice can stop the wheel buttons or the reversing camera.
- **No CAN service that CarOps knows, or an FYT, MTCD or Topway unit:** CarOps cannot read the CAN data there yet. The road bends with GPS instead. Nothing is broken.

On a car that has not been checked before, the road follows the wheel only after the angle agreed with GPS in a few corners both ways. To decide yourself, use Road follows the wheel (ถนนโค้งตามพวงมาลัย) on the same page.

### The OBD2 adapter is not in the list (หากล่อง OBD2 ไม่เจอ)

Some units, such as the Alpha Coustic Q11, hide cheap adapters from every app and from their own Bluetooth page. In versions after v2026.12.30.0845:

1. Plug in the adapter and turn the car on. Disconnect it from any phone or other app.
2. On the OBD2 adapter page tap Search (ค้นหา) and wait until it ends.
3. Next to The adapter is not in the list (ไม่เห็นกล่องในรายการ), tap Try (ลองต่อ). CarOps calls the addresses that cheap adapters usually have and pairs by itself. It can take a minute.
4. If that fails, find the adapter's address with a Bluetooth scanner app on a phone, and enter it with Type (ใส่).

### Gearbox temperature says the adapter cannot read it (กล่อง OBD2 ตัวนี้อ่านค่านี้ไม่ได้)

Many cheap ELM327 copies answer OK when told which part of the car to ask, and then ignore it. They can read coolant, engine speed and voltage, but not gearbox temperature or the odometer, and changing the app does not help. It takes an adapter that supports the full ELM327 commands with 29-bit addresses and classic Bluetooth.

### The speed differs from the dashboard

Normal. CarOps measures with GPS, and dashboards usually show a little more than the real speed. Go by the dashboard.

### How does the driving time work?

- It counts from when the unit gets power, which is when the car starts. After each full hour it suggests a coffee break.
- It starts again from zero when the unit restarts or wakes from sleep, when the screen was off for 10 minutes, and when you drive on after standing still for 15 minutes with GPS. Short stops and traffic lights do not reset it.
- On a phone, tablet or unit that never turns off with the car, it may go on from the last drive. To start again by hand, turn Settings > Driving and care > Driving time (ตั้งค่า > ขับขี่และดูแลรถ > จับเวลาขับรถ) off and on.
- The same switch turns the time and the reminder off.
- While another app fills the screen, the reminder is a short message on top of it. Android 13 and newer may hide that message. The card is then waiting on the home screen.

### Fuel use and trip do not show under the speed

They come from the car, not GPS. They show only on units with the `com.spd.carinfo` service that are set up for a Honda with a Raise CAN box. On other cars nothing is missing or broken. Do not change the CAN box or car type in the unit's factory settings to get them: that can stop the air conditioning and steering wheel buttons from working.

### The odometer (ODO) shows "--"

The car does not send its total distance, so it must be entered once. Press and hold the speedometer, type the number from the dashboard, and tap Save (บันทึก). Or enter it at the top of the Car care page. After that CarOps adds what the car drives.

### Trip B differs from the dashboard

CarOps counts its own trip B. While trip B shows, press and hold the speedometer and enter the dashboard's number, or 0 to start again. Trip A comes from the car and is reset on the dashboard.

### Tapping the car care strip no longer opens the list

A tap shows the next item. Press and hold to open the list. If an item is nearly due, the strip goes back to it after 10 seconds.

### Where does the PM2.5 number come from?

- In and near Thailand: the closest Pollution Control Department (Air4Thai) station within 30 km that reported in the last 3 hours. It is the 24-hour average, so it changes slowly and can differ from apps that show the last hour. Tap the number to see the station and its distance.
- Elsewhere, or when no station answers: an estimate from Open-Meteo's model. It often reads lower than a real station.
- The colours follow the Thai index: up to 15 blue, 25 green, 37.5 yellow, 75 orange, above that red.
- The Map first and Minimal themes have no clock or weather card, so the number shows only in Settings > Map and weather (ตั้งค่า > แผนที่และอากาศ), where it can also be turned off.

### The weather is missing

It needs internet and a location. Check that the unit is online and that Settings > Map and weather > Show weather is on.

## Music and sound

### The notification access switch is grey, or says "Restricted setting" (การตั้งค่าที่จำกัด)

Android 13 and newer lock this for apps installed from an APK file. No computer or Developer options needed:

1. Tap the music card in CarOps, or Settings > System > Music control > Allow. Tap the switch for CarOps even if it is grey, and close the message.
2. Android settings > Apps > CarOps > three dots at the top right > Allow restricted settings (อนุญาตการตั้งค่าที่จำกัด). This menu only appears after step 1.
3. Turn on the switch from step 1 again.

Versions after v2026.12.29.1425 show these steps with buttons. Some units leave out the menu. Then use a computer: `adb shell cmd notification allow_listener io.github.homelouis.carops/io.github.homelouis.carops.MediaAccessService`.

### The music card says "Nothing playing" (ยังไม่ได้เล่นเพลง) while music plays

1. Settings > System > Music control (ตั้งค่า > ระบบ > ควบคุมเพลง) must say Allowed. If not, tap Allow and turn on CarOps.
2. Settings > Music (ตั้งค่า > เพลง): choose Auto (อัตโนมัติ), or the app that is playing. With one app chosen, the card ignores all others.
3. The radio, AUX and some phone-link apps may not tell Android what is playing. Then the card cannot show it.

### Volume or brightness does not change

Brightness needs permission: `adb shell appops set io.github.homelouis.carops WRITE_SETTINGS allow`. If the volume buttons in CarOps do nothing, check whether the unit's own volume buttons work for the same sound.

## Updates

### No update appears

- To update at any time: Shortcuts > New version (ทางลัด > มีเวอร์ชันใหม่), or Settings > System > Update (ตั้งค่า > ระบบ > อัปเดต). Versions 2026.12.28.1410 and older have to be parked first.
- By itself the update page only shows while parked: before the car first moves, or after it has stood still for about 3 minutes. Without GPS, as in a garage, it takes about 10 minutes.
- Version 2026.12.28.0925 and older can say they could not check even with internet, because GitHub limits how often one internet connection may ask. Wait an hour and tap Check for updates once, or use a phone hotspot. Later versions do not have this limit.
- "Skip for now" (ข้ามไปก่อน) hides that version for 24 hours.
- To check now: Settings > System > Check for updates (ตั้งค่า > ระบบ > ตรวจอัปเดต). Wait a few seconds. It answers if you have the latest version or if there is no internet.

### Google Play Protect stops the update

Play Protect may offer to scan the app because it is not from the Play Store. Scanning sends the app file to Google. The person decides. If they agree and the result is safe, tap Install. If Play Protect says the app is harmful, do not install: compare the file as in AI-INSTALL.md step 1 and report it. Do not turn Play Protect off.

### "Not updated" (ยังไม่ได้อัปเดต)

The install was cancelled or refused. Tap Check for updates and try again, and accept Android's question. If it asks to allow CarOps to install apps, allow it and go back. If it still fails, install the new version over the old one with AI-INSTALL.md. Settings are kept.

### Do I lose my settings when updating?

No. They are lost only if CarOps is uninstalled.

## Settings

### Change the apps in the bar

Settings > Choose apps (ตั้งค่า > เลือกแอป): tap a slot, then the app. The map and music cards are at the end of the same row. Or press and hold an app in the list of all apps and choose where it goes.

### The language is wrong

CarOps follows the unit's language: Thai when it is Thai, English for everything else. Change it in the unit's own language settings.

### Where are the car's own settings?

Shortcuts > Car settings (ทางลัด > ตั้งค่ารถ).

### Change the theme, the car or the background

Settings > Theme, Car and road, or Background (ตั้งค่า > ธีม, รถและถนน, พื้นหลัง). Any background works with any theme.

For a colour of your own, tap the rainbow dot next to the five colours in Car and road (รถและถนน), then move the three sliders. Every car can have it, and it stays after a restart. If the car turns grey instead, the unit had too little free memory: choose one of the five colours.

### My steering wheel is on the left

Settings > Look > Steering wheel (ตั้งค่า > หน้าตา > พวงมาลัยอยู่ฝั่ง). The whole screen mirrors, so the controls are on your side and the map is on the other, and the road shows traffic on the right. A new install asks this once. After an update from an older version it stays on the right until you change it.

### The moving background is slow, hot or distracting

Settings > Theme > Moving background (ตั้งค่า > ธีม > พื้นหลังเคลื่อนไหว): choose Gentle or Off. On a unit with 4 GB of memory or less, or one that lags, also turn on Settings > Look > Lite mode (ตั้งค่า > หน้าตา > โหมดไลท์), in versions after v2026.12.29.1227. It uses less memory and draws half the frames, and the car is a little less sharp. It is off until you turn it on. CarOps also draws fewer pixels by itself when the unit cannot keep up. If the unit cannot show it at all, CarOps falls back to a plain background; choosing a moving one again makes it try again.

### The road bends the wrong way, or not at all

In version 2026.12.28.0925 and older, the road stayed straight on Hondas that share the steering angle. Update CarOps.

Only some cars share the steering angle, and which way counts up differs. CarOps compares it with GPS in real corners and corrects itself after a few turns. Newer versions also have a page to check and swap it: see "Does CarOps read my car's CAN bus?". Without the angle, the road bends from GPS, so only while driving.

## Other questions

### Does it work on other car screens?

It needs Android 9 or newer (`adb shell getprop ro.build.version.sdk` must say 28 or more, whatever the unit's settings show). Any screen shape works: the layout follows the screen's proportions, and upright screens get their own layout. Android 9 and 10 were checked in an emulator only. They need one restart after installing before apps can open in windows. On Android 9 the map card has an Open map button instead of the map, because parts of the old map can stay on screen there. Settings > Map and weather > Show map in the card turns the map on anyway. Moving backgrounds need OpenGL ES 3; without it the background is plain. It has run on one real unit with a 2000x1200 screen. 1024x600, 1024x768, 1280x720, 1280x800, 1920x480, 1920x720, 1920x1080, 1080x1080, 768x1024, 800x1280 and 1080x1920 were checked in an emulator only. Versions up to v2026.12.29.0606 squeeze the landscape layout onto upright screens, so update first.

### Does it need root, or change the unit's software?

No. It is a normal app. The factory home screen stays installed.

### What does it send out?

The approximate location to Open-Meteo for the weather and, where no Air4Thai station is near, dust (both can be turned off), and update checks to GitHub. No usage statistics. Google Maps and music apps follow their own rules.

### Should USB debugging stay on?

No. Turn it off when finished. Updates and everything else in CarOps work without it.

## Still stuck

Go back to the factory home screen if the unit cannot be used. Then help the person write a report at https://github.com/homelouis/CarOpsLauncher/issues, or as a post on https://www.reddit.com/r/CarOpsLauncher/ if they prefer Reddit, with:

- what they did, what they expected and what happened,
- the unit's model and Android version, and the CarOps version from Settings > System,
- the lines about `io.github.homelouis.carops` from the crash log, if any.

The report is public. Leave out addresses, IP addresses, serial numbers, names, Wi-Fi names, and screenshots that show a map or saved places. Show the text to the person and let them decide before it is posted.
