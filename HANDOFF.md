# RONI AI: handoff notes

Owner writes in Bengali; edit this repo and push directly.

## Where things are
- Live site: https://roni-ai.onrender.com (Render web service, auto-deploys `main`)
- APK: https://github.com/diamondbdff-a11y/RONI-AI/releases/download/app-latest/RONI-AI.apk
- `server.js`: chat, TTS, phone commands, GitHub tools, PIN
- `public/`: website (`index.html`, `app.js`, `style.css`)
- `android/app/src/main/assets/index.html`: app screen (UI, live chat, memory, tasks)
- `android/app/src/main/java/com/roni/ai/MainActivity.java`: mic, voice, phone actions
- `android/app/src/main/AndroidManifest.xml`: permissions
- `android/app/build.gradle`: app version
- `.github/workflows/android.yml`: builds and publishes the APK

## Render environment variables (never commit values)
`AI_API_KEY`, `APP_PIN`, `GITHUB_TOKEN` (expires 2027-01-30)

## Done
Chat (Gemini with fallback models), voice call on web, voice choice, coding mode,
approved GitHub edits, Android app with live talk, memory, tasks, open apps/search/alarm/dial/SMS draft.

## To do
1. Check on the phone that the mic beep is gone
2. More premium UI (animations, themes, chat history screen)
3. Stable APK signing key stored as a GitHub secret, so updates install over the old app
4. Today's news headlines
5. Camera: send a photo to the AI
6. Screen sharing
7. Accessibility Service to tap/scroll in other apps: needs the user's explicit permission,
   and confirmation before payments, OTP or passwords. The owner asked (2026-12-31) for messages
  he dictates to be sent without a second confirmation
8. Wake word / background listening
