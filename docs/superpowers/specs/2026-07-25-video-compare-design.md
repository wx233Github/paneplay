# Video Compare Android App Design

## Goal

Build an Android video-quality comparison tool whose primary workflow is synchronized two-video inspection, with an optional four-video grid, local PSNR/SSIM analysis, saved comparison sessions, and staged report export.

## Product Decisions

- Primary mode: two videos; secondary mode: three or four videos in a grid.
- Android 10 and newer, with the first release optimized for mainstream and high-end phones.
- Sources: local files, Android shares, HTTP/HTTPS, HLS/DASH, SMB, and WebDAV, implemented in stages.
- Each video has an independent millisecond offset from one shared logical timeline.
- The user can select any video as the reference source.
- Audio defaults to the reference source; global mute and manual monitoring-source selection are available.
- Playback supports play, pause, seek, fixed time steps, and a frame-step mode.
- Analysis is local-first. A remote analysis interface is reserved for later use.
- Analysis has strict and automatic alignment modes. Every conversion parameter is stored with the result.
- First metrics are PSNR and SSIM. VMAF is a later implementation behind the same analyzer interface.
- Recent comparison sessions are saved without copying source videos.
- Export progresses from in-app results to PNG/CSV, then HTML/PDF.

## Additional Product Ideas

### Inspection modes

The comparison surface should provide four visual modes, while keeping synchronized playback common to all of them:

1. Side-by-side or stacked split view for general inspection.
2. A/B blink view for detecting temporal or texture differences.
3. Wipe view with a draggable divider for edge and detail comparison.
4. Overlay view with adjustable opacity for alignment checks.

The first release should implement split view and blink view. Wipe, overlay, and a local magnifier can follow after the synchronization model is proven.

### Region of interest

Users should be able to select a crop region for local analysis. Results should identify whether they represent the full frame or a region, including the region coordinates in the report. A fixed set of common regions such as center, subtitle area, and user-defined rectangle can be added later.

### Playback reliability

The app should show per-video readiness, buffering, decoder errors, and actual playback position. It should never present a single global “playing” state when one video is stalled. A drift indicator should show the largest observed deviation from the logical timeline.

### Evidence and reproducibility

Every analysis result should include source URI labels, source metadata, reference source, offsets, logical timestamp, alignment mode, color-space assumptions, pixel format, metric channel, and analyzer version. This prevents a numeric result from being detached from the conditions that produced it.

### Device capability guardrails

Before enabling four-way playback, the app should run a lightweight capability check based on device decoder support and current resolution. If the device cannot sustain the requested layout, the UI should offer fewer active videos or lower preview resolution. Analysis resolution must remain independent from preview resolution.

### Privacy and storage

Source videos remain at their original locations. Persisted URI permissions, cached thumbnails, analysis frames, credentials, and generated reports need separate cleanup controls. Network credentials are stored through Android Keystore and are never included in exported reports.

## Architecture

Use Kotlin, Jetpack Compose, and Material 3 for the UI. Use Media3 ExoPlayer for playback, ViewModel plus StateFlow for screen state, Room for sessions and results, WorkManager for long-running analysis, Storage Access Framework for local content URIs, and Android Keystore for network credentials.

Playback and analysis are separate subsystems:

```text
Compose Material 3 UI
        |
ViewModel and StateFlow
        |
PlaybackCoordinator / AnalysisRepository / SessionRepository
        |
Media3 / MediaCodec or analyzer backend / Room / WorkManager
```

The playback coordinator owns player lifecycle, shared logical time, offsets, drift correction, and audio selection. UI code never calculates positions by reading multiple players independently.

The analyzer exposes frame and video analysis interfaces. PSNR and SSIM are initial implementations; VMAF and remote analysis can be added without changing the screen contract.

## Material 3 UI

Use real `androidx.compose.material3` components and `MaterialTheme`, not a custom imitation. Support light and dark schemes, dynamic color on Android 12+, custom schemes on Android 10 and 11, system font scaling, content descriptions, and 48dp touch targets.

The comparison screen prioritizes continuous video surfaces over nested cards. MD3 surfaces, chips, segmented buttons, bottom sheets, dialogs, and progress indicators are used for controls and metadata.

Responsive layout uses window size classes:

- Compact width: videos stacked vertically.
- Medium and expanded width: videos side by side.
- Four-way mode: 2x2 grid when the available surface is large enough; otherwise the app warns before enabling it.

## Data Model

Persist comparison sessions, source descriptors, offsets, reference and audio source IDs, layout, playback-step settings, analysis requests/results, export records, and last-opened time. Persisted source permissions must be revalidated when a session is opened. Missing or revoked sources produce a recoverable “reselect source” state.

## Analysis Contract

Frame analysis receives reference source, target source, logical timestamp, offsets, alignment mode, optional region of interest, and metric configuration. It returns PSNR, SSIM, difference image metadata, input metadata, alignment parameters, and analyzer version.

Strict mode rejects incompatible dimensions, frame rates, aspect ratios, rotations, or unsupported color formats. Automatic mode performs explicitly recorded conversion and reports the conversion beside the metric.

For the initial implementation, metrics should report their channel and color-space policy. The app should not imply that PSNR or SSIM alone is a complete perceptual quality score.

## Risks and Validation

The first technical spike must verify two hardware-decoded 1080p videos on a real Android device, seek accuracy with independent offsets, frame extraction at a paused timestamp, and color conversion consistency. Four-way playback, network random access, long-running analysis, and VMAF require separate validation before being treated as supported.

## Release Scope

Release 1: local import, Android share import, two-video Media3 playback, logical synchronization, offsets, reference/audio selection, Material 3 adaptive UI, recent sessions, fixed-step navigation, and single-frame PSNR/SSIM.

Release 2: frame stepping, blink/wipe/overlay inspection modes, four-video grid, ROI analysis, full-video background analysis, PNG/CSV export, and HTTP/HTTPS direct URLs.

Release 3: HLS/DASH, SMB/WebDAV, encrypted credential storage, HTML/PDF reports, VMAF evaluation, and optional remote analysis.
