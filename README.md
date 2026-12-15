&nbsp; <img src="https://github.com/oliexdev/openScale/blob/master/fastlane/metadata/android/en-GB/images/icon.png" alt="openScale logo" height="60"/> &nbsp;openScale [![CI](https://github.com/oliexdev/openScale/actions/workflows/ci_master.yml/badge.svg)](https://github.com/oliexdev/openScale/actions/workflows/ci_master.yml)
[![Translation status](https://hosted.weblate.org/widgets/openscale/-/strings/svg-badge.svg)](https://hosted.weblate.org/engage/openscale/?utm_source=widget)
=========

Open-source weight and body metrics tracker, with support for Bluetooth scales

<a href="https://f-droid.org/repository/browse/?fdid=com.health.openscale" target="_blank">
  <img src="https://f-droid.org/badge/get-it-on.png" alt="Get it on F-Droid" height="80"/>
</a>
<a href="https://play.google.com/store/apps/details?id=com.health.openscale.oss" target="_blank">
  <img src="https://play.google.com/intl/en_us/badges/images/generic/en-play-badge.png" alt="Get it on Google Play (Beta)" title="Beta version only" height="80"/>
</a>

> [!NOTE]
> On [Google Play](https://play.google.com/store/apps/details?id=com.health.openscale.oss) the **openScale** version is offered as an open beta.
> 
> For the latest development state, install the latest [openScale dev](https://github.com/oliexdev/openScale/releases/tag/dev-build) build from the [GitHub release page](https://github.com/oliexdev/openScale/releases).
> Please be aware that the development version, may contain bugs, and will not receive automatic updates.

## Redesigned interface

This fork organizes openScale around **Today**, **Trends**, **History**, and **Settings**.
Today shows the latest weight and available body metrics, Trends groups charts and analysis,
and History offers both an entry list and the full measurement table. The new navigation
switches to a rail on wide screens.

Build the debug APK with `cd android_app && ./gradlew assembleDebug` using JDK 21
and Android SDK Platform 37. The APK is written to `android_app/app/build/outputs/apk/debug/`.

For a smaller download, build with code and resource shrinking enabled.

```bash
cd android_app
./gradlew assembleDebug -PcompactApk=true -PbuildNumber="$(date +%s)"
```

Use a build number higher than the installed APK's version code for updates. The compact build
shares the development package ID and signing key. Use the normal debug build for debugger access.

### Tailnet app updates

Install a debug build with the updater once. Open **Settings → App updates** while
connected to Tailscale. The app checks on launch and periodically in the background.
Use **Download and install** to fetch a newer build and approve the update in Android's
installer. On first use, enable **Allow from this source** for openScale and return to
the update screen. You can switch off automatic checks and still check manually.

The updater uses the private Tailscale feed at `100.123.0.121:8768`. It verifies the
download size, SHA-256, application ID, version, and signing certificate. The service
reads `/manifest.json` and `/app.apk` from the same published build. Release, beta,
and OSS builds keep the fork's offline configuration.

### Daily measurement reminder

The reminder defaults to 10:00 AM in the phone's local time. It posts a silent
notification if the selected profile has no reading that day. Saving a reading
clears the notification. Customize or turn off the reminder under
**Settings → General → Reminder**.

Allow notifications there if Android asks. **Allow exact reminder time** opens
Android's Alarms & reminders settings. Without that access, Android may deliver
the notification after the scheduled time.

### Daily walk log

Open **Today → Walk log** or tap the separate silent 10:00 AM walk reminder.
Log the day's walking minutes toward the 60-minute goal, or mark the day as
skipped. Either answer clears the reminder. The walk log has its own reminder
switch, a seven-day summary, and controls to add, edit, or delete past entries.
Walk history is kept per profile in the openScale database backup.

Enter minutes and choose a slow, moderate, or brisk pace to preview estimated
active kilojoules before saving. The calculator defaults to the profile's most
recent weight on or before the entry date. Enter a weight in kilograms to override
it or to estimate without a scale reading. Saved walks retain the pace and weight
used. Estimates assume level ground and subtract resting energy.
[2024 Adult Compendium of Physical Activities](https://pacompendium.com/walking/)

**Weight-loss forecast** shows the estimated weight change after 4, 12, 26, and
52 weeks. Adjust starting weight, pace, minutes per walk, and the number of extra
walks each week. The scenario assumes a stable starting weight, level walks,
and unchanged food intake and other activity. It uses a simplified adult model
inspired by Hall et al., with lower maintenance and walking energy needs as
weight falls. [Hall et al. on energy imbalance and body weight](https://pmc.ncbi.nlm.nih.gov/articles/PMC3880593/)

# Summary :clipboard:

Monitor and track your weight, BMI, body fat, body water, muscle and other body metrics in an open source app that:
* has an easy to use user interface with graphs,
* supports various Bluetooth scales,
* doesn't require you to create an account,
* can be configured to only show the metrics you care about, and
* respects your privacy and lets you decide what to do with your data.

# Supported Bluetooth scales :rocket:
openScale has built-in support for a number of Bluetooth (BLE or "smart") scales from  many manufacturers, e.g. Beurer, Sanitas, Yunmai, Xiaomi, etc. (see model list below). Together with our users we constantly improve and extend the set of supported scales and in many cases pick up where the original app falls short.

- Custom made Bluetooth scale
- Beurer BF105, BF500, BF600, BF700, BF710, BF720, BF800, BF850, BF950 and BF1000
- Digoo DG-S038H
- Excelvan CF369BLE
- Exingtech Y1
- Hesley (Yunchen)
- MGB
- Medisana BS444, BS440
- Runtastic Libra
- Sanitas SBF70
- Silvercrest SBF75, SBF77
- Vigorun
- Xiaomi Mi scale v1 and v2
- Yunmai Mini, SE and X
- iHealth HS3
- Easy Home 64050
- and many more

Please see [openScale wikipage](https://github.com/oliexdev/openScale/wiki/Supported-scales-in-openScale) for the full list and the level of support for each scale.

For scales without Bluetooth, or Bluetooth scales not (yet) supported by openScale, measurements can be manually entered in a quick and easy way.

# Supported metrics :chart_with_upwards_trend:
Weight, BMI (body mass index), body water, muscle, LBM (lean body mass), body fat, bone mass, waist circumference, waist-to-height ratio, hip circumference, waist-hip ratio, visceral fat, chest circumference, thigh circumference, biceps circumference, neck circumference, body fat caliper, BMR (basal metabolic rate), TDEE (Total Daily Energy Expenditure), Calories and custom metrics. Each entry can also have an optional comment.

<b>Note:</b> don't worry if you think the list is too long: metrics you don't use can be disabled and hidden.

# Other features :zap:
- Resizable widget to show the latest measurement on the home screen
- Configure your weight unit: kg, lb or st
- Set a goal to help keep your diet
- Displays all your data on a chart and in a table to track your progress
- Evaluates measurements and gives a quick visual feedback to show you if you're within or outside the recommended range given your age, sex, height etc.
- Import or export your data from/into a CSV (comma separated value) file
- Supports body fat, body water and lean body mass estimations based on scientific publications. Useful if your scale doesn't support those measurements.
- Support for multiple users
- Support for assisted weighing (e.g. for babies or pets)
- Support for people with amputations
- Partially or fully translated, see [weblate project site](https://hosted.weblate.org/projects/openscale/#languages) for the full list
- Optional dark theme selectable

# Privacy :lock:
This app has no ads and requests no unnecessary permissions. The location permission is only needed to find a Bluetooth scale. Once found the permission can be revoked (or never granted if Bluetooth isn't used).

openScale doesn't send any data to a cloud and not having permission to access the internet is a strong guarantee of that.

If you want to synchronize your openScale measurements with external services, you can install [openScale sync](https://github.com/oliexdev/openScale-sync).

# Questions & Issues :thinking:

Before asking, please first read the [FAQ](https://github.com/oliexdev/openScale/wiki/Frequently-Asked-Questions-(FAQ)), the [openScale wiki](https://github.com/oliexdev/openScale/wiki) and try to [find an answer](https://github.com/oliexdev/openScale/issues) in existing issues. If you still haven't found an answer, please create a [new issue](https://github.com/oliexdev/openScale/issues/new/choose) on GitHub.

# Donations :heart:

If you would like to support this project's further development, the creator of this project or the continuous maintenance of this project, feel free to donate via [![PayPal Donation](https://img.shields.io/badge/PayPal-00457C?style=for-the-badge&logo=paypal&logoColor=white)](https://www.paypal.com/cgi-bin/webscr?cmd=_s-xclick&hosted_button_id=H5KSTQA6TKTE4&source=url) or become a [![GitHub Sponsor](https://img.shields.io/badge/sponsor-30363D?style=for-the-badge&logo=GitHub-Sponsors&logoColor=#white)](https://github.com/sponsors/oliexdev). Your donation is highly appreciated. Thank you!

# Contributing :+1:

If you found a bug, have an idea how to improve the openScale app or have a question, please create new issue or comment existing one. If you would like to contribute code, fork the repository and send a pull request.

If you want to help to support your Bluetooth scale please see [How-to support a new scale](https://github.com/oliexdev/openScale/wiki/How-to-support-a-new-scale) for further information.

If you want to help to translate the app in your language please see [here](https://github.com/oliexdev/openScale/wiki/Frequently-Asked-Questions-(FAQ)#why-is-my-language-xyz-is-missing-or-incomplete)

# Screenshots :eyes:

<table>
  <tr>
    <th>
        <a href="docs/screens/1_overview.png" target="_blank">
        <img src='docs/screens/1_overview.png' width='200px' alt='image missing' /> </a>
    </th>
    <th>
        <a href="docs/screens/2_bluetooth.png" target="_blank">
        <img src='docs/screens/2_bluetooth.png' width='200px' alt='image missing' /> </a>
    </th>
    <th>
        <a href="docs/screens/3_chart.png" target="_blank">
        <img src='docs/screens/3_chart.png' width='200px' alt='image missing' /> </a>
    </th>
    <th>
        <a href="docs/screens/4_insights.png" target="_blank">
        <img src='docs/screens/4_insights.png' width='200px' alt='image missing' /> </a>
    </th>
  </tr>
  <tr>
    <th>
        <a href="docs/screens/5_statistics.png" target="_blank">
        <img src='docs/screens/5_statistics.png' width='200px' alt='image missing' /> </a>
    </th>
    <th>
        <a href="docs/screens/6_body_metrics.png" target="_blank">
        <img src='docs/screens/6_body_metrics.png' width='200px' alt='image missing' /> </a>
    </th>
    <th>
        <a href="docs/screens/7_table.png" target="_blank">
        <img src='docs/screens/7_table.png' width='200px' alt='image missing' /> </a>
    </th>
    <th>
        <a href="docs/screens/8_languages_themes.png" target="_blank">
        <img src='docs/screens/8_languages_themes.png' width='200px' alt='image missing' /> </a>
    </th>
  </tr>
</table>

<table>
  <tr>
    <th>
        <a href="docs/screens/tablet.png" target="_blank">
        <img src='docs/screens/tablet.png' width='408px' alt='image missing' /> </a>
    </th>
    <th>
        <a href="docs/screens/tablet_settings.png" target="_blank">
        <img src='docs/screens/tablet_settings.png' width='408px' alt='image missing' /> </a>
    </th>
  </tr>
</table>

# License :page_facing_up:

openScale is licensed under the GPL v3, see LICENSE file for full notice.

    Copyright (C) 2025  olie.xdev <olie.xdeveloper@googlemail.com>
    
    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    (at your option) any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <http://www.gnu.org/licenses/>
