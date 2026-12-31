# RONI AI — Render + GitHub Starter

A premium responsive web dashboard and a small Node.js backend starter.

## Deploy to Render
1. Create a GitHub repository and upload all files from this folder.
2. In Render, choose **New + → Blueprint** and connect that repository.
   - Or choose **New + → Web Service**, runtime Node, build `npm install`, start `npm start`.
3. Deploy. Open the generated Render URL.
4. `/api/health` should return a JSON health status.

## Included
- Responsive premium dashboard UI
- Chat panel connected to `/api/chat` demo endpoint
- Browser voice input where supported
- Render deployment blueprint

## Important limitations
This starter does **not** control the Android phone. A website hosted on Render cannot independently tap other apps, read private app screens, or change protected phone settings. Those features require a separately installed Android companion app, explicit Android permissions, and per-action user consent. Some Android actions are restricted by the operating system.

The chat endpoint is currently a demo. To connect a real AI model, implement it server-side using a provider API and store the API key only in Render Environment Variables. Do not expose secrets in frontend JavaScript or commit them to GitHub.

## Safety
Do not automate payments, OTP entry, password changes, or account actions without explicit confirmation. Keep credentials and API keys private.
