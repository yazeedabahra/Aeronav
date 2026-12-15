# Yvora Neural Core — experimental

C++17 binary neuron and experimental dense multiclass neural network, independent of Android and Fuzzy gesture dispatch. No external ML libraries or network calls.

## Build and test
```sh
cmake -S YvoraNeuralCore -B build-neural
cmake --build build-neural
ctest --test-dir build-neural --output-on-failure
```
Python 3 is optional for the trainer integration test (required to run that test).

## Capture and train
Start the Android engine, enable safe calibration, select a hand, then use Neural training samples. Explicitly choose right swipe (1) or other movement (0), finish and approve the sample. Share CSV and save the text as a file. Export training and test samples from separate recording sessions; include both classes in each, different speeds, hand poses and lighting, and realistic negatives. Keep a final untouched test set for later iterations. The current capture schema lacks subject/session identifiers; exact duplicate detection is not a guarantee of independent evaluation.

CSV header: speed,right_alignment,displacement,openness,label. Features must be finite in [0,1]. Training requires >=10 distinct examples per class, test >=5 per class; these minima are for smoke testing, not deployment evidence.

```sh
build-neural/neuron_trainer train train.csv test.csv model-v1.txt
build-neural/neuron_trainer predict model-v1.txt 0.8 0.95 0.6 0.8
```

The trainer uses 500 epochs, seeded shuffle, SGD learning rate 0.1, and a fixed 0.5 decision threshold. It reports training BCE, test confusion matrix, accuracy, precision, recall and false-positive rate. The versioned text model contains four weights and one bias; it is reloaded and checked before saving to a new path. Prediction output is a sigmoid score, not a calibrated probability. The CLI does not approve a model or inject any gestures.

Synthetic tests are reproducible but not real-world validation. Android APK build and device capture are separate work. Next: physical-device data, independent validation and a read-only shadow-mode runtime bridge with performance measurements before considering dispatch. Do not commit personal datasets or trained user weights to GitHub.

## Phase 4: experimental multilayer network

`Network.h` implements four normalized inputs, a configurable dense tanh hidden layer (2–32 neurons), and softmax output (2–8 classes). The default topology is 4–8–3 (67 trainable parameters). Xavier initialization, stable log-sum-exp cross-entropy, and SGD backpropagation update both layers. `Network::save` and `Network::load` support a distinct, bounded `YVORA_MLP_V1` stream format with round-trip checks in the test.

`network_test` trains the default topology on a three-class XOR-like synthetic task and tests perturbed examples, probability normalization, serialization and invalid input/model rejection. These synthetic class IDs have no gesture meanings. The Android capture and existing CSV trainer are still binary; a versioned multiclass label schema, real independently recorded data, a multiclass trainer, and an Android inference bridge are required before this network can recognize actual gesture classes. Do not load it into gesture dispatch. No phone speed, thermal or accuracy claim is supported by this test.

## Phase 5: local Android adaptive learning (experimental)

The Android implementation ports the 4–8–3 tanh/softmax architecture to pure Kotlin (no JNI). The V2 dataset explicitly labels other movement (0), right swipe (1), left swipe (2), and train/validation split. V1 data and exports are retained separately; the V2 file is not accepted by the V1 C++ binary trainer. Record validation in separate sessions; there is no automatic enforcement of session independence. Exact duplicate vectors are rejected.

In Safe Calibration > Neural training samples, capture and approve examples. Record at least 10 training and 5 separate validation examples per class. Stop the engine, then select Train locally. Training is opt-in on a worker thread, canceled when leaving the activity, and does not use validation data for gradient updates. Each candidate starts fresh and replays all retained training examples, instead of learning only the latest sample. A candidate is saved only if validation accuracy and every class recall reach 80% and none regress versus the prior model on the same validation data. Rejected candidates leave the existing model untouched. This is a development gate, not a guarantee against forgetting or evidence of real-world accuracy. The same validation set is used for model selection; an untouched test set is still required before deployment.

V2 samples (500 max) and the versioned Kotlin model are stored locally with AtomicFile in noBackupFilesDir. The user can explicitly export sample CSV or delete the samples and model. No camera images, network calls, or neural gesture dispatch. Kotlin model serialization is distinct from the C++ MLP format. Standalone Kotlin synthetic smoke test passed (30 train, 15 validation, three classes); Android build, persistence instrumentation and device capture/training remain unverified. Next: runtime feature window alignment, independent test set and read-only shadow inference with performance and false-trigger checks.

## Phase 6: opt-in read-only shadow comparison

After saving a V2 model, start the camera engine in normal dual mode, enable safe calibration, select the hand, and choose Start shadow comparison under Neural training samples. View and stop the session in the same menu. No neural decision is dispatched. The existing recognizer is unchanged.

Shadow uses the same MediaPipe feature extraction and NeuralCapture aggregation as training, but with non-overlapping 600 ms windows rather than manually delimited samples of up to 3 seconds. This window-duration mismatch is a limitation; collect and independently validate matched-duration samples before using this model in live dispatch. A window containing exactly one LEFT/RIGHT recognizer event gets that reference class; no event is treated as other, not as a verified ground-truth label. Multiple events, non-horizontal events, invalid tracking, pinch activity and stale frames are excluded. Scores below 0.8 or a top-two margin below 0.2 abstain. These are experimental thresholds, not calibrated probabilities.

Report compared/agreed/disagreed/abstained/skipped window counts, mean and maximum prediction-only time (microseconds). Agreement is not real accuracy; timing does not include camera or feature extraction. Sessions stop on leaving the activity, stopping/resetting camera, leaving calibration, warm thermal policy, competing training/AI/zoom, or inference failure. No reports or images persist.

Standalone Kotlin smoke checks ran on synthetic data: 3 compared (2 agreements, 1 intentional disagreement), 1 interrupted window and 1 abstention in a separate session. Timing counters were verified with an injected synthetic clock, not benchmarked. Android Gradle build and real device tests remain required. Next: match capture and inference windows, untouched labeled test recordings, measure false triggers/latency/FPS/thermal, then consider a separately gated fusion policy.

## Phase 7: conservative Neuro-Fuzzy decision fusion (advisory only)

Matched V3 recording waits 500 ms after Start, then begins at the first fresh valid hand frame and aggregates until the first frame at or after 600 ms. Review/finish within five seconds. Interrupted or insufficient windows are rejected. V3 uses separate files from V2 and V1; legacy samples/models remain available for export/deletion, not silently mixed into matched-window training. V3 needs fresh data and training. The window is nominally 600 ms, with frame cadence determining the actual end.

The fusion policy only proposes an already recognized horizontal Fuzzy event when the neural top class agrees, fuzzy evidence and minimum tracking quality both reach 0.6, neural score reaches 0.8, and the top-two neural margin reaches 0.2. The combined degree is min(fuzzy, quality, neural score), a heuristic t-norm, not a probability. Invalid input, missing event, weak evidence, and disagreement cannot create an action. The existing safe-calibration shadow report counts proposals and rejections; no action dispatch or change to the live Fuzzy path is enabled. Thresholds are engineering defaults pending real-world calibration.

Standalone Kotlin smoke test passed nine fusion cases, four matched-window checks, and one shadow integration check. JUnit source added; Android Gradle compilation and real-device validation remain unverified. Before any live deployment, record untouched labeled test sessions, measure false triggers and missed swipes, verify window alignment, and benchmark actual FPS, latency and thermal behavior on target devices.

## Phase 8: inference optimization and budget protection

The Kotlin model now has a caller-owned primitive-array prediction path. Each shadow session reuses four input doubles, eight hidden doubles and three output doubles (120 bytes numeric payload, excluding object/array overhead). The prediction path avoids allocating per-call lists and arrays. Top-two selection uses loops rather than sorting/filtering. Training remains on the previous path; the entire shadow/feature pipeline is not allocation-free.

The prediction-only budget is 2 ms (experimental). Three consecutive overruns latch shadow inference off until a new explicitly started session; the report remains available while that session survives. The third overrun is excluded from comparison and counted as skipped, and future frames are not extracted for that halted shadow. The existing thermal/calibration/lifecycle guards continue to apply. This budget cannot preempt an in-progress prediction, is not an end-to-end frame-time guarantee, and does not modify the Fuzzy dispatch path.

Local standalone Kotlin/JVM smoke test: 1,000 predictions across ten synthetic models matched reference outputs exactly (max absolute difference 0.0); budget reset/latch and shadow halt verified using a synthetic clock. JUnit test source added. No phone performance benchmark, measured allocation profile, Gradle APK build or real gesture validation has been performed in this phase. Next: build/CI verification and matched-window real-device test sessions with untouched labels, false-trigger/miss rates, frame pacing, end-to-end latency, CPU, battery and thermal profiling before any dispatch integration.

## Phase 9: independent validation and device test procedure

The previous phase's exact head (796ce2c) passed Android testDebugUnitTest and packageYvoraDebug on GitHub Actions (run 49375222593). An APK artifact was produced. This is CI evidence, not evidence of measured phone performance.

For V3, train and save a model first. Record independent test windows under Neural training samples, in new sessions, with the matched 600 ms capture and known other/right/left labels. Collect at least 20 distinct test windows per class, including ordinary pointer movement, vertical motions and different speeds, hands, distances and lighting. Stop the engine and evaluate the frozen model. Test samples are a distinct type and separate local file (up to 300), never used for gradient updates or model selection; duplicate vectors within or across development/test are rejected. Development capture and model replacement are blocked while independent test samples exist. Export and delete the test set explicitly before further development, then collect a fresh independent set. Session independence depends on the user's recording procedure; exact-vector checks do not guarantee it.

The 3x4 confusion matrix reports known labels (other/right/left) versus confidence-gated predictions (other/right/left/abstain). Accuracy counts abstentions as incorrect; false swipe rate = other classified right/left divided by all other windows; missed swipe rate = actual horizontal swipes classified other or abstained divided by all actual swipe windows; wrong direction is reported separately. This evaluates labeled classifier windows, not actual dispatch or false actions per hour. No metric authorizes dispatch.

### Device comparison checklist
1. Install the debug APK from the corresponding successful CI run. Check camera permission, safe calibration and data export/deletion. Keep neural dispatch disabled.
2. On the same device, resolution and scene, measure baseline Fuzzy mode with shadow disabled, then repeat in safe calibration with shadow enabled. Record device model, Android version, battery and starting temperature, analysis resolution, observed result rate, frame age, and shadow mean/max prediction time. The camera analysis result rate is not screen refresh FPS.
3. Use at least three repeated five-minute sessions per mode (longer thermal runs if appropriate). Record battery/thermal status at start/end, any budget or thermal stops, missed gestures and unintended gestures. Use Android Studio profiler or adb for CPU/memory when available. Do not infer a 25–30 FPS result without measurements.
4. Use independent labeled evaluation above and keep a separate human-labeled record for Fuzzy and fusion proposals. Measure end-to-end latency and real gesture false triggers/misses before considering a gated dispatch change.
5. Stop if the phone overheats, tracking is unreliable or unintended actions occur. Preserve the existing Fuzzy path and keep the PR draft until device evidence supports the next decision.

## Phase 10: live-control preparation and virtual rehearsal

The exact phase-9 head (84e5db6) passed Android CI (run 49376406106). The new classifier readiness screen is an experimental engineering gate: at least 100 independent other-movement windows and 50 per swipe direction, recall >=95% per class, zero observed false swipes and wrong-direction predictions, and <=5% missed swipes. The prior 60-window minimum still permits a diagnostic report but cannot pass this stronger screen. Zero observed errors is not a guarantee of zero real-world errors. The screen does not grant permission to dispatch, and it does not establish device performance or end-to-end fusion accuracy.

Safe-calibration shadow sessions now also move a virtual page counter (pages 1–5, initially 3) only when the advisory fusion proposal passes the existing gates. The current page and proposal count appear in engine status; final page appears in the shadow report. There are no real taps, swipes, accessibility calls, or new dispatch paths. Rejected decisions cannot move the virtual page; reaching a boundary clamps the page. Existing lifecycle, thermal and inference-budget guards remain in place.

To exercise it: train/save a V3 model, record independent data, evaluate the frozen model, start the camera in normal mode with safe calibration enabled, and start shadow comparison. Rehearse left/right motions and check virtual page movement. Record unintended proposals and missed motions with human labels as well as FPS/result rate, frame age, CPU and thermal data. Only a later separately reviewed change should connect a proven fusion policy to actual gesture dispatch. The present 600 ms non-overlapping window must not be used to retroactively cancel or replay a gesture already dispatched by Fuzzy. Unit test source covers readiness and bounded virtual navigation. Physical-device validation remains outstanding.

## Phase 11: controlled device performance trials

Exact phase-10 head 976a7fb passed Android CI run 49424015305. Under Neural training samples, start a device performance trial in normal safe calibration after the camera is ready. With shadow off this is baseline; with shadow on this is a shadow trial. For comparable results start a fresh shadow session immediately before the shadow trial, use identical resolution/scene/settings, and repeat equal-duration trials. Stop and explicitly share the report via View and share performance report, before stopping the service. Reports are in memory only, no automatic transmission. The exported text includes device model and Android SDK.

The trial records delivered result count per elapsed uptime, mean/max delivered frame age, process CPU time and CPU percentage normalized to one core (can exceed 100% on multiple cores), battery temperature and thermal status start/end/peak, plus cumulative shadow-session prediction timing and budget counters. The shadow counters cover the full shadow session, not only the trial. The result rate is not display FPS, frame age is not complete gesture-to-screen latency, CPU is process-wide rather than neural-only, and temperature is not a battery energy measurement. Thermal peaks are sampled, not continuous. Reports stop on calibration/camera reset, capture start, shadow mode change, thermal guard, competing modes or activity pause; a partial report remains until a new trial or service destruction. No live neural dispatch is enabled.

Standalone Kotlin compilation and 13 synthetic metric assertions passed with a stub shadow snapshot; JUnit source added. No device readings were taken. New Android CI remains to be verified. Collect baseline and shadow reports plus independent labeled windows and human-labeled rehearsal outcomes before proposing any live dispatch integration.

## Phase 12: automatic guided sample capture

Exact phase-11 head a6692b7 passed Android CI run 49424662351. Training, validation and independent-test capture now start automatically after selecting the class, with a visible two-second preparation countdown. Keep the selected hand visible and move when the UI indicates recording. The first fresh valid frame after the countdown begins the same nominal 600 ms window used by shadow. The UI automatically retrieves the completed sample and opens the existing save/discard review. No manual finish press is necessary. The button cancels an active recording; lifecycle/calibration and thermal guards remain. A missing hand can wait until the eight-second timeout, while interrupted tracking and insufficient frames reject the sample with a separate message. No quality thresholds or feature definitions were relaxed. Slow/unstable camera tracking may still prevent valid capture.

Standalone Kotlin/JVM smoke check of the capture logic passed 13 assertions, including countdown, waiting, completion, sample immutability, timeout and interruption. Android UI and physical-device verification remain outstanding; CI for the new head must pass before distributing the updated APK.

## Phase 13: adaptive capture timing for slower cameras

The previous automatic capture stopped at the first frame at or after 600 ms, even if fewer than five frames had arrived. This could reject otherwise continuous tracking at 4–5 delivered results/second. Guided recording and shadow inference now use the same bounded window: at least 600 ms and five valid frames, no more than 1600 ms, maximum gap and result age 350 ms. Missing selected-hand tracking still invalidates the active window; no synthetic frames are added. Legacy NeuralCapture defaults remain 250 ms. Frame count is shown while recording, and specific diagnostics distinguish lost hand, stale result, frame gap/invalid landmarks and insufficient frames. Keep the selected hand visible; move steadily when prompted, then keep it visible until review appears.

The four feature definitions and V3 storage format are unchanged. Previously saved V3 data remain available, but longer capture windows can shift the feature distribution; collect fresh representative validation/test windows before interpreting accuracy. The new policy adds up to one second of observation time and does not increase camera FPS. New unit tests cover slow continuous streams with 200, 250, 300 and 350 ms frame spacing, and rejection of gaps/staleness beyond 350 ms. No claim of real-device performance or successful latest Android CI until verified.
