# Photo tagger

One CLIP-style model gives each photo a vector. Tags (pet, document, beach...) and later free-text search compare that vector with text vectors. It replaces the Phase 3 classifier and covers the Phase 10 labels.

## Candidates (2026-10-25)
Immich uses SigLIP2 for smart search; Ente and Queryable use CLIP-style models on the phone.

| Model | Vision | Text | Input | License | Languages |
|---|---|---|---|---|---|
| SigLIP2 B/16 (Google) | 93 M, 177 MB fp16 | 282 M | 224 | Apache-2.0 | many, Russian too |
| PE-Core B/16 (Meta) | 94 M, 179 MB | 354 M | 224 | Apache-2.0 | English |
| PE-Core S/16-384 (Meta) | 24 M, 45 MB | 63 M | 384 | Apache-2.0 | English |
| MobileCLIP2-S2 (Apple) | 36 M, 68 MB | 63 M | 256 | research only, can't ship | English |

Most of SigLIP2's text size is its 256k-word vocabulary. Fixed tags need no text model on the phone (their vectors ship as a file); free-text search does.

## Bench
`uv run bench/tags.py embed | sheets | label | score` (see its docstring). 3441 Takeout photos, 17 tags. Labels: a random 320 photos checked for every tag, plus every model's top 20 per tag (English) and top 10 (Russian) checked for that tag, ~1000 checks. Labeled by Claude from contact sheets; spot-check `testdata/out/tags.html`.

P@20 = share of right photos in the first 20 results. R-precision = share of all known right photos found in the first N, N = how many there are.

| tag | right photos | SigLIP2 B/16 | PE-Core B/16 | PE-Core S/16 | MobileCLIP2-S2 |
|---|---|---|---|---|---|
| pet | 75 | 1.00 / 0.57 | 0.80 / 0.45 | 0.95 / 0.53 | 1.00 / 0.53 |
| document | 58 | 1.00 / 0.57 | 0.95 / 0.60 | 0.95 / 0.66 | 0.95 / 0.64 |
| receipt | 5 | 0.20 / 0.60 | 0.25 / 0.80 | 0.25 / 0.80 | 0.25 / 0.40 |
| screenshot | 97 | 1.00 / 0.56 | 1.00 / 0.55 | 1.00 / 0.59 | 1.00 / 0.53 |
| meme | 67 | 1.00 / 0.58 | 1.00 / 0.69 | 0.95 / 0.61 | 1.00 / 0.60 |
| selfie | 78 | 0.85 / 0.41 | 0.90 / 0.44 | 0.80 / 0.45 | 0.75 / 0.42 |
| group | 47 | 1.00 / 0.74 | 0.95 / 0.68 | 1.00 / 0.79 | 1.00 / 0.68 |
| food | 45 | 1.00 / 0.73 | 1.00 / 0.67 | 0.95 / 0.71 | 1.00 / 0.71 |
| beach | 25 | 0.95 / 0.88 | 0.90 / 0.88 | 0.95 / 0.92 | 0.95 / 0.92 |
| mountains | 34 | 0.85 / 0.68 | 0.70 / 0.56 | 0.80 / 0.65 | 0.80 / 0.68 |
| snow | 33 | 0.95 / 0.79 | 0.95 / 0.79 | 0.85 / 0.73 | 0.95 / 0.79 |
| sunset | 32 | 1.00 / 0.91 | 1.00 / 0.88 | 1.00 / 0.88 | 1.00 / 0.84 |
| night | 55 | 1.00 / 0.65 | 1.00 / 0.58 | 1.00 / 0.64 | 1.00 / 0.62 |
| car | 36 | 0.95 / 0.72 | 1.00 / 0.75 | 1.00 / 0.81 | 1.00 / 0.83 |
| gym | 21 | 1.00 / 0.95 | 0.90 / 0.90 | 0.95 / 0.90 | 1.00 / 1.00 |
| child | 18 | 0.60 / 0.61 | 0.55 / 0.56 | 0.65 / 0.61 | 0.60 / 0.61 |
| flowers | 30 | 0.95 / 0.87 | 0.95 / 0.83 | 0.95 / 0.87 | 0.95 / 0.90 |
| **mean, English** | | **0.90 / 0.70** | 0.87 / 0.68 | 0.88 / 0.71 | 0.89 / 0.69 |
| mean, Russian (P@10) | | **0.75** | 0.10 | 0.09 | 0.39 |

Speed on the Mac CPU, 4 threads, one photo: SigLIP2 53 ms, PE-Core B 65 ms, PE-Core S 86 ms (384 px input), MobileCLIP2 314 ms (not reparameterized). The phone NPU will differ; not measured yet.

## Findings
- In English all four are within noise: first-screen results are 87-90% right. The tags differ more than the models.
- Weak tags: receipt (only 5 in the library, P@20 can't pass 0.25), child (~0.6: passport photos and memes rank high), selfie (0.75-0.90).
- Only SigLIP2 works with Russian words (0.75 vs 0.10 for PE). This matters only for free-text search; fixed tags use English prompts whatever the UI language.
- PE-Core S/16 matches the big models with a quarter of the vision size (45 MB vs 177 MB).
- A model change later means a new tag vector for every photo (one index pass, faces untouched).

## Pick (2026-10-26)
SigLIP2 B/16, for Russian free-text search later. Its text side is 282 M params (~565 MB fp16), 196 M of them the 256k-word vocabulary table; that table can live outside the model, and be cut to the words we need, when search is built.

## Conversion (2026-10-26)
`uv run bench/tags.py onnx`, then `uv run bench/tflite.py --models siglip2_b16` -> `models/siglip2_b16_fp16.tflite`, 175 MB (vision side only). The export swaps in rewritten timm parts that give the same result (checked on export); each is there for one runtime:
- In: RGB `(1, 3, 224, 224)`, the whole photo squashed to 224x224 (no crop), bicubic, `v / 127.5 - 1`. Out: the 768 vector, not normalized (normalize in Kotlin).
- Linear layers export with a 2-D input, so they become `Gemm` and then `FULLY_CONNECTED`. A 3-D `MatMul` becomes `BATCH_MATMUL`, which the quantizer's fp16 cast skips (the file stayed 351 MB).
- Opset 20, so GELU is LiteRT's own `GELU` op, not an erf approximation of 7 ops.
- LayerNorm runs on x / 32 (eps / 32²), which gives the same result. The NPU computes in fp16, and from block 10 on (x - mean)² reaches ~470,000 (|x| ~700), past fp16's 65,504. Without it the NPU vectors were wrong (similarity to CPU ~0.6-0.7). timm has its own `LayerNorm` class, so the export patches that one.
- Attention splits q, k, v into three 4-D tensors: timm reshapes to 5-D, which the GPU refuses.
- The pooling head's query is a learned constant, and the GPU's matmul refuses a constant on the left. It is folded into the key weights, so the scores are one 768 -> 12 linear layer, then softmax and a matmul of two live tensors.
- Ops: FULLY_CONNECTED, BATCH_MATMUL (attention), GELU, SOFTMAX, layer norm as MEAN/SUB/MUL/SQRT/DIV, RESHAPE, TRANSPOSE, SLICE, GATHER, one CONV_2D. At most 4-D.
- Check: similarity to fp32 ONNX 1.00000 on 40 photos; to the original PyTorch model on all 3441 photos min 0.99998. Every tag scores the same as PyTorch (`siglip2_b16_fp16` in `tags.py score`), and the top 20 of all 65 prompts are the same photos.

## Phone (2026-10-26, test phone, debug build, Dev tools run)
`Tagger.kt`; Dev tools runs it on the test photos when `models/tagger.tflite` is there and writes `tags_<mode>.json`; `uv run bench/tags.py phone testdata/out/tags_npu.json` compares with the bench.

| | NPU | GPU | CPU (4 threads) |
|---|---|---|---|
| model, per photo | 12 ms | 18 ms | 286 ms |
| first load | 6.5 s (NPU build), then ~0.25 s from the cache | 1.4 s | 0.5 s |

- Resize to 224 from the 4096 decode: 13 ms per photo on the NPU run.
- Memory: an NPU run peaks at 1.44 GB PSS with the tagger, 1.11 GB without (+335 MB: the file plus its ~190 MB NPU build). Measured before the attention rewrite.
- Same math: GPU vs CPU on the phone, 113 photos, similarity min 0.9993; NPU vs GPU min 0.9982.
- Against the bench (20 photos it has): 0.957-0.989. That gap is the resize (halving with bilinear vs the bench's bicubic); the Mac gives the same with the app's steps.
- The NPU cache is per model name and rebuilds when the file changes (the fixed file rebuilt in 6 s).

## Resize (2026-10-26)
`siglip2_b16_app` in `tags.py` runs the .tflite on the app's input, copied step by step:
- The indexer's `loadPhoto(source, 640)`, as ImageDecoder does it: libjpeg scales by 1/2, 1/4 or 1/8, Skia keeps every k-th pixel (its sample size), then bilinear to 640. WebP scales itself.
- `Tagger.input`: halve while a side is 448+, then bilinear to 224, 8 bits after each step.

The copy matches the phone: at the Dev tools 4096 decode, 20 photos, Mac vs phone NPU min 0.9967, GPU and CPU 0.9975. The 640 decode is checked under Index.

| input | P@20 / R-precision, English | Russian |
|---|---|---|
| bicubic from a 1024 decode (`siglip2_b16_fp16`) | 0.90 / 0.70 | 0.65 / 0.51 |
| the app: 640 decode, halving, bilinear (`siglip2_b16_app`) | 0.90 / 0.70 | 0.63 / 0.50 |
| 640 decode, then bicubic (`siglip2_b16_app_bicubic`) | 0.90 / 0.69 | 0.63 / 0.50 |

- The tags hold. Per tag, P@20 moves by up to 0.10 either way (car 0.95 -> 0.85, selfie 0.85 -> 0.90), which is 1-2 photos.
- The vectors do move: similarity to the bicubic ones median 0.986, min 0.84, 76 photos under 0.95.
- In the 640 decode, ~2400 of the 3441 photos keep every 3rd, 5th or 7th pixel instead of averaging. The tags don't suffer.
- So `Tagger.kt` keeps halving + bilinear; bicubic would buy nothing.
- 37 new top hits labeled for this. Other models' scores moved by up to 0.03 with the new labels.

## Index (2026-10-26)
`IndexWorker` saves one vector per photo in its own table, `photo_vector` (DB 12): `photoId`, `model` (`Tagger.VERSION`), `vector` (768 floats, 3 KB). Faces and people are not touched.
- New photos: the tagger reads the face pass's 640 decode. Skipped photos (screenshots, GIFs, tiny) get one 640 decode. Photos indexed before the tagger get one each, after the new ones.
- Only while `models/tagger.tflite` is there; without it, or if it won't load, a run does faces only. Photos with no vector count as changed, so the old ones get tagged on the next app open.
- An unreadable photo gets an empty vector and isn't tried again. A Rescan keeps the vectors.
- Settings, Face search counts a photo as done once it has its faces and, while the tagger is on, its vector. So a tag pass fills the bar again from the start; its notification says "Tagging photos".

Test phone, debug app, 4383 photos indexed before the tagger: 240 s (55 ms per photo: decode, resize, NPU, save), tagger on the NPU, app at 540-610 MB PSS, no failures.

Emulator, 180 new photos (faces and tagger together, CPU): 235 s, every photo got a vector, the 3 skipped photos (screenshot, GIF) too and they stay `skip`. Against the Mac copy (91 photos): median 0.9988, min 0.979.

Against the Mac (`tags.py phone <memoria.db>` vs `siglip2_b16_app`, 3277 photos found by name): median 0.997, 385 under 0.99, 5 under 0.95 (one at 0.71). Almost all of the 385 take one decode path, libjpeg 1/2 then every 3rd pixel (12 MP camera photos), and have the same file size as the Mac's copy. So the phone's 1/2 JPEG decode differs a little from Pillow's; other guesses (other pixel offsets, averaging, 1/4, full decode) matched worse. The tags don't care: scored with the phone's own vectors on the 3256 photos the bench has, P@20 / R-precision 0.89 / 0.71, as the Mac copy (0.89 / 0.71) and bicubic (0.89 / 0.70).

## Download (2026-10-26)
`tagger.tflite` is the only file in the `models-v2` GitHub pre-release; the face models stay in `models-v1`. Each file in `Models.kt` names its release, with its size and pinned SHA-256 (tagger `bd1a62d0…`). Same flow as the face models: `.part`, hash check, rename.
- Settings, Finding faces: the row is now "Models", 344 MB. A phone with only the face models shows "Not downloaded · 169 of 344 MB" and downloads just the tagger, by itself on Wi-Fi.
- Face search never waits for the tagger (`modelsReady` checks the face files only).
- Emulator, face models already there: the tagger came in ~15 s, passed the hash, and the run started with it on.

## Tags file (2026-10-26)
`uv run bench/tags.py export` writes `app/src/main/assets/tags.json` (118 KB, `model` = `Tagger.VERSION` 1): 14 tags, each with its app name, typing words, its vector (the mean of its English prompts) and a cutoff on the cosine score, plus a 15th entry, `nice` (cutoff -1), which is not a category: it only picks a Place cover (ROADMAP). The cutoff is the lowest score where the app's vectors (`siglip2_b16_app`) still put 90% right photos above it. Unlabeled photos count as wrong, so it errs on the safe side. For it, 3 rounds of `sheets --models siglip2_b16_app --depth 0` labeled ~660 more photos, down to 30 past each tag's known right ones.

| tag | shows (of 3441) | right | found, of the known right |
|---|---|---|---|
| Pets | 177 | 160 | 94% |
| Documents | 111 | 100 | 85% |
| Memes | 100 | 90 | 76% |
| Selfies | 184 | 166 | 85% |
| Group photos | 104 | 94 | 97% |
| Food | 82 | 74 | 86% |
| Beach | 34 | 31 | 97% |
| Mountains | 16 | 15 | 41% |
| Snow | 36 | 33 | 57% |
| Sunsets | 41 | 37 | 84% |
| Night | 92 | 83 | 75% |
| Cars | 16 | 15 | 38% |
| Gym | 24 | 22 | 96% |
| Flowers | 30 | 27 | 84% |

- Weak: mountains and cars, 16 photos each at 90% right, about 40% of the ones there. The user checked both on the test phone (2026-10-27): no wrong photos, kept as they are. At 80% right they would show 32 and 27; snow 55 instead of 36.
- Pets, selfies and groups stop where the labels end, so they could show a few more.
- Left out: screenshot (Search's Screenshots chip opens the album), receipt (5 photos), child (~60% right).

## App (2026-10-26)
`Categories.kt` scores the tags when Library, Search, Categories or a Category opens: every vector of `Tagger.VERSION` in `photo_vector` (empty ones skipped) against each tag, kept above its cutoff. Nothing is stored, so a new `tags.json` shows on the next open; a `tags.json` made for another model shows no categories.
- Test phone, debug build, 4383 photos: read ~50 ms, score ~55 ms; the first open after an install 100 + 177 ms. Later opens show the last data at once, so no cache.
- Library has the Categories row (under Places, See all opens Categories); Search shows categories only as typed hits.

## People check (2026-10-27)
Do memes and documents leak faces into People? Test phone's debug DB, 1819 faces in people:
- On Memes photos: 0. The metadata filter already keeps them out (only camera faces start a person; memes come from messengers and Downloads).
- On Documents photos: 17, 15 of them in named people. A face on an ID is still that person, so dropping them would lose right faces.
- So tags would add nothing to People today.

## Clusters (2026-12-15)
Alike photos show as one tile in the Photos grid (`Clusters.kt`). They reuse the saved vectors, so no new model and no new index run.
- Rule: inside one day, a photo joins the run when its vector is `CLUSTER_ALIKE` (0.9) cosine or more to the photo before it. A photo with no vector (a video, an unread photo) ends the run. The same 0.9 as the twin check of the month covers (`Periods.kt`).
- Best photo: the sharpest face (eDifFIQA, the highest `face.quality` of a person's face), else the oldest. No blur check, no eye model, no aesthetic model.
- Saved in `photo_cluster` (DB v18): a row for every photo with a vector, `clusterId` = the best photo (or the photo itself when alone), `stamp` = `clusterStamp()`. A new `CLUSTER_ALIKE` or `CLUSTER_RULE` changes the stamp, and the next run clusters every day again from the saved vectors, with no new tagging.
- A run clusters only the days with a photo that has no row yet, or with a cluster that lost a photo. "Find faces again" clears the table, so the best photos are picked again.
- Test phone, debug build, 4301 photos with a vector: 1720 in 599 clusters (413 pairs, the biggest 15), so the grid shows 1121 fewer tiles. A rough check on neighbors by photo id, before the app existed, gave 388 alike pairs at 0.9 and 111 at 0.96.
- Not checked: the 0.9 against labeled pairs. The user judges it on the phone. Each photo is compared with the one before it, so a slow change across many photos can join them (a chain).

## Open
- A `tagger.tflite` that won't load makes every app open start a run that tags nothing. The hash check keeps a bad download off the phone; an `adb push` is not checked.
- Videos: same model on a few frames, not benched.

## Cover lines (2026-12-22, built)
Tested on the Mac with the debug app's vectors: 113 months, 2632 real photos. The cutoffs were set on the same photos, so another library may do a little worse.
- Junk lines (`JUNK` in `bench/tags.py`): each is its own `junk` entry in `tags.json` with its own cutoff, since a mean of prompts blurs them. A hit goes to the `notCovers` tier and gets no `nice` score, so Place covers skip it too: a solid color image 0.10, a plain wall 0.11, a photo of a computer screen 0.12, a photo of a TV screen 0.11, a screenshot of a phone screen 0.108, a photo of a document 0.09, a passport or an ID card 0.11, a whiteboard with writing 0.07, a serial number on a device 0.10, a product label 0.085, a photo of a product in a store 0.092, a cardboard box 0.087, a close-up of skin 0.115.
- They drop 258 more real photos, no favorites. 29 of the 258 have a face, mostly faces on a screen or a paper. Wrong ones: a stage with a big screen, a few rooms with a board.
- Theme lines, one theme per photo (the highest z-score), so photos 2 and 3 can differ. Today 73% of real photos have no tag. City: a beautiful city view, an interesting building. Nature: a beautiful landscape, a river or a lake, a park with trees. Friends: a happy moment with friends, a family photo. Portrait: a portrait of a smiling person, a person posing in front of a view. Party: a celebration, fireworks, a concert. Trip: a view from an airplane window, a road trip. One line each: a cute pet, a delicious meal, a person doing sports, a city at night, an orange sky at sunset, a selfie.
- Pick (first idea, not what was built, see the last line): photo 1 by `nice` as today, photos 2 and 3 by the strongest theme not shown yet. Junk covers 24 to 7 (the rest are months with nothing better), junk first covers 10 to 2, months with 3 different themes 64 to 102 of 107. 8 first covers change.
- Bad lines: "a blurry photo" and "a dark photo where nothing is visible" hit fireworks, the moon and city nights; "a blank image" hits group photos; "an accidental photo", "a photo of the ground" and "a photo taken inside a pocket" hit good photos.
- Letting the best theme pick photo 1 too changes 69 first covers, and plates of food win many of them. Still open: dull but not junk first covers.
- Theme check (2026-12-22, 10 random photos per theme, by eye): a strong match (z 2 and up) is mostly right for city, nature, friends, portrait, pet, food, night, sunset and selfie. Party, trip and sport are wrong too often: drop them. A weak match is close to random (a phone as "selfie"), so a photo below z 2 gets no theme. The "64 to 102" above counts weak matches too, so it is too high. With 9 themes and sure matches only: 44% of good photos get a theme, and months with 3 different sure themes go from 21 to 55 of 107.
- On the phone (debug build): all 4528 photos rescored on the first open, category tags unchanged on every one. 9 first covers changed, junk ones 10 to 2, junk among all covers 24 to 7. No Place cover changed. `tags.json` 118 to 220 KB.
- Themes as built (`THEMES` in `bench/tags.py`): pet, food, night, sunset and selfie were tags already, so only city, nature, friends and portrait are new, 9 lines, each its own entry, cutoff at z 2. `pickCovers`: photo 1 as before; photos 2 and 3 take a photo with a subject no cover has yet before one with no subject, but a favorite never waits. The pool is 24 a month, not 12: with 12 it is 31 months, not 42. From the phone's photos, counted on the Mac by the app's rule (videos left out; two months checked on the screen match): months with 3 different subjects 17 to 42 of 107, 58 collages changed, no first cover changed, favorites among the covers 34 before and after. Without the four new themes the subject rule alone had 27% of the good photos to work with, now 45%. `tags.json` 220 to 290 KB.
