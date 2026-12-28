# Changelog

## 0.2.13

- **Auto search has two buttons** on a brand's page: only this brand's codes, or all brands. When a brand's codes run out, it offers to go on with all brands.
- **Update codes** now says how many remotes are new and how many were improved, lists them, and shows how many remotes the app has and which version of the codes.
- TalkBack reads the Add button.
- The "Step by step" button is no longer cut off.

## Codes 17 (Settings › Update codes, no new app version needed)

- Schneider RC902: listed under televisions, with volume and channel keys.

## 0.2.12

### New
- **Update codes** (Settings): downloads new remotes from the project's GitHub page without installing a new app version. Only runs when you tap it; the codes then work offline.
- **77 more code tables, 68 of them air conditioners**, from the latest SmartIR release and the Linux kernel: Daikin, Fujitsu, Panasonic, Mitsubishi, Samsung, Gree, Hisense, Tadiran, Hitachi, Hyundai, Whirlpool and others. New brands include Winia, Trane, Olimpia Splendid, Kaysun, Elco, Hommer, ECA and Silvercrest.

### Fixed
- **Freeze when leaving a remote** and stutter when opening one: saved Wi-Fi devices were decrypted and the infrared chip was asked on the screen's own thread, every key prepared its own click sound, and a remote opened through two page changes. All of that is gone or happens in the background.
- **Bluetooth remote**: starting, pairing and connecting have time limits and one retry instead of waiting forever; it recovers when Bluetooth is switched off and on, connects by itself after pairing, survives rotation and system dialogs, and lists TVs and computers before headphones. A connection attempt can be cancelled.
- **Wi-Fi remotes** reconnect when you come back to the app, and an Android TV connection is really closed when you leave.
- A widget for another device now opens that device when a remote is already open.
- 18 air conditioner tables updated with SmartIR's corrections: more modes for Philco, Zephir and Electra, and more model names for Daikin, Mitsubishi Electric and Cooper & Hunter.

## 0.2.11

### New
- **1,225 more remotes and 293 new brands**, now also from the LIRC remotes database and GirrLib. Among them Schneider, Nokia, Siemens, Konka, Goodmans, Fagor, Technotrend, Starsat, Foxtel, Multichoice, SABA, Dish Network and Bell. Remotes whose device type is not known are under "Other".
- **25 more IR protocols**: RECS-80, Thomson, Dish Network, DirecTV, Media Center (RC6), Proton, old Panasonic, Nokia (Freebox), Emerson, Scientific Atlanta, XMP, Zenith, Blaupunkt, Akai, Fujitsu 56-bit, CanalSat, Kathrein, Konka and others. IRDB files with them can be imported too.
- **Schneider**: 11 remotes (RC202, RC206, FB2000, RC901, RC902, RC-193, RC-114, RC-116, Festival 2000, Music Center, SVC568RC). The full Vestel remote is also offered for newer Schneider LED TVs.

## 0.2.10

### New
- **Bluetooth remote** (Android 9+, if the phone maker allows it): the phone becomes a mouse, arrows, media remote and keyboard for Android TV, streaming boxes and computers. Nothing to install on the other device.
- **Mouse and keyboard over Wi-Fi**: pointer for LG webOS and Samsung TVs; typing for LG, Samsung, Roku and Kodi. Number and colour keys for LG and Samsung.
- **More Wi-Fi devices**: Sony Bravia (with a key set on the TV), Philips (non-Android), Panasonic Viera (up to about 2018), Kodi and Enigma2 satellite receivers (Dreambox, VU+ …).
- **Accessibility page in Settings**: text size (80–200 %), bold text, high contrast, button size up to Extra large, and animations On / Fades only / Off.
- **Search in Settings**, in English, Arabic and Hebrew, including everyday names ("font", "vibration").
- **Screen readers**: headings, device actions, the AC temperature dial (adjust like a slider), selected modes, colour names, D-pad in your language, and move actions when arranging tiles.
- **Foldables, dual screens and tablets**: Settings and the AC remote use two panes, split at the hinge; remotes keep to one side of it.
- **New app icon and opening animation.**

### Changed
- "Favorite commands and AC states" is now **My shortcuts**, with a clearer explanation of how to fill it.
- The home page title is the app's name unless you chose your own.
- Device names wrap to two lines in a smaller size instead of being cut; new air conditioners get a short name ("Samsung AC").

### Fixed
- Pressing Back twice quickly during a page change left an empty screen.
- Uneven animations: shorter, lighter page changes, no endless animation in Settings, less work while scrolling.
- Every start read the whole code catalogue; it is now read only after an install or update.
- Captured air conditioner remotes use much less memory.

## 0.2.8

### New
- **1,296 more remotes and 416 new brands**: TVs (234), DVD / Blu-ray (204), TV and cable boxes (179), audio (343), other devices (89), air conditioners with simple remotes (58), LED lights (57), fans (56), projectors (52), heaters and fireplaces (24).
- **14 more IR protocols**, so imported Flipper and IRDB files work for more brands: Panasonic (Kaseikyo), JVC, Sharp, Denon, Pioneer, Mitsubishi, RCA (two carriers), Aiwa (NEC 42-bit), Samsung 36-bit, Samsung with 16-bit address, Bose, Motorola cable boxes, and the 12-bit code of many fans and heaters.
- **Fujicom webOS TVs**: the LG remote is now one of the codes to try.
- **LG full remote**: HDMI 1-4 keys.
- **Air conditioner blades**: move the air up or down, swing or stop, with a small picture of the unit. Fixed positions for Gree / Tadiran, Electra (AUX type), captured remotes that include them, Gree Wi-Fi units and Sensibo; Midea / Coolix types get swing and "next position".
- **Animations**: tiles, cards and settings rows react when pressed; screens, settings categories and home edit tabs slide; dialogs grow in and fade out. They follow the direction of Arabic and Hebrew and Android's "Remove animations" setting.

### Fixed
- Some captured air conditioner remotes (e.g. Samsung, Electrolux) always turned swing on; the normal code is now the one without swing.
- Auto search only tried the first 200 codes of a device type; it now tries all of them.
- Buttons stored as RC5X in Flipper files (some Philips, Marantz, TechniSat and ViewSonic remotes) were sent as RC5, a different signal.

## 0.2.7

### New
- **New device types**: DVD / Blu-ray players (148) and heaters / fireplaces (12); "Other" now holds cameras, robot vacuums, HDMI switches, curtains, consoles, car stereos and more (181). 1336 single-capture remotes from 500+ brands in all.
- **Choosing a code**: confirmed remotes are shown first under **Recommended**; each code is one compact line (number, name, Test, Use; tap the number for details); one "Not sure which code?" card offers Step by step and Auto search; "Use" opens a quick sheet with the device icon, name, one-tap room chips and a big Save.
- **Auto search** and **LED / RGBW controllers** from 0.2.6 are included in this release.

### Fixed
- The remote no longer shows empty rows (e.g. a gap at the top after moving keys).
- Dark mode colours follow your theme colour (backgrounds, cards and chips carry its tint), and the system navigation bar no longer shows a grey strip.

## 0.2.6

### New
- **Auto search**: don't know the code (e.g. Fujicom TVs)? On any brand list or model page tap "Don't know which code? Auto search". The app sends Power with every code, one after another; tap **It reacted!** when the device turns off, then pick the right code from the last three and save it.
- **More remotes**: LED strips and RGB / RGBW controllers (78, with colour dots, brightness and effects), soundbars, AV receivers and speakers (239 audio in total), fans and air purifiers (27). 851 single-capture remotes in all.

## 0.2.5

### New
- **572 more remotes**, each a single capture from Flipper-IRDB or irdb that uses a protocol the app can send: 329 TVs (108 brands), 108 projectors (52 brands), 70 TV / IPTV / satellite boxes (51 brands, incl. MAG 250 and the MAG TV box remote) and 65 AV receivers. Test each with the Power test before saving.
- **Simpler home**: one **Edit home** with three tabs (Devices, Look, Rooms) replaces Edit home, Customize home and the Rooms page; the menu is just Edit home, Favorite buttons, Settings and About. Wi-Fi devices are added from the + button.
- Remote and AC screens no longer show the device card (the name is in the top bar; details are in the ⋮ menu).

### Fixed
- Smoother scrolling and less battery use: device settings are decoded once instead of on every redraw, and the "new key" and test animations only run while shown.
- Glass theme: menus, sheets and dialogs are solid enough to read; only cards on the page are see-through.

## 0.2.4

### New
- **Phone volume buttons control the remote**: on an IR or Wi-Fi TV remote, your phone's + / − keys change the device's volume (hold to repeat). Switch it off in Settings › Remote buttons.
- **Glass theme**: soft colours behind see-through cards (Settings › Appearance).
- **Two new button styles: Glass and 3D** (raised keys that press down).
- **Layout editor**: tap a button to select it, then move it with arrows, change its width and height, or tap an empty spot to move it there; tap it again to edit.
- **Settings** is now a short list of categories (each shows what is set) that open their own pages.

## 0.2.3

### New
- **Volume and channel pills work like a real rocker**: tap the top half for +, the bottom half for −, hold to repeat, or slide a finger up and down to step.
- **14 more full remotes**: Soniq, Emerson, Element, Dynex, Sceptre and Bauhn TVs; Epson, BenQ and ViewSonic projectors; TechniSat boxes; Yamaha, Bose, Vizio and Philips soundbars. Each key is agreed by at least two independent captures.
- Search finds **MAG** boxes as "MAG", "MAG TV" or "Infomir", and **yes** as "יס".
- Fewer buttons: the remote's top bar has just Edit and a menu (favorites, touchpad, style, details); Edit home and Customize moved into the Home menu.

## 0.2.2

### New
- **Custom AC quick settings**: save the current AC setup under a name, as many as you like; long-press one to rename, update or delete it.
- **Get new buttons on existing remotes**: when a full remote exists for your device's brand, the remote offers it ("N more buttons available → Update"). Your name, room, look and layout stay.
- **Edit home** redesigned: icon hints, a size pill on each tile, and hidden devices listed at the bottom so you can show them again.
- **Delete row** in the layout editor (from a key's menu, or the × on an empty row).
- Keys you add in the layout editor are highlighted on the remote after saving.
- **Hold a button** to keep sending it, like a real remote (fast volume, hold-OK menus, hold-power). Add buttons to favorites with the star in the remote's top bar.
- **yes satellite box** remote (older yes remote, 35 keys) under TV box › yes.
- **Edit layout looks like the remote**: same button style, round D-pad and volume/channel pills while you edit.
- Code-set list redesigned: numbered compact cards, the model as the title, tap a card to test it.
- **Testing codes** starts with **Power**, you can switch the test key (Power, Mute, Vol +…), and the "Did the device respond?" step has a big send button and clear Yes / No.

### Fixed
- A button you added in Edit layout (e.g. Home) could stay hidden on the remote after saving.
- Wi-Fi devices shown as offline after the router gave them a new IP: the app now finds them again.
- Wi-Fi: longer waits and an automatic second try before "didn't answer in time", plus tips on what to check.
- The same Wi-Fi device could be saved twice.
- A removed TV box brand still showed in the device list.

## 0.2.1

### New
- **Signed release APK** (about 10 MB, optimized) instead of the debug build. Uninstall earlier test builds before installing.
- **Full TV remotes** with arrows, OK, Home, Back, media and app keys (Netflix, Prime Video…) for Samsung, LG, Sony, Philips, Toshiba, Hisense, Vizio, Hitachi, Insignia, Roku TV, Fire TV Edition, Vestel-made TVs, Apple TV, plus LG and Sony soundbars.
- **Edit home**: drag tiles, one tap to resize or hide; one-tap size and colour in the long-press menu.
- **Layout profiles**: save a remote layout under a name and load it later.
- **Button order** per remote (Smart TV / Classic TV); **IR repeat**; **Check for updates** reads GitHub releases.
- Press Back twice to exit; temperature unit applies to AC defaults; better tablets, foldables and large text.
- Project is now **GPL-3.0** with contributing guide, code of conduct, security policy and issue/PR templates.

### Fixed
- Buttons added in the layout editor with an arrow or OK action were hidden after saving.

## 0.2.0

### New
- **15 languages** (added French, Spanish, German, Portuguese, Italian, Russian, Turkish, Persian, Hindi, Chinese, Indonesian, Urdu).
- **Themes**: six accent colours, wallpaper colours (Android 12+), pure‑black dark mode; pick language and theme on the first screen.
- **Home filters** (All, Favourites, Wi‑Fi, rooms) replace the bottom bar; everything is reachable from Home.
- **IR repeat** setting (1–5 sends per press).
- **Wi‑Fi remotes**: Android TV / Google TV (pairing code), Samsung, LG, Roku; Wi‑Fi ACs (Gree/Tadiran, Daikin, Electra Smart, Sensibo); discovery and add by IP.
- **Remote type** setting: Automatic / Infrared + Wi‑Fi / Wi‑Fi only. Phones without an IR emitter show only Wi‑Fi devices.
- **Layout editor** for every remote: icons, labels, colours, shapes, sizes, drag, swap, undo/redo, auto layout.
- **Five button styles**: Classic, Modern, Minimal, Compact, Vivid.
- **Touchpad mode** for the D‑pad: swipe to move, tap for OK.
- **AC screen redesign**: draggable dial, mode/fan/feature tiles, presets, **off timer**; settings can be changed while the AC is off.
- **Home**: customisable title, layout and sections; tile sizes, icons and colours; drag to rearrange; Wi‑Fi devices on home.
- **Rooms** redesign with quick‑add suggestions, a room page and a device checklist.
- **Widgets**: device remote and favourites.
- **More codes**: 470 code sets (from 153), LED strips and bulbs, generic Android TV boxes (X96, Tanix, Beelink, Mecool and more).
- **Settings** redesign with version, update check and developer info; new introduction and loading screen.

### Fixed
- Dark mode showed black text on the loading and introduction screens.
- The standard remote placed keys off‑centre and on top of each other.
- Renaming put the cursor before the existing name.

## 0.1.0
- First version: infrared remotes for ACs, TVs, TV boxes, audio, projectors and fans; code wizard; importers; English / Arabic / Hebrew.
