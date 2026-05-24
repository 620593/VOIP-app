# 📞 ZeroCostVoIP

> **A production-grade, zero-cost VoIP & SMS Android application** powered by WebRTC peer-to-peer calling, Agora RTC, Twilio SMS, Firebase Firestore signaling, FCM push notifications, and on-device Gemini AI Live processing.

[![Android](https://img.shields.io/badge/Platform-Android%208.0%2B-green?logo=android)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Language-Kotlin-7F52FF?logo=kotlin)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose)](https://developer.android.com/jetpack/compose)
[![Firebase](https://img.shields.io/badge/Backend-Firebase-FFCA28?logo=firebase)](https://firebase.google.com)
[![WebRTC](https://img.shields.io/badge/Calling-WebRTC-333333?logo=webrtc)](https://webrtc.org)
[![Agora](https://img.shields.io/badge/Voice-Agora%20RTC-099DFD)](https://www.agora.io)
[![Twilio](https://img.shields.io/badge/SMS-Twilio-F22F46?logo=twilio)](https://www.twilio.com)
[![License](https://img.shields.io/badge/License-MIT-blue)](LICENSE)

---

## 📋 Table of Contents

- [Overview](#-overview)
- [Architecture](#-architecture)
- [How It Works](#-how-it-works)
- [Features](#-features)
- [Tech Stack](#-tech-stack)
- [Project Structure](#-project-structure)
- [Prerequisites](#-prerequisites)
- [Configuration](#-configuration)
  - [Firebase Setup](#1-firebase-setup)
  - [Twilio Setup](#2-twilio-setup)
  - [Agora Setup](#3-agora-setup)
  - [Gemini AI Setup](#4-gemini-ai-setup)
- [Running Locally](#-running-locally)
  - [Backend Server](#backend-server-local-gateway)
  - [Android App](#android-app)
- [Deploying to Production](#-deploying-to-production)
  - [Firebase Cloud Functions](#firebase-cloud-functions)
  - [Firestore Security Rules](#firestore-security-rules)
- [WebRTC Tester](#-webrtc-tester)
- [Security Considerations](#-security-considerations)
- [Troubleshooting](#-troubleshooting)
- [Contributing](#-contributing)
- [License](#-license)

---

## 🌐 Overview

**ZeroCostVoIP** is a fully functional Android VoIP application that enables free peer-to-peer voice calls and Twilio-powered SMS messaging — all at zero recurring hosting cost when deployed on Firebase's free Spark/Blaze tier.

The app uses **WebRTC** for direct peer-to-peer encrypted voice, **Firebase Firestore** as the real-time signaling channel, **FCM** for background device wake-ups, **Agora RTC** as a fallback voice layer, and an on-device **Gemini AI Live** integration for real-time audio intelligence.

---

## 🏗 Architecture

```
┌─────────────────────────────────────────────────────────────┐
│                    Android Client App                        │
│                                                             │
│  ┌──────────────┐  ┌──────────────┐  ┌──────────────────┐  │
│  │  CallScreen  │  │  SmsScreen   │  │  SettingsScreen  │  │
│  └──────┬───────┘  └──────┬───────┘  └────────┬─────────┘  │
│         │                 │                    │            │
│  ┌──────▼───────┐  ┌──────▼───────┐            │            │
│  │ WebRtcClient │  │  Firestore   │            │            │
│  │    +Agora    │  │  SMS Repo    │            │            │
│  └──────┬───────┘  └──────────────┘            │            │
│         │                                      │            │
│  ┌──────▼───────────────────────────────────┐  │            │
│  │     SignalingClient (Firestore /calls)   │  │            │
│  └──────────────────────────────────────────┘  │            │
│                                                │            │
│  ┌─────────────────────────────────────────────▼──────────┐ │
│  │  MyFirebaseMessagingService (FCM Data Push Handler)    │ │
│  └────────────────────────────────────────────────────────┘ │
│                                                             │
│  ┌────────────────────────────────────────────────────────┐ │
│  │  GeminiLiveClient (On-device AI Audio Processing)      │ │
│  └────────────────────────────────────────────────────────┘ │
└────────────────────────────┬────────────────────────────────┘
                             │  WebRTC P2P / Agora RTC
                             │  Firestore Signaling
                             │  FCM Push / Twilio SMS REST
                             ▼
┌─────────────────────────────────────────────────────────────┐
│               Firebase Backend                              │
│                                                             │
│  ┌──────────────────────┐   ┌──────────────────────────┐   │
│  │   Firestore DB        │   │  Firebase Cloud Functions │   │
│  │  /calls/{callId}      │   │  twilioSmsWebhook (HTTPS) │   │
│  │  /users/{userId}      │   └──────────────┬───────────┘   │
│  │  /messages/{msgId}    │                  │               │
│  └──────────────────────┘                  │               │
│                                            ▼               │
│                                   ┌────────────────┐       │
│                                   │  Twilio REST   │       │
│                                   │  SMS API       │       │
│                                   └────────────────┘       │
└─────────────────────────────────────────────────────────────┘
```

### Call Flow (WebRTC)

```
Caller                 Firestore /calls            Callee
  │                         │                        │
  │── Create callDoc ───────►│                        │
  │── Write SDP Offer ──────►│                        │
  │                         │◄── FCM Wakeup ─────────│
  │                         │◄── Read Offer ──────────│
  │                         │◄── Write SDP Answer ───│
  │◄── Read Answer ─────────│                        │
  │◄══════════════ P2P WebRTC Audio ════════════════►│
```

---

## ⚙️ How It Works

This section explains the core mechanisms that make **ZeroCostVoIP** a highly efficient, production-grade, and cost-free calling and texting platform.

### 1. Peer-to-Peer WebRTC Calling & Firestore Signaling
The app achieves zero-cost voice transmission by establishing direct **Peer-to-Peer (P2P)** encrypted media channels between caller and callee.
* **ICE & STUN:** The caller uses Google's public **STUN** servers (`stun:stun.l.google.com:19302`) to discover its own public IP and port (ICE Candidates).
* **Signaling Channel:** Because WebRTC cannot negotiate connections without a mediator, the app uses **Firebase Firestore** as a real-time signaling database.
* **The Call Loop:**
  1. The **Caller** creates a call document under `/calls/{callId}` in Firestore containing their WebRTC SDP Offer.
  2. A high-priority **FCM push notification** wakes up the **Callee's** background listener.
  3. The **Callee** retrieves the SDP Offer from Firestore, sets it as their remote description, generates their own SDP Answer, and writes it back to the call document.
  4. Both clients continuously stream their gathered **ICE candidates** to Firestore, which are then swapped and injected into the peer connection.
  5. Once a path is found, audio frames flow directly between devices—completely bypassing any media servers!

### 2. Agora RTC Fallback Layer (Extreme Reliability)
In real-world networks, aggressive firewalls and complex **Symmetric NATs** can block direct P2P connections (representing roughly 10-15% of mobile network setups). 
* Typically, WebRTC requires a paid TURN relay server to bridge this gap.
* To maintain a **100% zero-cost model**, ZeroCostVoIP integrates **Agora RTC SDK** as a high-reliability fallback layer.
* If the WebRTC signaling times out or reports a direct connection failure, the client seamlessly and transparently switches the call stream over to Agora’s free tier (which covers 10,000 free minutes per month).

### 3. Native Android Telecom & Call Keep-Alive
VoIP apps often suffer from background system termination. ZeroCostVoIP handles this natively like a standard phone app:
* **Telecom Framework:** The app registers a native `ConnectionService` to announce incoming and outgoing sessions directly to the Android OS. This integrates calls into the system lockscreen, system calling UI, Bluetooth audio routing, and pauses music automatically on call events.
* **ActiveCallService:** During an active call, the app starts a dedicated `Foreground Service` requesting both `microphone` and `phoneCall` service types. This signals Android that the process is doing critical user-facing work, preventing the OS from reclaiming resources or cutting off audio in the background.
* **Local Audio DSP:** To ensure high-quality calls, the client applies local hardware/software Digital Signal Processing (DSP) filters (acoustic echo cancellation, automatic gain control, and background noise suppression) to the audio pipeline before transmission.

### 4. Zero-Cost Twilio SMS Gateway (Inbound & Outbound)
Text messages are routed securely and asynchronously through Twilio's REST API and Firebase Backend:
* **Outbound Texting:**
  1. The user writes an SMS in the app and clicks send.
  2. The app triggers a secure POST request to the Firebase Cloud Function (`/sendSms` or local gateway).
  3. The server authenticates the client, retrieves Twilio credentials securely from its environment, and invokes the Twilio REST API to transmit the text message to the recipient's mobile carrier.
* **Inbound Texting (Silent Wakeup Webhook):**
  1. When a text is received by your Twilio virtual number, Twilio fires an HTTP POST webhook to `/twilioSmsWebhook` hosted on Firebase Cloud Functions.
  2. The function queries Firestore to find which registered app user owns that virtual number.
  3. The SMS content is saved securely inside the target user's `/users/{userId}/messages` collection.
  4. To ensure instant delivery, the function sends a high-priority, silent **FCM data message** containing the SMS payload to the user's active device token.
  5. The background `MyFirebaseMessagingService` intercepts the push, parses the message data, and dynamically updates the UI state (or pushes a local status notification) in real-time.

### 5. On-Device Gemini AI Live Audio Processing
The application is ready for the future of AI-driven voice calls:
* **Low-Latency Streaming:** The app opens a persistent binary WebSocket connection to the **Gemini Live API**.
* **Audio Interception:** As you speak, microphone audio buffers are intercepted, packetized, and sent to Gemini in real-time.
* **Response Generation:** Gemini processes the audio stream on-the-fly and returns corresponding audio/text responses, creating an interactive call experience with a voice assistant on the same calling pipeline.

---

## ✨ Features

| Feature | Status | Details |
|---|---|---|
| 🔊 **Free P2P Voice Calls** | ✅ Production | WebRTC via Google STUN servers |
| 🔊 **Agora RTC Fallback** | ✅ Production | Handles NAT-traversal failures |
| 💬 **SMS via Twilio** | ✅ Production | Inbound webhook + outbound REST API |
| 🔔 **FCM Push Notifications** | ✅ Production | High-priority data messages for call wakeup |
| 🤖 **Gemini AI Live** | ✅ Production | On-device real-time audio intelligence |
| 📞 **Android Telecom Integration** | ✅ Production | Native dialer, ConnectionService, Foreground service |
| 🔒 **Foreground Service Protection** | ✅ Production | Prevents OS termination during active calls |
| 🗄️ **Firestore Signaling** | ✅ Production | Real-time SDP offer/answer exchange |
| 🎛️ **Local DSP Audio Processing** | ✅ Production | Echo cancellation, noise suppression |
| ⚙️ **Settings Screen** | ✅ Production | Virtual number, Agora/Gemini config |
| 🌐 **WebRTC Browser Tester** | ✅ Production | `webrtc-tester.html` debug tool |

---

## 🛠 Tech Stack

### Android Client

| Layer | Technology |
|---|---|
| Language | Kotlin |
| UI Framework | Jetpack Compose + Material 3 |
| Navigation | Navigation Compose |
| VoIP Engine | WebRTC (Google), Agora RTC SDK |
| Signaling | Firebase Firestore (real-time) |
| Push Notifications | Firebase Cloud Messaging (FCM) |
| Telephony Integration | Android Telecom API, ConnectionService |
| AI Processing | Gemini AI Live (on-device) |
| HTTP Client | OkHttp (WebSocket support) |
| Async | Kotlin Coroutines + Flow |
| Audio DSP | Local DSP Processor (echo cancel, noise suppression) |
| Min SDK | Android 8.0 (API 26) |
| Target SDK | Android 14 (API 34) |

### Firebase Backend

| Component | Technology |
|---|---|
| Signaling DB | Firebase Firestore |
| Push Notifications | Firebase Cloud Messaging |
| Webhook Handler | Firebase Cloud Functions (Node.js) |
| Local Dev Gateway | Express.js server |
| SMS Provider | Twilio REST API |
| Auth | Firebase Admin SDK (service account) |

---

## 📁 Project Structure

```
ZeroCostVoIP/
│
├── android-client/                     # Android Kotlin application
│   ├── app/
│   │   ├── src/main/
│   │   │   ├── AndroidManifest.xml     # Permissions, services declaration
│   │   │   ├── java/com/zerocost/voip/
│   │   │   │   ├── MainActivity.kt     # Entry point, nav graph, Telecom registration
│   │   │   │   ├── audio/
│   │   │   │   │   ├── AgoraVoiceWrapper.kt    # Agora RTC SDK wrapper
│   │   │   │   │   ├── AudioProcessor.kt       # Audio pipeline interface
│   │   │   │   │   └── LocalDspProcessor.kt    # On-device DSP (echo, noise)
│   │   │   │   ├── fcm/
│   │   │   │   │   └── MyFirebaseMessagingService.kt  # FCM data push handler
│   │   │   │   ├── gemini/
│   │   │   │   │   └── GeminiLiveClient.kt     # Gemini AI Live WebSocket client
│   │   │   │   ├── telecom/
│   │   │   │   │   ├── ActiveCallService.kt    # Foreground service (mic|phoneCall)
│   │   │   │   │   ├── MyConnection.kt         # Telecom Connection impl
│   │   │   │   │   └── MyConnectionService.kt  # Telecom ConnectionService impl
│   │   │   │   ├── ui/
│   │   │   │   │   ├── CallScreen.kt           # Compose UI for voice calls
│   │   │   │   │   ├── SettingsScreen.kt       # Compose UI for configuration
│   │   │   │   │   └── SmsScreen.kt            # Compose UI for SMS chat
│   │   │   │   └── webrtc/
│   │   │   │       ├── SignalingClient.kt       # Firestore SDP offer/answer exchange
│   │   │   │       └── WebRtcClient.kt         # WebRTC PeerConnection management
│   │   │   └── res/                    # Drawables, layouts, values
│   │   ├── build.gradle.kts            # App-level Gradle config
│   │   └── google-services.json        # Firebase config (gitignored)
│   ├── build.gradle.kts                # Project-level Gradle config
│   ├── settings.gradle.kts             # Module settings + JitPack repo
│   └── gradle.properties               # JVM and Gradle flags
│
├── firebase-backend/                   # Firebase project + local Express server
│   ├── functions/
│   │   ├── index.js                    # Cloud Function: twilioSmsWebhook
│   │   └── package.json                # Cloud Functions dependencies
│   ├── server.js                       # Local Express gateway (development)
│   ├── package.json                    # Local server dependencies
│   ├── firebase.json                   # Firebase hosting/functions config
│   ├── firestore.rules                 # Firestore security rules
│   ├── .firebaserc                     # Firebase project alias
│   ├── .env                            # Twilio credentials (gitignored)
│   ├── service-account.json            # Firebase service account (gitignored)
│   └── google-services.json            # Firebase config (gitignored)
│
└── webrtc-tester.html                  # Browser-based WebRTC debug tester
```

---

## ✅ Prerequisites

Before setting up the project, ensure you have:

- **Android Studio** Hedgehog (2023.1.1) or later
- **JDK 17** or later
- **Node.js 18+** and **npm**
- **Firebase CLI** (`npm install -g firebase-tools`)
- **A Firebase project** (Blaze plan recommended for Cloud Functions)
- **A Twilio account** with a purchased virtual phone number
- **An Agora.io account** with an App ID
- **A Google AI Studio API key** for Gemini Live

---

## ⚙️ Configuration

### 1. Firebase Setup

1. Go to [Firebase Console](https://console.firebase.google.com) and create or select a project.
2. Enable **Firestore Database** and **Cloud Messaging** in the console.
3. Download `google-services.json` and place it at:
   - `android-client/app/google-services.json`
4. Generate a **Service Account key** (Project Settings → Service Accounts → Generate new private key) and save it as:
   - `firebase-backend/service-account.json`
5. Update the Firebase project alias in `firebase-backend/.firebaserc`:
   ```json
   {
     "projects": {
       "default": "your-firebase-project-id"
     }
   }
   ```

### 2. Twilio Setup

1. Sign up at [Twilio Console](https://www.twilio.com/console) and purchase a phone number.
2. Create the environment file `firebase-backend/.env`:
   ```env
   TWILIO_ACCOUNT_SID=ACxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxxx
   TWILIO_AUTH_TOKEN=your_auth_token_here
   TWILIO_PHONE_NUMBER=+1XXXXXXXXXX
   PORT=3000
   ```
3. Set your Twilio number's **SMS Webhook URL** to point to the deployed Firebase Cloud Function or your local tunnel (see [Running Locally](#-running-locally)):
   ```
   https://us-central1-YOUR_PROJECT_ID.cloudfunctions.net/twilioSmsWebhook
   ```

### 3. Agora Setup

1. Create an account at [Agora.io](https://www.agora.io) and create a project.
2. Copy your **App ID**.
3. In the app, navigate to **Settings** and enter the Agora App ID at runtime.  
   *(No hardcoding required — stored in app SharedPreferences)*

### 4. Gemini AI Setup

1. Get an API key from [Google AI Studio](https://aistudio.google.com).
2. In the app, navigate to **Settings** and enter your Gemini API key.  
   *(Stored securely in SharedPreferences)*

---

## 🚀 Running Locally

### Backend Server (Local Gateway)

The local Express server (`firebase-backend/server.js`) mimics the Firebase Cloud Function for development and testing.

```bash
# Navigate to backend directory
cd firebase-backend

# Install dependencies
npm install

# Ensure .env and service-account.json are configured
# Then start the local gateway:
npm start
```

The server will start on `http://localhost:3000`:

| Endpoint | Method | Description |
|---|---|---|
| `/twilioSmsWebhook` | `POST` | Twilio inbound SMS webhook receiver |
| `/sendSms` | `POST` | Outbound SMS via Twilio REST API |

> **💡 Tip:** Use [ngrok](https://ngrok.com) to expose your local server to the internet so Twilio can reach it:
> ```bash
> ngrok http 3000
> # Then set https://your-ngrok-url.ngrok.io/twilioSmsWebhook in Twilio Console
> ```

### Android App

1. Open `android-client/` in **Android Studio**.
2. Ensure `google-services.json` is placed at `app/google-services.json`.
3. Let Gradle sync complete.
4. Connect a physical Android device (API 26+) or start an emulator.
5. Click **Run ▶️** or use:
   ```bash
   cd android-client
   ./gradlew installDebug
   ```

---

## 🚢 Deploying to Production

### Firebase Cloud Functions

```bash
cd firebase-backend

# Login to Firebase
firebase login

# Install Cloud Functions dependencies
cd functions && npm install && cd ..

# Deploy Cloud Functions only
firebase deploy --only functions

# Deploy everything (functions + firestore rules)
firebase deploy
```

The deployed function URL will be:
```
https://us-central1-YOUR_PROJECT_ID.cloudfunctions.net/twilioSmsWebhook
```

### Firestore Security Rules

> ⚠️ **Important:** The current `firestore.rules` are intentionally permissive for development. **Before shipping to production**, update them to require proper authentication:

```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /calls/{callId} {
      // Only authenticated users can read/write call signaling
      allow read, write: if request.auth != null;
      match /iceCandidates/{candidateId} {
        allow read, write: if request.auth != null;
      }
    }
    match /users/{userId} {
      // Users can only access their own data
      allow read, write: if request.auth != null && request.auth.uid == userId;
      match /messages/{msgId} {
        allow read, write: if request.auth != null && request.auth.uid == userId;
      }
    }
  }
}
```

Deploy rules alone:
```bash
firebase deploy --only firestore:rules
```

---

## 🌐 WebRTC Tester

A standalone browser-based WebRTC debug tool is provided at the project root:

```
webrtc-tester.html
```

Open it directly in Chrome or Edge to:
- Test STUN/TURN server reachability
- Validate ICE candidate gathering
- Test SDP offer/answer exchange
- Debug media device access (microphone)

> No server required — runs 100% in-browser.

---

## 🔒 Security Considerations

| Risk | Mitigation |
|---|---|
| API keys in source | All secrets in `.env` / `local.properties` — gitignored |
| Service account exposure | `service-account.json` is gitignored |
| Permissive Firestore rules | Update rules to require `request.auth != null` before production |
| FCM token exposure | Tokens stored in Firestore under authenticated user docs |
| Twilio webhook spoofing | Validate `X-Twilio-Signature` header in production webhook |

---

## 🐛 Troubleshooting

### WebRTC call fails to connect
- Ensure both devices are registered in Firestore with valid FCM tokens.
- Check that Google STUN servers are reachable (`stun:stun.l.google.com:19302`).
- Review `SignalingClient.kt` logs for SDP offer/answer exchange errors.
- Use `webrtc-tester.html` to confirm ICE connectivity.

### SMS not received on device
- Confirm the Twilio webhook URL is set correctly in the Twilio Console.
- Verify the user document in Firestore has the correct `virtualNumber` matching your Twilio number.
- Check the `deviceToken` field is not empty — restart the app to refresh the FCM token.
- Review Cloud Function logs: `firebase functions:log`

### Build fails with Agora/WebRTC dependency
- Ensure JitPack is added as a Maven repository in `settings.gradle.kts`.
- Run `./gradlew --refresh-dependencies` to force dependency resolution.

### FCM not waking the app (Android 13+)
- Ensure `POST_NOTIFICATIONS` permission is granted by the user.
- Confirm FCM message uses `data` payload (not `notification`) for background wake-up.
- Check Doze mode exceptions for your package.

---

## 🤝 Contributing

1. Fork the repository.
2. Create a feature branch: `git checkout -b feature/your-feature-name`
3. Commit your changes: `git commit -m "feat: add your feature"`
4. Push to the branch: `git push origin feature/your-feature-name`
5. Open a Pull Request.

Please follow [Conventional Commits](https://www.conventionalcommits.org/) for commit messages.

---

## 📄 License

This project is licensed under the **MIT License**.  
See the [LICENSE](LICENSE) file for details.

---

<p align="center">
  Built with ❤️ using WebRTC · Firebase · Agora · Twilio · Gemini AI
</p>
