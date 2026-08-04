# Focused Comparison Workspace Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 重构现有 Android 对比工作区，使播放、暂停检查、性能观察和证据导出围绕超分/补帧视频的同框观察工作，并移除不符合定位的整段分析与历史导出。

**Architecture:** 保留 Media3 `PlaybackCoordinator`、现有单帧分析器和本地会话编码；从 `MainActivity`/`CompareScreen` 抽出纯 Kotlin 的播放拖动状态、性能窗口和检查状态规则。Compose 页面只组合状态和事件，播放器只在拖动结束时 seek。

**Tech Stack:** Kotlin 17、Jetpack Compose Material 3、Media3 ExoPlayer、Kotlin Coroutines、JUnit。

---

### Task 1: Establish focused state contracts

**Files:**
- Create: `app/src/main/java/com/example/videocompare/playback/PlaybackSessionState.kt`
- Create: `app/src/main/java/com/example/videocompare/feature/compare/InspectionSessionState.kt`
- Create: `app/src/main/java/com/example/videocompare/playback/PerformanceSessionState.kt`
- Test: `app/src/test/java/com/example/videocompare/playback/PlaybackSessionStateTest.kt`
- Test: `app/src/test/java/com/example/videocompare/feature/compare/InspectionSessionStateTest.kt`
- Test: `app/src/test/java/com/example/videocompare/playback/PerformanceSessionStateTest.kt`

- [ ] **Step 1: Write failing playback state tests**

```kotlin
@Test fun pausedSeekStaysPaused() {
    val state = PlaybackSessionState(isPlaying = false, positionMs = 100L)
    val seeking = state.beginSeek()
    val finished = seeking.updateSeek(900L).commitSeek()
    assertFalse(finished.isPlaying)
    assertEquals(900L, finished.positionMs)
}

@Test fun playingSeekStaysPlaying() {
    val finished = PlaybackSessionState(true, 100L).beginSeek().updateSeek(900L).commitSeek()
    assertTrue(finished.isPlaying)
}
```

- [ ] **Step 2: Run the focused tests and verify they fail**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*PlaybackSessionStateTest' --tests '*InspectionSessionStateTest' --tests '*PerformanceSessionStateTest'`

Expected: compilation/test failure because the focused state contracts do not exist yet.

- [ ] **Step 3: Implement the minimal state contracts**

```kotlin
data class PlaybackSessionState(
    val isPlaying: Boolean,
    val positionMs: Long,
    val seekPositionMs: Long? = null,
) {
    fun beginSeek() = copy(seekPositionMs = positionMs)
    fun updateSeek(positionMs: Long) = copy(seekPositionMs = positionMs)
    fun commitSeek() = copy(positionMs = seekPositionMs ?: positionMs, seekPositionMs = null)
    fun cancelSeek() = copy(seekPositionMs = null)
}
```

`InspectionSessionState` stores `analysisTargetSource`, `roi`, `mode`, `alignmentMode`, and `advancedMetricsExpanded`. `PerformanceSessionState` stores per-source counters and exposes a reset operation without persisting counters.

- [ ] **Step 4: Run focused tests and verify they pass**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*PlaybackSessionStateTest' --tests '*InspectionSessionStateTest' --tests '*PerformanceSessionStateTest'`

Expected: PASS.

### Task 2: Make seek preview a single state machine

**Files:**
- Modify: `app/src/main/java/com/example/videocompare/MainActivity.kt`
- Modify: `app/src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt`
- Modify: `app/src/main/java/com/example/videocompare/analysis/SeekPreviewCache.kt`
- Test: `app/src/test/java/com/example/videocompare/analysis/SeekPreviewCacheTest.kt`

- [ ] **Step 1: Add failing latest-request and display-position tests**

```kotlin
@Test fun displayPositionUsesFingerPositionWhileSeeking() {
    val state = PlaybackSessionState(true, 100L).beginSeek().updateSeek(800L)
    assertEquals(800L, state.displayPositionMs)
}

@Test fun cacheKeyUsesHundredMillisecondBuckets() {
    assertEquals(1_200L, SeekPreviewKey.from("r", "c", 1_249L).positionBucketMs)
}
```

- [ ] **Step 2: Run tests and observe the expected failure**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*SeekPreviewCacheTest'`

Expected: failure for the missing display-position contract or request behavior.

- [ ] **Step 3: Implement the single gesture/request path**

Use one `awaitEachGesture` handler in `ProgressTrack`. On down, snapshot `isPlaying`; on move, update only the pure state and send one conflated preview request; on up, call `coordinator.seekTo(target, snapshotIsPlaying)`. Do not call `seekTo` from move events. Render `displayPositionMs` from `seekPositionMs ?: positionMs`, and render preview as a `Box` overlay outside the measured `Surface` content.

- [ ] **Step 4: Run playback regression tests**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*PlaybackCoordinatorTest' --tests '*PlaybackSessionStateTest' --tests '*SeekPreviewCacheTest' --tests '*BufferingIndicatorPolicyTest'`

Expected: PASS, including no spinner while seeking and no playback-state change on paused seek.

### Task 3: Reduce inspection state to REF plus one CMP

**Files:**
- Modify: `app/src/main/java/com/example/videocompare/MainActivity.kt`
- Modify: `app/src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt`
- Modify: `app/src/main/java/com/example/videocompare/feature/compare/FrameInspectionDialog.kt`
- Modify: `app/src/main/java/com/example/videocompare/analysis/FrameQualityAnalysis.kt`
- Test: `app/src/test/java/com/example/videocompare/feature/compare/InspectionModeTest.kt`

- [ ] **Step 1: Write failing inspection-state tests**

```kotlin
@Test fun selectedTargetIsTheOnlyComparisonTarget() {
    val state = InspectionSessionState(referenceSource = "video-0", analysisTargetSource = "video-2")
    assertEquals("video-2", state.analysisTargetSource)
    assertEquals(listOf("video-0", "video-2"), state.sourcesForAnalysis())
}
```

- [ ] **Step 2: Run and verify failure**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*InspectionModeTest'`

Expected: failure because the inspection state contract is not wired.

- [ ] **Step 3: Implement explicit inspection state**

Keep 2x2 playback unchanged, but all frame extraction, ROI, heatmap and advanced metrics use `referenceSource` and `analysisTargetSource` only. Default mode is split. ROI is a normalized `RectF` active only in paused inspection; clear it when leaving inspection.

- [ ] **Step 4: Verify inspection tests**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*InspectionModeTest' --tests '*FrameInspectionComposerTest' --tests '*HeatmapGeneratorTest'`

Expected: PASS.

### Task 4: Implement performance overlay as runtime-only state

**Files:**
- Modify: `app/src/main/java/com/example/videocompare/playback/PlaybackPerformanceTracker.kt`
- Modify: `app/src/main/java/com/example/videocompare/playback/PlaybackTelemetry.kt`
- Modify: `app/src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt`
- Test: `app/src/test/java/com/example/videocompare/playback/PerformanceSessionStateTest.kt`

- [ ] **Step 1: Write failing threshold-window tests**

```kotlin
@Test fun transientDropDoesNotEnterErrorState() { /* one bad sample remains normal */ }
@Test fun sustainedDriftEntersWarningAfterTwoSeconds() { /* warning after window */ }
@Test fun resetClearsRuntimeCounters() { /* reset returns zero counters */ }
```

- [ ] **Step 2: Run and observe failure**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*PerformanceSessionStateTest'`

Expected: failure until rolling-window state is implemented.

- [ ] **Step 3: Implement runtime-only performance state**

Keep `performanceOverlayEnabled` in `ComparisonSession`, but keep frame counters, average FPS, dropped frames, drift window and warning state in memory. Use a 2-second rolling window for color state; require 2 seconds normal to recover. Add a “重置统计” event in the check panel. Render a compact two-line MD3 surface at the bottom of each video card only when enabled.

- [ ] **Step 4: Verify telemetry tests**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*PlaybackTelemetryTest' --tests '*SyncTelemetryTest' --tests '*PerformanceSessionStateTest'`

Expected: PASS.

### Task 5: Narrow exports to observation evidence

**Files:**
- Create: `app/src/main/java/com/example/videocompare/export/ObservationPngComposer.kt`
- Modify: `app/src/main/java/com/example/videocompare/feature/compare/FrameInspectionDialog.kt`
- Modify: `app/src/main/java/com/example/videocompare/MainActivity.kt`
- Modify: `app/src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt`
- Test: `app/src/test/java/com/example/videocompare/export/ObservationPngComposerTest.kt`

- [ ] **Step 1: Write failing composition metadata tests**

```kotlin
@Test fun missingMetricsAreLabeledUncomputed() { /* no stale PSNR/SSIM */ }
@Test fun staleMetricsAreRejectedWhenTimeOrRoiChanges() { /* identity mismatch */ }
```

- [ ] **Step 2: Run and verify failure**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*ObservationPngComposerTest'`

Expected: failure because the observation composition contract does not exist.

- [ ] **Step 3: Implement the minimal composite evidence exporter**

Compose a full-resolution canvas without silent downscaling. Include full REF/CMP, ROI frame and magnified crop when present, mode, timestamp, roles, media metadata, and only matching PSNR/SSIM. Respect the performance-overlay switch when adding performance metadata. Keep reference-frame and difference-frame saves behind a “更多操作” sheet. Remove recent single-frame history and CSV UI/API.

- [ ] **Step 4: Verify export tests**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*ObservationPngComposerTest' --tests '*FrameCaptureTest' --tests '*DifferenceFrameCaptureTest'`

Expected: PASS.

### Task 6: Align session codec with focused scope

**Files:**
- Modify: `app/src/main/java/com/example/videocompare/session/ComparisonSession.kt`
- Modify: `app/src/main/java/com/example/videocompare/session/ComparisonSessionCodec.kt`
- Modify: `app/src/main/java/com/example/videocompare/session/SessionRestorePolicy.kt`
- Test: `app/src/test/java/com/example/videocompare/session/ComparisonSessionCodecTest.kt`

- [ ] **Step 1: Add failing compatibility tests**

```kotlin
@Test fun focusedFieldsRoundTrip() { /* URI, target, ROI, inspection mode, overlay */ }
@Test fun oldSessionWithoutFocusedFieldsUsesDefaults() { /* legacy decode */ }
```

- [ ] **Step 2: Run and observe failure**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*ComparisonSessionCodecTest'`

Expected: failure for missing focused fields.

- [ ] **Step 3: Implement compatible codec fields**

Persist only focused session state: sources, offsets, reference/audio/target, playback speed/step, roles, ROI, inspection mode, alignment, overlay and performance switch. Do not persist runtime counters, preview bitmaps, analysis history, or full-video results. Decode legacy records with explicit defaults.

- [ ] **Step 4: Verify codec tests**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest --tests '*ComparisonSessionCodecTest' --tests '*SessionRestorePolicyTest'`

Expected: PASS.

### Task 7: Remove out-of-scope UI and dead paths

**Files:**
- Modify: `app/src/main/java/com/example/videocompare/MainActivity.kt`
- Modify: `app/src/main/java/com/example/videocompare/feature/compare/CompareScreen.kt`
- Modify: `app/src/main/java/com/example/videocompare/feature/compare/FrameInspectionDialog.kt`
- Delete only if unused after compilation: old full-video analysis, analysis-history/CSV source files

- [ ] **Step 1: Search for removed entry points**

Run: `rg -n "long|video analysis|WorkManager|VMAF|AnalysisHistory|CSV|整段|最近分析" app/src/main`

Expected: identify only intentionally retained generic image/metadata code.

- [ ] **Step 2: Remove UI entry points first**

Remove full-video analysis, history list, single-frame CSV, and any misleading “report” labels from Compose panels. Keep single-frame analyzer, reference-frame capture, difference-frame capture, and observation export.

- [ ] **Step 3: Compile to identify dead code**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:compileDebugKotlin`

Expected: compile failure only for genuinely unused references; remove those references without deleting shared analyzers.

- [ ] **Step 4: Re-run focused suite**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest`

Expected: PASS.

### Task 8: Final verification and device package

**Files:**
- No planned source changes; inspect all modified files.

- [ ] **Step 1: Run full unit suite**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:testDebugUnitTest`

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 2: Compile Kotlin**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon :app:compileDebugKotlin`

Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Build one ARM64 Quick artifact**

Run: `ANDROID_SDK_ROOT=/root/Android ./gradlew --no-daemon -PtargetAbi=arm64-v8a :app:assembleQuick`

Expected: `BUILD SUCCESSFUL` and `app/build/outputs/apk/quick/app-arm64-v8a-quick.apk` exists.

- [ ] **Step 4: Inspect artifact metadata**

Run: `unzip -l app/build/outputs/apk/quick/app-arm64-v8a-quick.apk | rg 'lib/|AndroidManifest.xml'`

Expected: only `lib/arm64-v8a` native libraries and the package manifest.
