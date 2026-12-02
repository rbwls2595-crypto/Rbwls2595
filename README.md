# VANTA FRAME Camera AI v1.8
Android camera with CameraX and MediaPipe vehicle detection, composition guidance, and ARCore geometry mode. Wheel candidates are detected by classical OpenCV ellipse analysis, not a trained wheel-specific model. Front/rear designation needs user input. Camera height is estimated relative to a manually selected tracked ground plane. Real-device validation is pending. APK builds using GitHub Actions on this branch.

Landscape and night modes bypass vehicle detection, with a device gravity-based level and thirds grid. PRO profiles provide scene-luminance based initial ISO, shutter, WB and focus recommendations; ISO/shutter requests use Camera2 interop only when manual sensor capability is available, clamped to reported ranges. WB/focus are guidance only; actual exposure must be checked in photo EXIF. Landscape layout is supported. Debug signing may differ between CI builds; reinstall may be required. Real-device testing remains pending.

Live preview composition HUD: target frames, detected vehicle rectangles, direction arrows, level and landscape horizontal edge candidate with confidence rejection. Wheel target in standard mode is manual; AR wheel detection retained. Overlay is preview-only and not baked into photos. Edge detection is heuristic, not semantic horizon recognition.

Fixed central crosshair and moving recommended aim reticle: align both by pointing the camera in the indicated direction. Vehicle target retains a slightly lower composition; landscape target is inferred from horizontal edge candidates. Green indicates alignment and composition checks, not confirmed vehicle yaw. AR mode includes central reticle; standard wheel mode is manual. Preview-only.

General AI mode uses existing COCO object detector for supported classes; thirds-point composition, overlapping-object preference, reticle interpolation and three consecutive aligned analysis frames. Analysis throttle 180ms objects / 110ms landscapes, actual performance device-dependent. Preview luminance histogram and 2/5 second timer. No claim of per-frame neural inference or new model.


v1.6: EfficientDet-Lite2 float32 bundled at build, GPU delegate attempted first, CPU fallback on initialization/inference failure. GPU request does not certify all ops accelerated; no NPU-specific delegate. RAW-only DNG toggle checks CameraX supported formats and falls back to JPEG if preview/analysis/RAW stream binding fails. JPEG originals remain intact; optional night NR writes a separate single-frame edge-preserving spatially filtered image (not a neural or multi-frame denoiser). Existing grading resolution cap retained. DNG is ungraded. Device-dependent availability and real-device validation pending.


v1.7: adaptive thirds geometry for general objects and cars: four intersections and safe center/line alternatives, projected subject frame, minimum margins, previous-target hysteresis, geometric alignment score, and existing two reticles. Vehicle bias toward lower line; large vehicles can use center horizontal placement. No semantic gaze/travel-direction inference; score is geometric, not artistic quality. Landscape remains heuristic edge guidance. Tests added; device validation pending.


v1.8: landscape-only 48x48 RGB/luminance scene analyzer: sky/ground color and texture cues, horizon edge, left/right and top/bottom symmetry, paired diagonal edge candidates and quadrant salience; compares five composition styles with manual fallback, hysteresis, dual crosshairs, sensor level, exposure/geometry score and lens suggestions 0.6/1/3/5x constrained by zoom capability. These are heuristic scene cues, not trained semantic segmentation (no guaranteed sky/cloud/mountain/building/road/water labels or light-trail detection). Existing PRO exposure/WB recommendations retained. Added synthetic tests; Android build and device testing pending.


## v1.9 – Semantic landscape
Pretrained MaskFormer ResNet-50 COCO-Stuff (171 labels) from https://huggingface.co/onnx-community/maskformer-resnet50-coco-stuff. FP32 model downloaded and SHA-256 verified at build; inference is local. Sky (145), clouds (94), mountains (123/115), buildings (84/116/139/146), water (136/143/166) are independently segmented; pixel areas and geometry drive the existing guide. Model input is resized to 320×320 for latency, so small structures may be missed. NNAPI is requested where supported; CPU fallback is available. Area numbers are estimates, not confidence or accuracy. Existing edge guide remains a labeled fallback. APK/model runtime and real-device performance must be tested separately. Model origin: https://huggingface.co/facebook/maskformer-resnet50-coco-stuff (respect upstream model license).

## v2.0 – Precision and diagnostics
Building-only gradient Hough voting estimates supported near-vertical lines and angular spread. Water reflection requires a consistent semantic shoreline and mirrored horizontal-gradient correlation with texture and coverage checks. Scores are heuristic evidence, not real-world accuracy. The semantic model and its 320px input are unchanged. ONNX profiling records provider node events for five runs; NNAPI CPU device disabled, ORT CPU graph fallback still possible; NNAPI event does not identify a specific GPU/NPU. Rolling 60-sample analysis P50/P95 and model latency, thermal status, adaptive duty cycle and severe-thermal semantic pause; logcat tag VantaAI. Model errors retry after 30 seconds. Device testing: shoot annotated scenes (building, lake, no-reflection, low light), compare segmentation per-class IoU and geometry errors, log 15 minutes of latency and thermal status, check NNAPI/CPU provider counts. No device validation claimed.


## v2.3 experimental temporal night video
- Motion-gated two-frame GPU temporal filter with half-resolution raw history. Disabled at moderate thermal status or on history error. No neural video denoising or optical flow.
- Tap video status for MP4 diagnostics: encoded dimensions, timestamp-derived mean FPS and 30fps ratio, long intervals, peak Android thermal severity, GPU renderer. GL submission time is CPU-side, not GPU execution time.
- Galaxy S26 Ultra verification required: 1/10/30-minute clips with correction on/off; stationary and moving cars, headlights, reflections; compare frame timing, noise, ghosting and thermal status.


## v2.4 adaptive real-time video
Default UHD 30fps request, correction ON, AUTO ON. GPU samples 32x18 raw frames about every 350ms (slower under load); brightness, shadows, highlights, color cast and inter-sample motion drive bounded controls with per-frame exponential smoothing. This is statistics-based adaptation, not neural scene recognition; labels describe lighting only. AUTO OFF restores v2.3 manual settings. Temporal strength is reduced by global motion plus existing per-pixel gate. FPS and thermal severity select processing budgets; budget 1 disables temporal history and budget 2 uses a cheaper spatial shader. Severe thermal stop and quality binding fallback preserved. Sampling errors fall back to manual settings. Actual 4K frame rate, GPU stalls, color quality and thermal behavior still require device tests.


## v2.4.3 video stabilization
CameraX device video stabilization (EIS request) defaults ON, persisted per activity; a visible toggle rebinds only when not recording. For each supported resolution, attempt stabilization first and then retry without it on synchronous bind failure, before lowering resolution. Retains UHD/30fps request and Media3 effect. UI and recording diagnostics distinguish a stabilization request from confirmed physical performance. No custom gyro fusion, horizon lock, or forced OIS/EIS combination. Device and low-light testing pending; stabilization may narrow field of view.


## v2.4.4 – 30fps priority
Both preview and recorder request 30–30 fps. Adaptive GPU budget steps down on sustained measured processing throughput below 28.5 fps and aggressively below 25 fps, and recovers after ten good one-second windows at >=29.5 fps. Highest budget skips spatial and temporal filtering, retains basic tone and color correction and samples less often. Existing thermal stop, EIS and resolution fallback preserved. MP4 diagnostic adds fraction of adjacent timestamps within 30–37ms. These are requests and measured processing/timestamp proxies, not guaranteed sensor or recorded 30fps; actual device validation required.


## v2.4.5 – long recording / clear night
30–30 fps requests remain for preview and video; actual capture cadence is not guaranteed. Start with GPU budget 1, reduce load below 29fps, restore only after 20 stable windows. Lower shadow lift, NR, temporal blending (default OFF); restrained luminance contrast, preserve color. Dim recording window to <=35% of brightness scale, restore after recording. Moderate thermal status uses cheaper processing; severe status pauses effects (GPU pass-through) and warns, with a 60s maximum consecutive severe interval; critical or higher stops and finalizes recording immediately. No OS thermal limit bypass; device may stop earlier. No user sample video provided, so tuning is code-based and needs real device A/B test.


## v2.4.6 – night road highlight protection
Based on a user-provided 35.9s night driving sample (3840x2160, ~29.94 fps, visible highlight bloom/clipping and soft detail; capture app version and glass/optics not verified). Add configurable camera exposure compensation, default −0.33 EV, rounded to the device's reported EV step and clamped to supported range; UI shows actual applied index-derived value, not measured image exposure. Settings persisted and changeable only before recording. Does not recover already-clipped highlights, fix windshield glare or guarantee focus. Retain v2.4.5 tone, GPU load/thermal management, EIS and 30fps requests. Real-device A/B test required.


## v2.5 Natural Night Drive
Explicit 1x logical zoom request at initial binding; observe actual CameraX ZoomState, highlight selected ratios, disable unavailable buttons, verify zoom future and retain successful requested ratio on rebind. Camera2 capture metadata reports active physical camera ID (when exposed), focal length and AF state; requests continuous video AF when supported. Physical lens selection remains controlled by the OEM; EIS can crop the field of view. Original mode removes the Media3 effect entirely and rebinds before recording; it still uses the device ISP and chosen EV/EIS. Natural AI mode starts with brightness .20, NR .12, highlights .65, detail .25; tighter adaptive ranges. Diagnostics show actual encoded MIME type; CameraX 1.5.0 has no public setVideoMimeType, so forcing HEVC is deferred. Retain 4K/30 request and thermal safety. Samsung sample could not be decoded during review; device A/B testing needed.


## v2.6 Long Drive
Default power profile LONG DRIVE; BALANCED and HIGH QUALITY selectable before recording. Thermal headroom forecast 30 seconds ahead, polled no faster than every 10 seconds with unsupported/NaN fallback to Android thermal status. Forecast is normalized relative to severe throttling, not temperature. LONG DRIVE requests a 720p preview via ResolutionSelector (actual stream may differ), retains UHD/30 video request and fallback, minimum GPU budget 2, 2.5–5s analysis, optional history limited to HIGH QUALITY. Recording brightness capped at 25% in LONG DRIVE; manual 10% dim toggle and restore on finalize. Battery sensor temperature and forecast/state history shown in diagnostics; not SoC temperature. Existing severe 60s and critical immediate stop unchanged. No arbitrary recording duration cap. Original mode continues bypassing GPU effect. No claims of validated thermal reduction or 60-minute recording; hardware validation required.


## v2.7 Night Clean
Camera2 FAST noise reduction requested when advertised; reported ISO/NR mode displayed. ISO-adaptive bounded noise factor in AUTO only; separate luma/chroma blending and edge gating even in low-cost filter, profile/thermal restrictions preserved. Manual Night Clean preset 15/25/70/15; LONG DRIVE remains capped. Optional post-recording editor uses Media3 Transformer, a 9-tap spatial edge-aware luma/chroma filter with adjustable strength and restrained sharpening. Original source unchanged; exports a separate MP4 with original audio retained where supported, no forced fps or resize. Export foreground-only, cancels at severe thermal status or user cancellation; copies successful export to MediaStore. Classical GPU filtering, not trained AI, no temporal optical-flow compensation. Device codec compatibility, quality and long exports not yet tested. Uploaded 4595.mp4 was not decodable in review environment.


## v2.8 Stable Drive
- Stability: GPU effect errors now trigger an automatic camera rebind; a second failure switches to Original mode (no app GPU effect) instead of leaving recording disabled. A recording interrupted by an effect error is finalized first, then recovered.
- Stability: recording refuses to start with less than 1.5 GB free storage. Idle screen shows free space and an estimated remaining recording time (rough bitrate estimate, not a guarantee).
- Usability: Back during recording no longer stops immediately; a second Back within 2 s saves and stops. REC timer (h:mm:ss) is larger and blinks red. Correction/thermal/lens diagnostics are collapsible ("상세 정보"), state persisted.
- Quality: HIGH QUALITY profile requests Camera2 HIGH_QUALITY noise reduction and edge modes when advertised (FAST fallback) and a higher target bitrate (UHD 64 / FHD 24 / HD 12 Mbps; encoder may clamp). BALANCED and LONG DRIVE keep FAST modes and default bitrate. Real-device frame-rate check needed with HQ modes.
- Thermal: photo-mode object detection interval adapts to thermal status (180 / 260 / 450 / 1500 ms) using a cached thermal listener instead of per-frame system calls.
- Post-recording noise cleaner keeps the screen on during export (screen timeout previously aborted long exports) and shows progress percent.
- Not compiled in the review environment (no Android SDK); built and verified by GitHub Actions only. Device validation pending.
