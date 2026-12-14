# Yvora Neural Core — experimental

C++17 single-neuron binary classifier, independent of Android and Fuzzy gesture dispatch. No external ML libraries or network calls.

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
