# Radio AZ 2.4 — emulator verification, 2026-10-29

## Environment
Android 14/API 34 Google APIs x86_64, clean dedicated AVD `radio_test_24`, 1280x720 / 160 dpi, software rendering SwiftShader. Not DiLink and not an ARM performance benchmark. Sound output enabled. Bluetooth disabled only in this test AVD because its system Bluetooth service crashed without netsim.

Boot workaround: workspace TMP/TEMP; `-feature -WiFiPacketStream,-ModemSimulator,-Vulkan`. Original AVDs not wiped. AVD storage: `.tmp/radio_test_24.avd`.

## Verified on initial 2.4 APK
- Clean launch: ECO selected, no station starts automatically, UI reports 0.0 MB after idle period.
- Record ECO: log confirms rr_main32.aacp, AudioFlinger shows one active track. After startup prebuffering UI settles around 13.4 MiB/hour audio.
- Android UID BPF counters over 30.063 seconds: RX 577076 -> 705084, TX 28785 -> 35585. Total delta 134808 bytes; approx 16.14 decimal MB/hour RX+TX. Short sample, not a one-hour measurement; excludes startup and data for other stations.
- Pause: RX 1238524 -> 1238524 and TX 56355 -> 56355 over 15 seconds. Quality switches BAL -> ECO on pause did not change these counters either.
- Background Home: one active audio track, MediaSessionService isForeground=true. Returning to UI retains station and playback state.
- Wi-Fi disabled and enabled: network errors and retries observed, then UI returns to playing ECO. No expensive fallback.
- Ten Activity reopen cycles and twelve quick station selections: app PID remained 4803, no app crash entries. This does not prove absence of leaks.
- Pause during retry + reenable Wi-Fi: RX 1889951 -> 1889951, TX 96829 -> 96829; AudioFlinger zero active tracks. No spontaneous resume.
- AudioFlinger mixer counters partial=0 empty=0 at checked snapshots; RadioAZ log contained no audio_underrun. This does not establish subjective absence of distortion.
- Stress graphics: 711 frames, 62 janky (8.72%), p50 17ms / p90 26ms on software-rendered emulator. Not perfectly smooth; cannot extrapolate to BYD GPU.
- PSS around 66 MB during steady playback and 82 MB after stress, RSS around 173/192 MB. No long-term soak performed.

## Issues found
1. Stale retry message remained after pause despite network cancellation succeeding. Fixed by clearing Radio.error on explicit user pause; APK rebuilt and reinstalled for retest.
2. Europa Plus returned HTTP 404 during rapid switching, also reproduced by host probe. A later retry played successfully; follow-up host probes of all 16 ECO URLs returned HTTP 200/audio with 1024 bytes read. This is an intermittent server response, not proof every station is continuously healthy. No insecure TLS bypass and no expensive fallback added.
3. Clock weekday on screen does not match calendar (pre-existing UI defect); not changed in this networking/test task.

Raw evidence and test scripts: `.tmp/emulator-results/` and `.tmp/test_*.py`. Failed early measurement script used `dumpsys netstats --poll` (returns only confirmation), so its net_sum=0 values are invalid and not used. Valid byte results above use mAppUidStatsMap from `dumpsys netstats --full --uid`.

Build after small UI fix: testDebugUnitTest + assembleRelease successful. Final APK at `C:/AI/RadioApp/RadioAZ-v2.4.apk`.

## Final rebuilt APK retest
- Installed successfully over existing test install; saved ECO/Record restored without starting audio.
- Idle RX/TX 2370304/116034 unchanged for 10 seconds.
- Reproduced network failure, pressed explicit media pause, restored Wi-Fi: RX/TX 2472439/120579 unchanged for 20 seconds.
- Both immediate and final UI dumps say «Пауза», no stale retry text. Crash log empty.
