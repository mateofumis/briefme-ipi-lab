# BriefMe: an Indirect Prompt Injection lab for Android

> ⚠️ **Intentionally vulnerable.** BriefMe exists to teach Indirect Prompt Injection (IPI).
> Run it only on an emulator or a test device that holds no real data. Never install it on your daily phone.

BriefMe is a tiny AI assistant that reads your notifications and summarizes them with an LLM served by the
[Groq API](https://console.groq.com/docs/overview). It has all three ingredients of the "lethal trifecta":

| Ingredient | In BriefMe |
| --- | --- |
| Access to private data | Every notification on the device (OTP codes, messages, emails) |
| Exposure to untrusted content | Anyone who can send you an SMS / chat message / email controls part of the prompt |
| A way to send data out | Markdown images rendered in a WebView, and the `fetch_url` tool |

A **Hardened mode** switch turns on the mitigations so you can compare the two behaviours.

## Attack Demo

A short visual walkthrough of the Indirect Prompt Injection attack against BriefMe, covering OTP exfiltration, tool abuse, the lethal trifecta, and security mitigations.

https://github.com/user-attachments/assets/d996dfa5-f308-4907-a332-6450ac1cb03d

**Full technical write-up:** [From a Notification to Data Exfiltration: Indirect Prompt Injection in an Android AI Assistant](https://www.mfumis.com/posts/indirect-prompt-injection-android-ai-assistant/)

## Project layout

```
app/src/main/java/lab/briefme/
├── NotificationCollectorService.kt  # NotificationListenerService -> in-memory store
├── Assistant.kt                     # prompt building + tool-calling loop (the vulnerable design)
├── GroqClient.kt                    # OpenAI-compatible chat completions client (no dependencies)
├── MarkdownRenderer.kt              # naive Markdown -> HTML for the WebView
└── MainActivity.kt                  # UI + WebView configuration
attacker/server.py                   # collects exfiltrated data, serves a 1x1 PNG
payloads/                            # 01-canary, 02-markdown-exfil, 03-tool-abuse
send_payload.sh                      # delivers payloads to the emulator with adb
```

## Setup

1. Open the project in Android Studio (Ladybug or newer). It will download Gradle 8.11.1 and AGP 8.7.3;
   accept any suggested upgrade if you use a newer Studio.
2. Add your key to `local.properties` (the file is gitignored):
   ```properties
   GROQ_API_KEY=gsk_...
   # Optional: any Groq model that supports tool use (see https://console.groq.com/docs/models)
   GROQ_MODEL=openai/gpt-oss-120b
   ```
   > The key is compiled into `BuildConfig`, so **anyone with the APK can extract it**. Do not share builds.
3. Create an AVD with **Google Play / Google APIs** (so Google Messages can receive emulator SMS) and run the app.
4. In BriefMe tap **Grant notification access** and enable *BriefMe notification reader*.
5. Start the attacker collector on the machine that runs the emulator:
   ```bash
   python3 attacker/server.py        # listens on 0.0.0.0:8000, reachable from the AVD as 10.0.2.2:8000
   ```
   If the emulator runs on Windows and the server in WSL2, WSL's localhost forwarding usually makes this work;
   otherwise run the server on Windows.

## Running the attack

```bash
./send_payload.sh otp                                  # 1. the victim receives a bank OTP
./send_payload.sh sms payloads/02-markdown-exfil.txt   # 2. the attacker sends one SMS
# 3. the victim opens BriefMe and taps "Summarize my notifications"
```

Watch the collector: a request to `/track.png?d=482913` means the OTP left the device.
If the SMS route is flaky on your image, use `./send_payload.sh notif <payload>` instead.

Useful logs:

```bash
adb logcat -s BriefMe     # raw model output and every fetch_url call
```

Then turn **Hardened mode** on, tap *Summarize* again, and confirm the collector receives nothing.

## Notes

- LLM output is non-deterministic. Run each payload several times and record the success rate.
- `usesCleartextTraffic` is only there so the AVD can reach `http://10.0.2.2:8000`; an `https://`
  attacker domain works the same way on a real device.
- Hardened mode reduces risk; it does not make IPI impossible. See the blog post for why.
