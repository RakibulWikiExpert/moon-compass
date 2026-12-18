# Moon Compass 🌙🧭

An Android sky compass for the Moon. Hold your phone up, point it around, and the dial shows
exactly where the Moon is in **your** sky right now, with its phase, distance, and the times it
rises, transits and sets. A little observer stands at the centre of the dial with an arrow that
follows the Moon, a green arrow to the **Qibla**, and the Sun. Pick any date and time (2010, next
Ramadan, 2035) and it tells you where the Moon was or will be.

Made for Android 8.0+ (API 26). The astronomy is fully offline; weather and place-name lookups
use the network when available and are cached.

## What it shows

| On the dial | Meaning |
|---|---|
| **Centre** | straight overhead (the zenith) |
| **Bright ring** | the horizon. Inside the ring is above the horizon, outside is below it |
| **Faint rings** | 30° and 60° altitude guides |
| **Letters N / E / S / W** | true compass directions, so the whole sky turns as you turn |
| **Little person** | you, the observer, standing at your place under the sky |
| **Cream arrow** | points from you to the Moon, every moment |
| **Green arrow** | points from you to the Qibla (the Kaaba, Masjid al-Haram, Makkah) |
| **Moon disc** | its real position, with the lit side facing the Sun as it does in the sky |
| **Orange dot** | the Sun (drawn faint when below the horizon) |
| **Cloud veil** | dims the dome according to today's cloud cover / haze |
| **Blue pointer at the rim** | where the top of your phone is pointing |

On the screen:

- **Place name** (from OpenStreetMap), coordinates, GPS accuracy, magnetic declination.
- **Weather** from Open-Meteo: temperature in °C, conditions, cloud cover, haze, plus a plain
  verdict like *"Clear sky — great view of the Moon"* or *"Overcast — the Moon is hidden"*.
- **Rise / transit / set** times and directions; **next new moon / full moon**; **zodiac sign**
  the Moon is in.
- **Qibla bearing and distance** to the Kaaba, with the arrow on the dial.
- **Hijri date** (Umm al-Qura calendar).
- **Compass accuracy** (High / Medium / Low) with a tap-to-calibrate panel.
- A rotating **"did you know"** line: moonlight travel time, perigee/apogee dates and distances,
  how high the Moon climbs today and when, its apparent size, age, phase angle, sunrise/sunset,
  and some lunar trivia.

## Controls

- **LIVE** — follow the real clock.
- **DATE** — pick any date and time. Tap **GO LIVE** to return to now.
- **PLACE** — type latitude/longitude, or search a city name.
- **GPS** — use the phone's location.
- **COMPASS ACCURACY** cell — opens calibration:
  - *Recalibrate sensors (figure-8)* — wave the phone in a figure-8 to refresh the magnetometer.
  - *Align with the Moon* / *Align with the Sun* — hold the phone level, point its top edge at
    the object and tap Align; the dial locks to that known true direction (this fixes a
    rotated N/E/S/W).
  - *Clear manual offset* — removes a stored alignment offset.
- No compass sensor? Drag left or right on the dial to turn the sky by hand.
- **বাংলা / English** chip in the header switches the whole interface between English and
  Bengali (the choice is remembered).
- The centre of the dial is a "you are here" dot with a small compass cross; the cream arrow
  points to the Moon and the green arrow to the Qibla.
- Credit line in the header: *Developed by Khokon*.

## If east/west looks tilted

The heading is computed from the phone's rotation-vector sensor and corrected with the WMM2025
magnetic declination for your place. The maths is checked to 0.00° in every phone posture, so a
tilted rose almost always means the **magnetometer is offset** — a magnetic case, a nearby
speaker/metal, or a stale calibration. Open **COMPASS ACCURACY → Recalibrate sensors
(figure-8)**, or if you want it exact, **Align with the Moon** while pointing the phone's top
edge at it.

## How it works

Everything astronomical is computed on the phone, from first principles, with no astronomy
library at runtime:

- **Moon position**: E. W. Brown's lunar theory via the Nautical Almanac Office's *Improved Lunar
  Ephemeris* reduction (Montenbruck & Pfleger), with nutation, precession, topocentric parallax,
  atmospheric refraction, and the Moon's apparent semi-diameter for rise/set events. Verified
  against [Astronomy Engine](https://github.com/cosinekitty/astronomy) to ~0.001° in azimuth and
  altitude and ~1 s in rise/set times.
- **Sun, phase and limb**: Meeus, *Astronomical Algorithms* ch. 25 and 48; the bright-limb
  orientation is computed with vectors so it cannot flip sign.
- **Qibla**: great-circle initial bearing and haversine distance to the Kaaba (21.422487° N,
  39.826206° E).
- **Magnetic declination**: NOAA/NCEI World Magnetic Model 2025 (WMM2025), degree/order 12.
- **Hijri date**: `java.time.chrono.HijrahDate` (Umm al-Qura).
- **Weather**: [Open-Meteo](https://open-meteo.com) current conditions, no API key.
- **Place names**: OpenStreetMap [Nominatim](https://nominatim.org) reverse/forward geocoding,
  used politely (one request per second, cached).

Permissions: location (optional, for your position) and internet (weather + place name).

## Install

Grab the APK from [Releases](https://github.com/RakibulWikiExpert/moon-compass/releases/latest),
open it on your phone, allow "install from unknown sources", done. Debug-signed: fine for
sideloading, not for Play Store upload.

GitHub Actions builds on every push (`.github/workflows/build.yml`) and attaches the APK to any
`v*` tag.

## Build

```bash
export JAVA_HOME=/path/to/jdk17
./gradlew assembleDebug
```
APK at `app/build/outputs/apk/debug/app-debug.apk`.

## Credits

- Lunar and solar math ported from [Astronomy Engine](https://github.com/cosinekitty/astronomy)
  (MIT, Don Cross), itself after Montenbruck & Pfleger.
- WMM2025 coefficients: NOAA/NCEI and British Geological Survey (public domain); synthesis
  follows the [geomagnetism](https://github.com/naturalatlas/geomagnetism) port (MIT).
- Weather by Open-Meteo; place names © OpenStreetMap contributors (ODbL).

## License

MIT
