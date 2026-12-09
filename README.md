# Gann Desk (NIFTY / SENSEX) – institutional Gann + astro analysis
Stack: Kotlin 2.0.21, AGP 8.7.3, Gradle 8.9, JDK 21 (Kotlin/Java target 17), Compose BOM 2024.10.

## Build on GitHub (no local setup)
1. Create a repo, push this folder (keep `.github/workflows/android.yml`).
2. Actions tab -> "Android Build" -> Run workflow (or just push to main).
3. Download the APK from the run's Artifacts (GannDesk-debug-apk). Tag `v1.0` to also publish the APK to Releases.

## Build locally
Android Studio (Gradle JDK = 21): open folder -> Sync -> Run. CLI: `./gradlew assembleDebug`.

## Use
Paste today's Upstox access token (API button), pick NIFTY/SENSEX, tap Go.
Tabs: Desk | Charts (daily cycle chart: green=bullish cycle, red=bearish cycle, gold=projected dates; intraday) | Levels (confluence + Square of 9) | Cycles (cycle engine, history, dates) | Tools (Fan·Swing, Time zones, Risk, Backtest).
Not financial advice. Backtest before trading.
