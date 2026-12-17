# MeshTalk: offline push-to-talk over a phone-to-phone mesh

Voice relays phone to phone over Bluetooth / Wi-Fi Direct (Google Nearby Connections). No internet or SIM needed.

## Setup
1. In Android Studio create an Empty Views Activity project, package `com.example.meshtalk`.
2. Replace `app/build.gradle.kts` and `AndroidManifest.xml` with these files.
3. Put `MainActivity.kt`, `MeshManager.kt`, `AudioEngine.kt` in `app/src/main/java/com/example/meshtalk/`.
4. Install on 2+ Android phones (Android 8+, Google Play services required). Accept all permissions, hold the button.

## How the chain works
- Each phone advertises and discovers, linking to nearby phones.
- Every voice packet has an id and a hop limit (8). Phones play it, then forward it to everyone except where it came from. Seen ids are dropped, so there are no loops.
- A at one end, C at the other, B in the middle: B relays, so A and C talk without being in range of each other.

## Limits
- Range is roughly 30-100 m per hop, so more phones means more reach.
- Latency and audio quality drop with each hop. Mu-law is about 64 kbps; swap in Opus (about 8 kbps) for longer chains.
- Everyone hears everyone (one open channel). Add channels or encryption next.
- The app needs to stay in the foreground. A foreground service is the next step for pocket use.

## Satellite / long range
Phones can't reach satellites directly. Options for later:
- Text-only: bridge to a Garmin inReach or similar via its SDK.
- Long range: LoRa radio (Meshtastic-style) paired over Bluetooth.
Voice over satellite needs a dedicated device such as a Starlink or Iridium unit.
