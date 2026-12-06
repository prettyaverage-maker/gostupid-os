# The say-it model

The say-it line answers most sentences with plain rules (`together/Understand.kt`). For the ones the rules
miss, a small language model on the phone picks one action from a fixed list. Nothing typed leaves the phone.

| Piece | Where |
|-------|-------|
| What the model is told | `app/src/main/assets/sayit/system.txt` |
| What it is allowed to answer | `app/src/main/assets/sayit/grammar.gbnf` |
| Checking its answer, working out times | `sayit/SayPrompt.kt`, `together/Spoken.kt` |
| Loading, asking, letting go | `sayit/SayModel.kt` |
| Fetching and fingerprinting the file | `sayit/ModelFile.kt` |
| Bridge to llama.cpp | `app/src/main/cpp/gosay.cpp` → `app/src/main/jniLibs/arm64-v8a/libgosay.so` |

## Scripts
- `build-native.sh`: rebuilds `libgosay.so` for arm64 from llama.cpp (needs the Android NDK, cmake, ninja).
  Only needed to move to a newer llama.cpp or change the bridge; the built library is committed.
- `check-host.sh model.gguf`: builds the same bridge for this computer and asks it a few sentences through
  JNI, exactly as the phone does. Shows load, first-read and answer times.
- `eval.py llama-completion model.gguf`: asks 36 sentences with the phone's prompt and grammar and reports
  how many came out as expected. Run it after any change to `system.txt` or `grammar.gbnf`.

## The model file
Qwen3 1.7B, 4-bit (Q4_K_M), 1,107,409,472 bytes, SHA-256
`b139949c5bd74937ad8ed8c8cf3d9ffb1e99c866c823204dc42c0d91fa181897`. The app downloads it from Settings → Say it
and refuses a file with any other fingerprint. To use a different file on purpose, push it:

```bash
adb push model.gguf /sdcard/Android/data/com.gostupid.launcher/files/sayit.gguf
```

then tap Get in Settings → Say it. Change `SHA256`, `BYTES` and `URL_` in `ModelFile.kt` to make another
file the default.
