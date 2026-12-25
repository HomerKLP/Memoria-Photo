# Shortcuts for the app tests. Run `make` to list them.
# The bench (Python) uses `uv`, not this file.

JAVA_HOME ?= /Applications/Android Studio.app/Contents/jbr/Contents/Home
export JAVA_HOME

ADB := $(HOME)/Library/Android/sdk/platform-tools/adb
# The phone: over USB if plugged in, else over wireless debugging (never the emulator). PHONE='-s <serial>' picks one by hand.
PHONE ?= $(shell $(ADB) devices | awk '$$2 != "device" || /^emulator-/ {next} /_tcp|:/ {w = $$1; next} {u = 1} END {print u || !w ? "-d" : "-s " w}')
APKSIGNER := $(HOME)/Library/Android/sdk/build-tools/36.0.0/apksigner
EMULATOR := $(HOME)/Library/Android/sdk/emulator/emulator
AVD ?= Medium_Phone_API_37.0
SERIAL ?= emulator-5554
DENSITY ?= 480
# The AVD's screen lock, set for the locked folder. After a boot Android keeps app storage shut until it is typed.
PIN ?= 1234
# CI swaps in the coverage report task, which runs the same tests first
TASK ?= :app:connectedStandardDebugAndroidTest
KEYSTORE ?= $(HOME)/keys/memoria-release.jks
# The release key's SHA-256; an APK signed with any other key (the debug key above all) is deleted.
KEY_SHA256 := bc1c500550d9e3bd73e27f44132877189329f88875ace0bd6049a828e792b240
VERSION := $(shell sed -n 's/.*versionName = "\(.*\)"/\1/p' app/build.gradle.kts)
APK := app/build/outputs/apk/standard/release/memoria-$(VERSION).apk

.PHONY: help install wifi jump apk release pull-db push-models push-media test lint mockup screenshots shot-check emulator layout profile behavior perf check

help:
	@echo "make install     build debug (app.memoria.debug, next to release), install on the phone (USB, else Wi-Fi), open it (stops if the build fails)"
	@echo "make wifi        phone missing from adb devices over Wi-Fi: restart the adb server (the pair survives, no re-pairing)"
	@echo "make apk         build release, sign with the release key (asks its password), check the signer; the file to publish"
	@echo "make release     make apk, then install on the phone, compile with the profile, open (for speed checks, keeps the data)"
	@echo "make pull-db     copy the debug app's DB (+ -wal, -shm) to testdata/out/db/; the last copy moves to db/prev-<time>/"
	@echo "make push-models models/*.tflite to the debug app under the names it reads, rw-rw-rw-, dates kept (no download needed)"
	@echo "make push-media  media.tsv and the test photos and videos to the debug app's files/media/ (Dev tools > Check media files)"
	@echo "make jump        open a debug build straight on a screen or tab, no tapping through: make jump S=People [T=library] [Z=months|years|days]"
	@echo "make test        unit tests (pure logic, no device); one class: make test T=DetailsGpsTest"
	@echo "make mockup      docs/design.html as one tall PNG in testdata/out/mockup.png (Brave headless, no device)"
	@echo "make screenshots refresh screenshot baselines (no device)"
	@echo "make lint        Android lint, fails on new warnings beyond app/lint-baseline.xml (no device)"
	@echo "make shot-check  validate screenshots against the baselines (no device)"
	@echo "make emulator    boot $(AVD) and set $(DENSITY) density (360 dp wide)"
	@echo "make layout      every androidTest on a headless emulator (boots it if needed, closes it after); some: make layout T='ViewerTest|MigrationTest'"
	@echo "make profile     regenerate app/src/main/baseline-prof.txt on a running emulator (make emulator first); once per release, before make apk"
	@echo "make behavior    BehaviorTest and PhotoSelectionTest on the JVM (Robolectric, no emulator); BehaviorDeviceTest runs with make layout"
	@echo "make perf        cold start + janky frames per screen on the phone's release build (make release first; keeps the data); one screen: make perf S=viewer"
	@echo "make check       unit + shot-check + lint, no device (the quick gate)"

# No pipes here: a pipe hides gradle's exit code, and a failed build would install the old APK.
# The app starts with the launcher intent, like the icon: a task made by a plain `am start -n` is not the icon's task,
# so a tap on the icon later opens a second MainActivity on the grid instead of returning to the open screen.
install:
	./gradlew :app:assembleStandardDebug
	$(ADB) $(PHONE) install -r app/build/outputs/apk/standard/debug/app-standard-debug.apk
	$(ADB) $(PHONE) shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n app.memoria.debug/app.memoria.MainActivity

# The phone gone from `adb devices` over Wi-Fi: a stale adb server loses mDNS discovery, so the pair looks lost.
# A restart finds it again; the pair survives. Android Studio shares the server and starts a new one on its next command.
wifi:
	$(ADB) kill-server
	$(ADB) start-server </dev/null >/dev/null 2>&1
	@for i in $$(seq 15); do $(ADB) devices | awk '$$2=="device"' | grep -q . && break; sleep 1; done
	@$(ADB) devices
	@# The phone forgot this Mac's key: only a new pair helps. Only the last server's log lines count.
	@if ! $(ADB) devices | awk '$$2=="device" && !/^emulator-/' | grep -q . \
		&& awk '/adb starting/ {r = 0} /CERTIFICATE_UNKNOWN/ {r = 1} END {exit !r}' "$${TMPDIR:-/tmp}/adb.$$(id -u).log" 2>/dev/null; then \
		echo "The phone refuses this Mac's key, pair again: Wireless debugging > Pair device with pairing code, then adb pair <ip:port> <code>"; exit 1; fi

# Debug builds only. CLEAR_TOP|SINGLE_TOP, so a running app gets it in onNewIntent instead of a second activity.
# Screens: settings, dev, licenses, skip, hidden, people, albums, places, categories, favorites, videos, search, trash.
jump:
	$(ADB) $(PHONE) shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n app.memoria.debug/app.memoria.MainActivity -f 0x24000000 $(if $(S),--es screen $(S)) $(if $(T),--es tab $(T)) $(if $(Z),--es zoom $(Z))

apk:
	./gradlew :app:assembleStandardRelease
	rm -f $(APK)
	PATH="$(JAVA_HOME)/bin:$$PATH" $(APKSIGNER) sign --ks $(KEYSTORE) --out $(APK) app/build/outputs/apk/standard/release/app-standard-release-unsigned.apk
	PATH="$(JAVA_HOME)/bin:$$PATH" $(APKSIGNER) verify --print-certs $(APK) | grep -qi 'SHA-256 digest: $(KEY_SHA256)' \
		|| { rm -f $(APK); echo "Not signed with the release key, APK deleted"; exit 1; }
	cp app/build/outputs/mapping/standardRelease/mapping.txt $(dir $(APK))memoria-$(VERSION)-mapping.txt
	@echo "Signed with the release key: $(APK)"
	@echo "R8 mapping: $(dir $(APK))memoria-$(VERSION)-mapping.txt"

release: apk
	$(ADB) $(PHONE) install -r $(APK)
	# A fresh install runs uncompiled, every frame ~2x slower, until Android compiles it overnight; compile it now with the profile.
	$(ADB) $(PHONE) shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n app.memoria/.MainActivity
	$(ADB) $(PHONE) shell am broadcast -a androidx.profileinstaller.action.INSTALL_PROFILE -n app.memoria/androidx.profileinstaller.ProfileInstallReceiver
	$(ADB) $(PHONE) shell cmd package compile -f -m speed-profile app.memoria
	$(ADB) $(PHONE) shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n app.memoria/.MainActivity

# run-as only works on a debug build; checked first so a failed read never overwrites the local copy.
# The last copy moves to db/prev-<time>/ first: pulling a wiped phone must not replace the only backup.
pull-db:
	$(ADB) $(PHONE) shell run-as app.memoria.debug true
	mkdir -p testdata/out/db
	if [ -f testdata/out/db/memoria.db ]; then d=testdata/out/db/prev-$$(date +%Y%m%d-%H%M%S); mkdir $$d && mv testdata/out/db/memoria.db* $$d/; fi
	for f in memoria.db memoria.db-wal memoria.db-shm; do $(ADB) $(PHONE) exec-out run-as app.memoria.debug cat databases/$$f > testdata/out/db/$$f || exit 1; done

test:
	./gradlew :app:testStandardDebugUnitTest $(if $(T),--tests '$(T)')

screenshots:
	./gradlew :app:updateStandardDebugScreenshotTest

# The whole mockup as one PNG (testdata/out/mockup.png); look at it before and after a design change.
mockup:
	@mkdir -p testdata/out
	node bench/mockup.mjs docs/design.html testdata/out/mockup.png

lint:
	./gradlew :app:lintStandardDebug

shot-check:
	./gradlew :app:validateStandardDebugScreenshotTest

emulator:
	$(EMULATOR) -avd $(AVD) -no-snapshot-save -no-audio -no-boot-anim -gpu swiftshader_indirect &
	$(ADB) -s $(SERIAL) wait-for-device
	@echo "waiting for boot..."
	@until [ "$$($(ADB) -s $(SERIAL) shell getprop sys.boot_completed | tr -d '\r')" = "1" ]; do sleep 2; done
	$(ADB) -s $(SERIAL) shell wm density $(DENSITY)
	@echo "ready: $(SERIAL) at $(DENSITY) density"

# Headless emulator: boots it if needed, closes it after (even on Ctrl-C). One run per emulator, a second waits: the AVD keeps one result XML.
# T is a regex on "Class#method"; UI_FILTER adds runner arguments (CI splits the run over 4 emulators).
# 0 tests, or a `testRunFailed`, fails the run: Gradle says BUILD SUCCESSFUL when the emulator dies under it.
# Only result XMLs newer than the lock dir count: its mtime is the start of this run.
LAYOUT_LOCK := /tmp/memoria-layout-$(SERIAL).lock
EADB := $(ADB) -s $(SERIAL)
layout:
	@[ ! -d $(LAYOUT_LOCK) ] || echo "make layout: $(SERIAL) is busy, waiting for $(LAYOUT_LOCK)"; \
	until mkdir $(LAYOUT_LOCK) 2>/dev/null; do sleep 5; done; \
	trap '[ -z "$$up" ] || { $(EADB) emu kill; while $(EADB) get-state; do sleep 1; done; } >/dev/null 2>&1; rmdir $(LAYOUT_LOCK)' EXIT; \
	if ! $(EADB) get-state >/dev/null 2>&1; then \
		up=1; echo "booting $(AVD) headless..."; \
		$(EMULATOR) -avd $(AVD) -no-window -no-snapshot-save -no-audio -no-boot-anim -gpu swiftshader_indirect >/dev/null 2>&1 & \
	fi; \
	$(EADB) wait-for-device; \
	until [ "$$($(EADB) shell getprop sys.boot_completed | tr -d '\r')" = 1 ]; do sleep 2; done; \
	$(EADB) shell 'wm density $(DENSITY); for i in 1 2 3; do dumpsys window | grep -q isKeyguardShowing=false && break; input keyevent 224; wm dismiss-keyguard; sleep 2; dumpsys window | grep -q isKeyguardShowing=true && { input text $(PIN); input keyevent 66; }; sleep 3; done'; \
	ANDROID_SERIAL=$(SERIAL) ./gradlew $(TASK) $(UI_FILTER) $(if $(T),'-Pandroid.testInstrumentationRunnerArguments.tests_regex=.*($(T)).*') || exit $$?; \
	r() { find app/build/outputs/androidTest-results/connected -name 'TEST-*.xml' -newer $(LAYOUT_LOCK) -exec grep -l "$$1" {} + | grep -q .; }; \
	r '<testsuite [^>]*tests="[1-9]' || { echo "make layout: no test ran (the emulator died, or T matches nothing)"; exit 1; }; \
	! r 'name="testRunFailed"' || { echo "make layout: the run did not finish (INSTRUMENTATION_FAILED or a crash)"; exit 1; }

# Emulator only: the run uninstalls app.memoria, which on the phone deletes its data. It takes the lock of make layout.
profile:
	@case "$(SERIAL)" in emulator-*) ;; *) echo "make profile: $(SERIAL) is not an emulator"; exit 1;; esac
	@$(EADB) get-state >/dev/null 2>&1 || { echo "make profile: $(SERIAL) is not running, start it with make emulator"; exit 1; }
	@mkdir $(LAYOUT_LOCK) 2>/dev/null || { echo "make profile: $(SERIAL) is busy ($(LAYOUT_LOCK))"; exit 1; }; \
	trap 'rmdir $(LAYOUT_LOCK)' EXIT; \
	ANDROID_SERIAL=$(SERIAL) ./gradlew :app:generateStandardReleaseBaselineProfile \
		&& cp app/src/standardRelease/generated/baselineProfiles/baseline-prof.txt app/src/main/baseline-prof.txt

# The behavior tests that need no device run on the JVM; `make test` runs them too.
behavior:
	./gradlew :app:testStandardDebugUnitTest --tests 'app.memoria.BehaviorTest' --tests 'app.memoria.PhotoSelectionTest'

# Taps and dumpsys on the installed app, so its data stays (a Gradle device run uninstalls the app).
perf:
	uv run bench/perf.py $(if $(filter -s,$(PHONE)),--serial $(word 2,$(PHONE))) $(if $(S),--screen $(S))

check: test shot-check lint

# bench file:app name (Models.kt). adb makes them shell's, so the app reads them only as rw-rw-rw- (bugs.md, "Memoria Debug never auto-indexed").
MODEL_NAMES := yolov5m_raw_fp16:detector_raw adaface_ir_101_fp16:recognizer ediffiqa_t_fp16:quality siglip2_b16_fp16:tagger yolo26_m_fp16:objects noodle_s_fp16:pets
push-models:
	@for m in $(MODEL_NAMES); do \
		$(ADB) $(PHONE) push -a models/$${m%%:*}.tflite /sdcard/Android/data/app.memoria.debug/files/models/$${m##*:}.tflite || exit 1; \
		$(ADB) $(PHONE) shell chmod 666 /sdcard/Android/data/app.memoria.debug/files/models/$${m##*:}.tflite || exit 1; \
	done

# The table and every test photo and video, for Dev tools > Check media files (files/media/).
MEDIA := /sdcard/Android/data/app.memoria.debug/files/media
ASSETS := app/src/androidTest/assets
push-media:
	$(ADB) $(PHONE) shell mkdir -p $(MEDIA)/fixtures $(MEDIA)/videos
	$(ADB) $(PHONE) push -a $(ASSETS)/media.tsv $(MEDIA)/media.tsv
	$(ADB) $(PHONE) push -a $(ASSETS)/fixtures/. $(MEDIA)/fixtures
	$(ADB) $(PHONE) push -a $(ASSETS)/videos/. $(MEDIA)/videos
	$(ADB) $(PHONE) shell chmod -R ugo+rwX $(MEDIA)
