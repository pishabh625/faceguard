# Face model

FaceGuard expects a MobileFaceNet-style TFLite model named `mobile_face_net.tflite` in this folder.
It is not committed (and `*.tflite` is git-ignored here) because its license has not been verified.
Check the license of the model you use before redistributing builds that include it.

What `FaceEngine` feeds it and reads back:

| | |
|---|---|
| Input | `[1, 112, 112, 3]` float32, RGB, each channel as `(value - 127.5) / 127.5` |
| Output | `[1, 192]` float32 embedding (the app L2-normalises it) |
| Match | cosine similarity against the registered embeddings, compared with the *Sensitivity* threshold (default `0.6`) |

A model with a different input size or embedding length needs `SIZE` / `EMBEDDING` in
`app/src/main/kotlin/com/faceguard/FaceEngine.kt` changed to match. Thresholds are model-specific:
re-tune with the *Test the check* row in Settings.
