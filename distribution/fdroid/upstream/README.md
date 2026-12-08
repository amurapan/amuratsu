# Amuratsu for the main F-Droid catalogue

The recipe targets Android ARM64 and builds an unsigned APK with application ID `io.github.amurapan.amuratsu`. The developer-operated F-Droid channel has its own [publishing instructions](../README.md).

## Build

Use a Linux x86-64 host with JDK 17, the Android SDK (platforms 37.0 and 37.1, build tools 37.0.0, CMake 3.22.1 and NDK 28.2.13676358), Git, curl, Perl, Make and Rust 1.88.0. Run these commands from the repository root. A separate working directory holds third-party source checkouts and build products.

```bash
export ANDROID_NDK_HOME="$ANDROID_HOME/ndk/28.2.13676358"
export RUSTUP_TOOLCHAIN=1.88.0
rustup toolchain install 1.88.0 --profile minimal --target aarch64-linux-android
deps="$(pwd)/../amuratsu-fdroid-deps"
bash distribution/fdroid/upstream/prepare-sources.sh "$deps"
bash distribution/fdroid/upstream/build-inputs.sh "$deps" arm64-v8a
./gradlew :app:assembleRelease -PamuratsuFoss=true -PamuratsuFossAbi=arm64-v8a
```

Set `-PamuratsuFossRoot=/absolute/path` when using another dependency directory. Leave release signing properties unset for a catalogue build. The APK is written to `app/build/outputs/apk/release/`.

## Dependency provenance

| Component | Source in this build |
| --- | --- |
| Cloudstream JVM runtime | Rebuilt from the pinned Cloudstream commit with JDK 17. The build checks the original upstream JAR digest `0a281a34bc4335f024b9bf0ac55ba341d7ae99f5b8918c692c669d7d0bed600e` before packaging it. |
| NCNN and glslang | The Android CMake target compiles NCNN 20240410 with Vulkan and its pinned glslang submodule. |
| FrostWire jlibtorrent | Java and JNI sources from 2.0.12.9. The JNI library links the upstream libtorrent revision, Boost 1.88.0 headers and OpenSSL 3.6.0 built for the selected Android ABI. |
| DJL tokenizer | TokenizersLibrary JNI from DJL 0.38.0. Cargo locks the tokenizer and its dependencies. Amuratsu uses ONNX Runtime for inference and requires only the tokenizer JNI entry points. |
| C++ runtime | Supplied by the selected Android NDK. |
| FuzzyWuzzy | `me.xdrop:fuzzywuzzy:1.4.0` from Maven Central. The JAR matches the developer build byte-for-byte. |
| Danmaku | `com.github.bytedance:DanmakuRenderEngine:0.1.0` from JitPack. Its `classes.jar` matches the developer build. |

The [source lock](sources.lock) pins the six Git repositories. The Boost source archive has a separate SHA-256 check. Upstream native-library and Cloudstream notices are packaged in `assets/licenses/`.

## Distribution differences

WebDAV sync, Paddle OCR and ONNX translation are available in this build. Google Drive authorization and ML Kit are provided by the regular distribution. Model-based features require their selected models. Android package updates come from the distribution client. Extension settings include an opt-in for downloading third-party executable code. Built-in sources work with the switch off.

## F-Droid checks

The [build metadata](io.github.amurapan.amuratsu.yml) belongs in `metadata/` of a checkout of fdroiddata when submitting the app. Run the following checks there. The build recipe removes the unused Google source set, developer Maven repositories and vendored Android binaries before the source scan.

```bash
fdroid readmeta
fdroid lint io.github.amurapan.amuratsu
fdroid build io.github.amurapan.amuratsu:1284
fdroid scanner -e unsigned/io.github.amurapan.amuratsu_1284.apk
```

Acceptance and signing for the main catalogue are handled by F-Droid. [Inclusion policy](https://f-droid.org/en/docs/Inclusion_Policy/) · [Submission guide](https://f-droid.org/en/docs/Submitting_to_F-Droid_Quick_Start_Guide/)
