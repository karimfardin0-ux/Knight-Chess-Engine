# Knight 1.2 • Stockfish 17.1 for Android arm64

This source project builds a single offline app for Android 8+ on arm64-v8a. It keeps the existing board UI, two-player mode, promotion dialog, legal move hints, move history, undo, rotation, PGN loading and saved games. The C++ board validates all moves. The custom evaluation and search were removed. All computer play requires Stockfish.

## Main controls

My Side Helper is the default for engine games. Pick White or Black on the pinned My Side row. The board turns to your perspective. Flip only rotates the view. Stockfish plays your color at the configured strength, including the opening if you choose White. Enter the opponent's moves manually. Play vs Engine reverses these roles. A mode or side change applies to the displayed position and can trigger a move immediately. Use New game to restart from the initial position after changing sides.

Undo removes a pair when possible. If it lands on an automatic turn, the engine waits for Resume engine. Settings retains local two-player play. For manual PGN inspection use Two players before importing.

## Get the APK through GitHub Actions

1. Extract the project. Put its contents directly at the root of a GitHub repository. Include the hidden .github/workflows/build-apk.yml and gradle/wrapper/gradle-wrapper.jar. Uploading the unextracted ZIP or an extra parent folder will prevent workflow discovery. Git from the extracted root preserves hidden files.
2. Push to GitHub with Actions enabled. The workflow also supports pull requests and manual runs. No signing secrets, AI keys or local Android Studio installation are needed.
3. In Actions, open the successful Build Knight APK run. Download the Knight-arm64-v8a artifact and extract it. Install Knight-arm64-v8a.apk on the phone. Only install builds from a repository and commit you trust.
4. Keep the companion Knight-Corresponding-Source.zip, license, attribution and checksums with any distribution. Read STOCKFISH-NOTICE.txt before sharing.

The build is debug-signed. Fresh GitHub runners generate different debug keys. Updating an installed copy may require a stable signing key or uninstalling the previous debug build. Uninstalling erases local game data. This workflow does not publish a store release.

## Build inputs and process

The project ZIP contains the integration and the build scripts. Stockfish and its networks are fetched during the build. No engine downloads happen on the phone. The separate source archive generated in CI additionally contains the complete upstream source and both NNUE files.

- tools/stockfish.py checks out official-stockfish/Stockfish tag sf_17.1 and verifies commit 03e27488f3d21d8ff4dbf3065603afa21dbd0ef3. It checks the SHA-256 prefixes of the two upstream NNUE files against their names and records the complete digests. It compiles from the upstream src directory to embed both networks. The ARMv8-A baseline does not require dot-product extensions.
- The executable is a position-independent Android program packaged as libstockfish.so under jniLibs. Legacy JNI packaging makes the installer extract it into nativeLibraryDir. CMake builds the distinct libknight.so JNI bridge. The app starts the private executable using a direct path and communicates over stdin/stdout on the existing background executor. It never runs a shell or executes downloaded code.
- app/src/main/cpp/Stockfish.cpp handles uci, options, readiness, position, search, bounded reads, timeouts and cleanup. Board.cpp and Uci.cpp supply validated initial FEN and move history. On a transport failure the worker reports an error and closes the process. Reapply Settings to retry.
- tools/package.py checks APK ABIs, ELF headers, executable identity and license assets before creating the distribution folder. The GitHub runner verifies the APK signature and runs native and JVM tests against the same Stockfish source compiled for Linux. These checks do not exercise Android installation or physical hardware.

## Difficulty

The original 400–2200 slider uses 50-point steps. The connector reads Stockfish's actual UCI_Elo min and max. The boundary at 1320 is tested directly. The first selectable native setting is 1350.

| Requested level | Decision |
| --- | --- |
| 400–1300 | UCI_LimitStrength off, Skill Level 20. Ask for 20 down to 5 principal variations. Search 1–5 plies capped by Search level, with a 1.8-second budget. Sample the deepest complete legal set. |
| Supported native range | UCI_LimitStrength on, UCI_Elo set to the requested value, MultiPV 1. Always use the engine's legal bestmove. Search level 1–5 sets a 560–1600 ms thinking budget. |

For beginners t = (rating − 400) / 900. Selection uses exponential score weights with temperature 22 + 145(1 − t)^1.4 centipawns. The extra mistake probability is 0.015 + 0.42(1 − t)^1.6. Where available, mistakes favor losses of 120–650 centipawns. One legal move, missing complete PV sets and mate scores are handled in Strength.kt. Beginner labels are simulated difficulty. Even the native Elo setting depends on time control and hardware and does not guarantee a human rating.

## Optional local build

Use JDK 17, Python 3.11+, Git, curl, SDK command-line tools and ANDROID_HOME. Linux is the CI reference environment. On Windows substitute gradlew.bat for bash gradlew and use Python 3.12 on PATH.

~~~sh
sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools" "ndk;27.2.12479018" "cmake;3.22.1"
python tools/stockfish.py
bash gradlew :app:testDebugUnitTest :app:assembleDebug
python tools/package.py
adb install -r dist/Knight-arm64-v8a.apk
~~~

For Linux x86_64 host tests install g++ and CMake and set JAVA_HOME to the full JDK. From the same project root run the following.

~~~sh
python tools/stockfish.py --host
cmake -S app/src/main/cpp -B out/native -DHOST_JNI=ON -DCMAKE_BUILD_TYPE=Release
cmake --build out/native --parallel 2
export KNIGHT_STOCKFISH="$PWD/out/stockfish"
export LD_LIBRARY_PATH="$PWD/out/native:$LD_LIBRARY_PATH"
ctest --test-dir out/native --output-on-failure
bash gradlew :app:testDebugUnitTest
~~~

The JNI integration test is skipped when KNIGHT_STOCKFISH is absent. The original tests remain in place, including the depth mapping, perft, special moves, rollback and PGN tests. StockfishTest and RatingModes add the real UCI response format, partial depth, native bestmove and mode-switch checks.

### Phone checks

1. From a new game tap e2 then e4. Look for a Black reply and two SAN moves. Flip twice, rotate the device, then undo.
2. Set Two players. Import each of the following blocks separately. In the first, tap e5 then d6. The pawn on d5 should disappear.

```
1. e4 a6 2. e5 d5 *
```

3. Tap a7 then a8. Choose Knight. The position should draw by material.

```
[FEN "7k/P7/8/8/8/8/8/4K3 w - - 0 1"]
*
```

4. Verify mate and try importing an illegal game such as 1. e5. The board should remain unchanged.

```
1. f3 e5 2. g4 Qh4# 0-1
```

### Additional device checks

Play at 400, 1300, 1350 and 2200. Change sides, undo and reload a PGN. Confirm that each computer reply appears in the move list and that a local two-player game never triggers an engine turn. Use adb logcat -s AndroidRuntime libc DEBUG to inspect startup problems. If Stockfish exits, verify the phone reports arm64-v8a with adb shell getprop ro.product.cpu.abi and inspect the APK for lib/arm64-v8a/libstockfish.so, libknight.so and assets/stockfish/BUILD.txt.

### Distribution

Stockfish 17.1 is GPL version 3. See STOCKFISH-NOTICE.txt and the full license supplied by the build. The upstream repository is https://github.com/official-stockfish/Stockfish. For online redistribution keep the exact source archive available at no additional charge alongside the binary. A temporary Actions artifact is insufficient if an APK remains downloadable elsewhere after the artifact expires. Update source directions, version and change notices whenever redistributing a modified build.

### Verification in the authoring environment

The Android Kotlin code compiled against API 35. The launcher resources compiled and linked with AAPT2. Twelve JVM tests passed including the JNI test. Windows native and JNI checks used a scripted UCI fixture. The workflow YAML parsed locally. Run GitHub Actions for real Stockfish integration and APK assembly, then check both modes on hardware.
