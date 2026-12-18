# Moon Compass 🌙🧭

An Android sky compass for the Moon. Hold your phone up, point it around, and the dial shows
exactly where the Moon is in **your** sky right now, with its phase, distance, and the times it
rises, transits and sets. Pick any date and time (2010, next Ramadan, 2035) and it will tell you
where the Moon was or will be.

Made for Android 8.0+ (API 26). Works fully offline: no internet permission is requested.

## What it shows

| On the dial | Meaning |
|---|---|
| **Centre** | straight overhead (the zenith) |
| **Bright ring** | the horizon. Inside the ring is above the horizon, outside is below it |
| **Faint rings** | 30° and 60° altitude guides |
| **Letters N / E / S / W** | true compass directions, so the whole sky turns as you turn |
| **Moon disc** | its real position, with the lit side facing the Sun as it does in the sky |
| **Orange dot** | the Sun (drawn faint when below the horizon) |
| **Blue pointer at the rim** | where the top of your phone is pointing |

Under the dial: azimuth and altitude of the Moon (azimuth, altitude, direction), the phase
(name, % lit, distance in km), rise / transit / set times with the rise and set directions, the
next new moon and full moon, your coordinates, and today's magnetic declination.

## Controls

- **LIVE** - follow the real clock.
- **DATE & TIME** - pick any date and time and see where the Moon was or will be. Tap **LIVE**
  (shown as **GO LIVE** once you leave real time) to return to now.
- **PLACE** - type latitude and longitude (decimal degrees; north/east positive).
- **GPS** - use the phone's location.
- No compass sensor? Drag left or right on the dial to turn the sky by hand.

## How it works

Everything is computed on the phone, from first principles, with no network and no third-party
astronomy library at runtime:

- **Moon position**: E. W. Brown's lunar theory via the Nautical Almanac Office's *Improved Lunar
  Ephemeris* reduction (Montenbruck & Pfleger), with nutation, precession, topocentric parallax,
  atmospheric refraction, and the Moon's apparent semi-diameter for rise/set events. Verified
  against [Astronomy Engine](https://github.com/cosinekitty/astronomy) to ~0.001° in azimuth and
  altitude and ~1 s in rise/set times.
- **Sun, phase and limb**: Meeus, *Astronomical Algorithms* ch. 25 and 48; the bright-limb
  orientation is computed with vectors so it cannot flip sign.
- **Magnetic declination**: NOAA/NCEI World Magnetic Model 2025 (WMM2025), degree/order 12.
  The compass heading uses the rotation-vector / accel+mag sensors and is corrected to true
  north with that declination. No network call to a geomagnetic API is needed.
- **Heading**: the direction the back camera or the phone's top edge points, blended smoothly by
  posture, so the dial is right whether you hold the phone upright or flat.

The only permissions are location (optional, for your position) - everything else is offline.

## Install

Grab the APK from [Releases](https://github.com/RakibulWikiExpert/moon-compass/releases/latest),
open it on your phone, allow "install from unknown sources", done. Debug-signed: fine for
sideloading, not for Play Store upload.

GitHub Actions also builds on every push (workflow in `.github/workflows/build.yml`) and attaches
the APK to any `v*` tag.

## Build

```bash
export JAVA_HOME=/path/to/jdk17
./gradlew assembleDebug
```
APK at `app/build/outputs/apk/debug/app-debug.apk`.

## Credits

- Lunar and solar math ported from [Astronomy Engine](https://github.com/cosinekitty/astronomy)
  (MIT, Don Cross), itself after Montenbruck & Pfleger.
- WMM2025 coefficients: NOAA/NCEI and British Geological Survey (public domain). Synthesis
  follows the [geomagnetism](https://github.com/naturalatlas/geomagnetism) port (MIT).

## License

MIT
