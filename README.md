<h1 align="center">MLgramm</h1>

<p align="center">
  A third-party Telegram client for Android, based on
  <a href="https://github.com/exteraSquad/exteraGram">exteraGram</a>
  and the <a href="https://github.com/DrKLO/Telegram">official Telegram sources</a>.
</p>

> MLgramm is a modified version of exteraGram. It is not exteraGram and is not endorsed by its
> authors. See [ADDITIONAL_TERMS.md](ADDITIONAL_TERMS.md) for the terms that come with the base
> project.

## What it has

- Everything from exteraGram, including Python plugins (`full` flavor, see
  [`plugins-pysdk`](plugins-pysdk/README.md)).
- Its own package name (`com.mlgramm.messenger`), so it installs next to exteraGram and Telegram.
- Links to this repository in the settings instead of the exteraGram community and donation blocks.

Planned: MLgramm-specific settings and a support bot with a supporter badge.

## Building on GitHub (no local setup)

1. Create your own `APP_ID` and `APP_HASH` at <https://my.telegram.org/apps>.
2. In the repository open **Settings → Secrets and variables → Actions** and add:

   | Secret | Required | What |
   |---|---|---|
   | `APP_ID` | yes | Telegram API id |
   | `APP_HASH` | yes | Telegram API hash |
   | `KEYSTORE_BASE64` | for releases | your signing keystore, `base64 -w0 my.jks` |
   | `SIGNING_KEY_ALIAS` | with keystore | key alias |
   | `SIGNING_KEY_PASSWORD` | with keystore | key password |
   | `SIGNING_KEY_STORE_PASSWORD` | with keystore | keystore password |
   | `MAPS_V2_API` | no | Google Maps key (maps stay blank without it) |

   Without the signing secrets a temporary key is generated. Such builds work, but a build made
   later cannot be installed over an earlier one, so set a real keystore before you share APKs.
3. Open **Actions → Build MLgramm → Run workflow**, pick `FullArm64Release` and wait. The APK is
   attached to the run as the `MLgramm-apk` artifact. Pushing a tag like `v1.0` also publishes a
   GitHub release.

## Building locally

Same as exteraGram: JDK 17, Android SDK 36/37, NDK 29.0.14206865, Python 3.11, submodules
(`git submodule update --init --recursive --depth=1`), an `API_KEYS` file and a keystore at
`TMessagesProj/config/exteraGram.jks`, then:

```bash
./gradlew :TMessagesProj:assembleFullArm64Release
```

## Known limits

- Push notifications need your own Firebase project: replace `TMessagesProj/google-services.json`
  with the file for `com.mlgramm.messenger`. Until then the app works but without FCM push.
- The launcher icon is still the exteraGram one and must be replaced before you publish
  (the base project's license does not allow its icons in a modified version).

## License

[GNU General Public License v3.0 or later](LICENSE), with the
[additional terms](ADDITIONAL_TERMS.md) of the base project. The source of every build you
distribute has to stay available under the same license.
