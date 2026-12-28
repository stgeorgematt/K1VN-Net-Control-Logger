# Net Control Logger (Windows / Linux / Android)

One Kotlin + Compose Multiplatform codebase. It walks the net control operator through the
Western Mass Emergency Net - Berkshire Section script and logs check-ins, with voice capture.

- `composeApp/src/commonMain`  - everything shared: screens, script, log, call sign parser
- `composeApp/src/desktopMain` - Windows/Linux: Vosk offline speech, audio input picker, CSV to a folder
- `composeApp/src/androidMain` - Android: the phone's speech recognizer, mic permission, share sheet

## Download the Windows installer
Go to this repository's **Releases** page and download `NetControlLogger-<version>-Windows-Installer.zip`.
Unzip it, run the `.msi`, and see `INSTALL.txt` inside for first-use steps. Nothing else is needed.

To publish a new release: set the number in `version.txt`, push it, then open the **Actions** tab, choose
"Build Windows installer" and press **Run workflow**. It builds the installer on GitHub and publishes it under
Releases as `v<version>` (about 10 minutes). Pushing a tag such as `v1.5.2` does the same.

## Run on the PC
Needs a JDK 17 or newer (Temurin is fine) and internet on the first build.

    ./gradlew :composeApp:run          (Windows: gradlew.bat :composeApp:run)

The first run downloads Gradle and the libraries, which takes a few minutes.
You can also open the folder in IntelliJ IDEA or Android Studio and run the desktop target.

## Voice on the PC
The Vosk speech model (`vosk-model-small-en-us-0.15`) is already in `composeApp/appResources/common`, so voice works
with `gradlew run` and is carried inside the installed app. Nothing to download. In the app: Settings > choose your
audio input (microphone or the sound-card input that carries the radio's receive audio) > Save.
To try a different model, put its contents in `~/NetControlLogger/model`; that folder is used before the bundled one.

## Windows installer
Double-click `build-installer.bat` (or run it in a terminal). It needs a JDK 17+ and, for the `.msi`, the free
WiX Toolset 3.x (https://github.com/wixtoolset/wix3/releases, `wix314.exe`). The installer ends up in
`composeApp\build\compose\binaries\main\msi`. It installs for the current user (no administrator prompt),
adds a Start menu entry and desktop shortcut, includes Java and the speech model (about 150 MB), and a newer
installer upgrades an older one (the version is in `version.txt`; the script raises it after each build). Without WiX the script builds a portable folder instead
(`composeApp\build\compose\binaries\main\app\NetControlLogger`) that runs by double-clicking
`NetControlLogger.exe`. An installer for Windows has to be built on Windows; it can't be built on Linux.
Your nets and settings stay in `C:\Users\<you>\NetControlLogger` and survive upgrades.

## Exporting a net
Finished nets can be exported as a **PDF net log** (landscape letter, one table of every station with type, notes
and who handled the traffic, repeating its header on each page) or as a **CSV**. Use the buttons on the "Net
secure" screen or on any past net on the home screen. On desktop the file is saved in `~/NetControlLogger/exports`
and the folder opens; on Android the share sheet opens.

## Starting a net
**Start a new net** > choose the script (**WMA Emergency Net**) > enter net control's call sign, name and QTH
(they are filled in from the last net, and are not app settings) > choose the net: **2m 9:00**, **6m 9:30**,
**440 9:45** or **220 10:00** > **Begin net**. The nets are listed under `options` in `net_script.json`.

## How a net runs
1. **Pre-announcement, net call, procedures** - read the text, press Next.
2. **Call for traffic and announcements**, **ARES/NTS officials**, **General check-ins** - the app listens for
   check-ins. Stations with traffic or announcements are only *logged* here; they are handled later.
3. **Handle traffic and announcements** - a checklist of every logged traffic or announcement, in the order
   stations checked in. Traffic items have a **Traffic handled by...** dropdown listing every station that
   checked in, and each item has a **Complete** button. Completed items drop to the bottom; **Undo** brings
   one back.
4. **Last call for check-ins** - read the last call, take check-ins, and press **Another round** for as many
   rounds as it takes. New traffic or announcements appear in the checklist right there.
   **Close net** moves on to the closing (it asks first if items are still open).
5. **Closing** - the secure time is stamped; **Finish net** saves the net and offers the CSV.

## Logging a check-in
Whether a station was heard by the microphone or typed in, the same buttons log it:
**Traffic**, **Announcement**, **Official** or **No traffic** (a plain check-in). In the table the first three can be
combined on one row (for example a station with traffic *and* an announcement); Official stays available on every
check-in step for late officials.

- **Check-in table:** every station, heard or typed, is a row in one table (newest first) with time, call sign,
  name, location, Commercial/Battery, notes, and the Traffic / Announcement / No traffic buttons. Every cell can
  be edited while the net goes on; the table scrolls sideways on a narrow screen.
- **Automatic listening:** on the check-in steps the app listens by itself. Each call sign it hears becomes a
  highlighted row with whatever else was said: name, location, commercial/battery and notes. A spoken check-in
  such as "kilo one alpha bravo charlie, Matt, North Adams, on battery" fills in all of it. Fix anything that is
  wrong, then press one of the three buttons to classify the row (the highlight goes away). **Remove** deletes a row.
- **Manual entry:** always shown, one row of fields (call sign, name, location, Commercial/Battery, an **Official**
  check box, and notes). Only the call sign is required; once it is filled in, **Traffic**, **Announcement**,
  **Traffic + announcement** and **No traffic** become available and add the row. Tick Official first for an
  official who also has traffic or an announcement.
- **Call signs can be spoken any way:** NATO phonetics ("kilo one victor november"), plain letters ("k one v n"),
  or letter names the recognizer writes as words ("kay one vee en", "double you one see tee"). Letter names are
  only tried when no call sign is found the other ways, because words like "see", "you" and "are" are common.
- **One check-in, many phrases:** the recognizer closes a phrase at every short pause, so the pieces of a check-in
  are collected and read together; the row fills in and corrects itself as more is heard (fields you have edited
  are left alone). A new check-in starts when a station says **"this is"** or **"here is"**, when a different
  call sign is heard, or after about 5 seconds of quiet.
- Hearing the same station again fills in blanks on its row but never overwrites your edits.
- Your own call sign and the repeater's (K1FFK) are ignored, so reading the script doesn't create rows.
- **Pause listening** stops the microphone. Turn automatic listening on or off for new nets in Settings.
- Heard rows you haven't classified survive closing the app. Finishing a net with some still waiting asks whether
  to log them as "no traffic" check-ins or discard them.

The name/location split is a best guess from word order and words like "name is", "in" and "from".
The original words are shown under each unclassified row so you can correct it.

## Where things are stored on the PC
`~/NetControlLogger/data` (settings, saved nets, `net_script.json`), `.../model`, `.../exports` (CSV).
Edit `net_script.json` to change the script wording; restart the app. Delete it to go back to the
built-in script. When a new version of the app changes the shape of the built-in script, your edited copy is
saved as `net_script.v<N>.backup.json` and replaced with the new one, so copy any wording changes across. Placeholders: {callsign} {name} {location} {band} {band_spoken} {time}
{secure_time} {last_callsign} {thanks_brought} (the closing "those who brought traffic and/or announcements, " phrase, empty if there were none). `kind` is one of script, checkins, handle,
lastcall, closing. On the handle step each follow-up has `appliesTo` (TRAFFIC or ANNOUNCEMENT) and is
shown under each checklist item; {last_callsign} is that item's call sign and {detail} its traffic list.
`log: ["OFFICIAL"]` adds the Official button to a check-in step.

## Make an installable PC app
    ./gradlew :composeApp:createDistributable   app folder, no extra tools needed
    ./gradlew :composeApp:packageMsi            Windows installer (needs the WiX Toolset 3 on Windows)
    ./gradlew :composeApp:packageDeb            Debian/Ubuntu package (run on Linux)
Packaging must be done on the OS you are packaging for.

## Android
Install Android Studio, open this folder, let it sync, pick a phone and press Run (module `composeApp`).
Or: `./gradlew :composeApp:assembleDebug` and copy `composeApp/build/outputs/apk/debug/*.apk` to the phone.
For offline voice, install the English offline speech pack in the phone's speech settings. Android's
recognizer works one phrase at a time, so the app restarts it after each phrase; some phones beep or flicker
the mic icon while it does.

## Tests
    ./gradlew :composeApp:desktopTest     call sign and check-in parsers (phonetics, name/location/power)

## Known limits
- Written without being able to build the Compose, Vosk and Android parts in the authoring sandbox. The
  call sign and check-in parsers were compiled and tested with a real Kotlin compiler; the rest was
  only checked by reading, so expect a compile fix or two.
- Radio audio through a speaker is much harder to recognize than a sound-card feed or your own voice
  repeating each call sign. Names that are also phonetic words (Victor, Oscar, Charlie, Mike) can be
  mistaken for part of a call sign; edit the row.
- Fixed in the script: "KIFFK" is now K1FFK and the stray ">" after "Berkshire Section" is gone.
