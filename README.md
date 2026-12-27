<div align="center">

<img src="docs/img/icon.png" width="112" alt="Memoria icon">

# Memoria Photo

**The gallery that knows your people, and tells no one.**

Android photo gallery with face recognition that runs fully on your phone.<br>
No cloud. No account. No trackers.

[![Release](https://img.shields.io/github/v/release/HomerKLP/Memoria-Photo)](https://github.com/HomerKLP/Memoria-Photo/releases)
[![Tests](https://github.com/HomerKLP/Memoria-Photo/actions/workflows/tests.yml/badge.svg?branch=dev)](https://github.com/HomerKLP/Memoria-Photo/actions/workflows/tests.yml)
[![License](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
![Android 13+](https://img.shields.io/badge/Android-13%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white)

[Download](#install) · [Features](#features) · [All screens](https://homerklp.github.io/Memoria-Photo/design.html) · [Privacy](#privacy) · [Build](#build-from-source)

<img src="docs/img/library-top.png" width="300" alt="The Library screen, top: people and pets, Help recognize, albums and places">
<img src="docs/img/library-bottom.png" width="300" alt="The Library screen, bottom: places, categories and shortcuts">

</div>

## Why Memoria

- 🧠 **Knows your people:** finds every face and groups it into people, on its own.
- 🔒 **Private by design:** photos and faces never leave the phone.
- ⚡ **Fast on the GPU:** runs on the phone's GPU, then CPU. NPU support is paused (see [Speed](#speed)).
- 💛 **Free and open:** GPL-3.0. No ads, no account, no paid tier.

## Face recognition

> ### 3,000+ faces. 0 in the wrong person.
> Tested on a real phone library: every face the app put into a person was the right one.

- **People, found for you.** Memoria scans your photos in the background and groups faces into people.
- **Strict on purpose.** A person starts only from sharp camera faces seen in 6+ photos, so screenshots and memes never add strangers. Unsure faces wait for you instead of a guess.
- **Help recognize.** The app asks only about faces it is unsure of: Yes, No or Not a face. One answer settles look-alikes too.
- **Name, merge, hide.** Name someone once and every photo follows. Your names and fixes stay when new photos come in.
- **Search by name.** Type a name, see every photo of them.

### How it works

```mermaid
flowchart LR
    A[Photo] --> O[People, cats, dogs<br>YOLO26-M]
    A --> T[Categories<br>SigLIP 2]
    O -->|person box| B[Find faces<br>YOLOv5m-face]
    B --> C[Check quality<br>eDifFIQA-T]
    B --> D[Face vector<br>AdaFace IR101]
    C --> E[People]
    D --> E
    O -->|cat or dog box| P[Pet vector<br>DINOv2-S + Noodle]
    P --> F[Pets]
```

The models were picked on real family photos, not only on paper: 3 face finders and 3 recognizers compared side by side. Details in [docs/face-pipeline.md](docs/face-pipeline.md); the tagger in [docs/tagger.md](docs/tagger.md), the object and pet models in [docs/objects.md](docs/objects.md).

## Features

- **Photos:** a timeline by day, months on a slider, a drag to select many. Pinch out to months and years.
- **Similar photos:** bursts and near copies share one tile, the best shot on top. A tap opens them all.
- **Immersive layout:** pick it in the view menu. No day headings; each month opens with its best photo.
- **Viewer:** zoom, swipe, details (date, place, camera, people and pets). It turns sideways with the phone; the grids stay portrait.
- **Video:** seek bar, double tap ±5 s, hold for 2x. HDR clips play in an HDR window.
- **Motion photos:** a tile icon, and a hold plays the short clip. Separate clip files stay hidden.
- **Open from other apps:** Share or Open with Memoria shows that photo or video, read-only.
- **Albums:** phone folders, new albums, move photos.
- **Places:** photos by town, names found offline.
- **Pets:** cats and dogs, found and grouped like people, with names.
- **Favorites, Videos, Trash:** use the phone's own favorites and trash.
- **Media management (optional):** one Android switch, and Memoria asks before a delete, restore or move.
- **Locked folder:** photos and videos in encrypted storage, behind your fingerprint or PIN.
- **Categories:** pets, documents, food, sunsets and 10 more, sorted on the phone.
- **Search:** people, places, months, categories.
- **Adaptive indexing:** it waits when the phone is warm, pauses when hot, then carries on alone.
- **Dark theme:** a warm brown that is easy on the eyes at night. Follows the phone, or pick Light or Dark in Settings.

See every screen, light and dark, in the [design mockup](https://homerklp.github.io/Memoria-Photo/design.html).

## Supported formats

Memoria plays and shows files with the phone's own decoders, so a codec works where your phone has one. These are tested on an emulator and on a real phone ([`media.tsv`](app/src/androidTest/assets/media.tsv)):

- **Photos:** JPEG, HEIC, AVIF, PNG, WebP, DNG (raw), always the right way up.
- **Videos:** MP4, MOV, MKV, WebM, 3GP with H.264, HEVC (8 and 10-bit), VP9, AV1, H.263; sound in AAC and Opus.
- **A video the phone can't play** shows a card with a button to open it in another player.

Known gap: sound in AC-3, E-AC-3 or DTS (some `.mkv` and camcorder files) plays silent on most phones, with no warning yet.

## Privacy

- All AI runs on the phone. No photo is ever uploaded or analyzed elsewhere.
- No account, no ads, no analytics, no trackers.
- Faces and names stay in a local database. Android's cloud backup is off, so it never reaches your Google account.
- The app never copies your library. It works on the phone's own photos, and keeps small grid thumbnails (about 20 KB each, 1 GB at most) in its cache folder, which Android can clear. Locked photos are the one exception: they move into the app's encrypted folder.
- The internet is used only to download the models once. The GitHub build also checks this repo's releases for app updates (daily, can be turned off); the `foss` build has no updater.

## Speed

| | NPU | GPU | CPU |
|---|---|---|---|
| Face recognition, per photo | ~70 ms | ~85 ms | ~520 ms |
| Whole photo, opening it included | ~130 ms | ~145 ms | ~580 ms |

A library of 10,000 photos takes about **24 minutes** on the GPU (**22 minutes** on the NPU). This full scan runs once, after install. Later, only new photos are scanned, about 130 ms each. The scan adds waits when the phone gets warm, so a hot phone takes longer.

<sub>Measured on a Snapdragon 8 Elite. Your phone may be faster or slower, depending on its chip.</sub>

**The NPU column is an old benchmark.** The app no longer ships Qualcomm's closed NPU libraries. They were 60% of the APK (98 MB, now about 38 MB), and the NPU gave wrong or no results on some phones. The app runs on the GPU, then the CPU, the same way on every chip.

Please test it on your phone and open an issue if something fails. If you want a faster scan later, you may be able to download only your chip's NPU library. The benchmark scripts in [`bench/`](bench) are kept for that.

## Install

1. Download `memoria-<version>.apk` from [Releases](https://github.com/HomerKLP/Memoria-Photo/releases) and open it on your phone.
2. Open the app on Wi-Fi. It downloads the models by itself (about 425 MB, once). On mobile data, tap **Download** in **Settings › Photo scan › Models**.
3. Done. The photo scan starts on its own when the models are ready.

> **Google Play Protect may call Memoria harmful** when you install or update it. The warning is Google's, not caused by the app. Google warns about every app from outside the Play Store whose developer is not registered with Google's developer verification. Memoria is not registered. The app has no SMS, accessibility or notification access, and all its code is in this repo. Tap **Install anyway**. To be sure the file is ours, check its certificate below.

To check the APK is ours, its signing certificate SHA-256 must be:

```
bc1c500550d9e3bd73e27f44132877189329f88875ace0bd6049a828e792b240
```

`apksigner verify --print-certs memoria-<version>.apk` prints it.

## Roadmap

- **Smart search:** type any words, like "the blue bike" or "cake with candles".
- **Video compression** with no visible loss.
- **Google Takeout import:** bring your old Google Photos home.

Full plan in [ROADMAP.md](ROADMAP.md).

## Build from source

You need [Android Studio](https://developer.android.com/studio) (for its JDK and the Android SDK) and a phone with Android 13+ and USB debugging on.

```sh
git clone https://github.com/HomerKLP/Memoria-Photo.git
cd Memoria-Photo
make install                   # macOS: build, install over USB, open the app
./gradlew :app:assembleStandardDebug   # anywhere else, with JAVA_HOME set
```

The debug build installs as "Memoria Debug", next to the release app. `make` alone lists every command.

### Tests

```sh
make check    # unit and screenshot tests, no device, about a minute
make layout   # every emulator test: taps, layout jumps, real photo and video files, about 10 minutes
```

Every push to `dev` runs the quick tests on GitHub. The emulator tests run on demand (Actions > tests > Run workflow), 4 emulators at once, and show how much code the tests cover. The test photos and videos, and what the app must do with each, are listed in [`media.tsv`](app/src/androidTest/assets/media.tsv).

The models are made from the original ONNX files by [`bench/tflite.py`](bench/tflite.py) (needs [uv](https://docs.astral.sh/uv/)). Three ONNX files are made first: the tagger by `bench/tags.py onnx`, the pet model by `bench/pets.py onnx noodle_s`, YOLO26-M by Ultralytics' export (command in [`bench/objects.py`](bench/objects.py)).

## Tech

Kotlin · Jetpack Compose · Material 3 · Room · WorkManager · [LiteRT](https://github.com/google-ai-edge/LiteRT) (GPU, CPU) · Python bench for picking and converting models

## Credits

Memoria stands on great open work:

- [YOLOv5-face](https://github.com/deepcam-cn/yolov5-face) finds faces (GPL-3.0).
- [AdaFace](https://github.com/mk-minchul/AdaFace) tells people apart (MIT).
- [eDifFIQA](https://github.com/LSIbabnikz/DifFIQA) scores face quality (MIT).
- [SigLIP 2](https://github.com/google-research/big_vision) sorts photos into categories (Apache 2.0).
- [YOLO26](https://github.com/ultralytics/ultralytics) finds people, cats and dogs (AGPL-3.0).
- [DINOv2](https://github.com/facebookresearch/dinov2) with [Noodle's pet layer](https://huggingface.co/open-noodle/pet-recognition-small) tells pets apart (Apache 2.0).
- [GeoNames](https://www.geonames.org) gives offline town names (CC BY 4.0).
- [City Icons](https://svgcities.com) by Studio Partdirector gives the landmarks of known cities (CC BY 4.0).
- [Onest](https://github.com/googlefonts/onest) and [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono) fonts (SIL OFL 1.1).

Full list in [THIRD_PARTY.md](THIRD_PARTY.md). The photos in the screenshot are AI-generated.

## License

[GPL-3.0](LICENSE).
