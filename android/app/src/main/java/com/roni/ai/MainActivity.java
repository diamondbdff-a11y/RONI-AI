package com.roni.ai;

import android.app.Activity;
import android.app.SearchManager;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.provider.AlarmClock;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.text.InputType;
import android.util.Base64;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Scanner;

public class MainActivity extends Activity {
    private static final String SERVER = "https://roni-ai.onrender.com";
    private static final int LISTEN = 1;
    private TextView log;
    private EditText pin;
    private TextToSpeech tts;
    private MediaPlayer player;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(40, 90, 40, 60);
        root.setBackgroundColor(Color.parseColor("#080D1B"));

        TextView title = new TextView(this);
        title.setText("RONI AI");
        title.setTextSize(30);
        title.setTextColor(Color.WHITE);
        title.setGravity(Gravity.CENTER);
        root.addView(title);

        pin = new EditText(this);
        pin.setHint("তোমার PIN");
        pin.setTextColor(Color.WHITE);
        pin.setHintTextColor(Color.GRAY);
        pin.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pin.setText(getPreferences(MODE_PRIVATE).getString("pin", ""));
        root.addView(pin, new LinearLayout.LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(this);
        log = new TextView(this);
        log.setTextSize(18);
        log.setTextColor(Color.parseColor("#D7E6FF"));
        log.setText("মাইক চেপে বলো। যেমন: \"ইউটিউব খোলো\"");
        scroll.addView(log);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        Button mic = new Button(this);
        mic.setText("🎙 বলো");
        mic.setTextSize(22);
        mic.setOnClickListener(v -> listen());
        root.addView(mic, new LinearLayout.LayoutParams(-1, 200));
        setContentView(root);

        tts = new TextToSpeech(this, status -> {
            if (status == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("bn", "BD"));
        });
    }

    private void listen() {
        getPreferences(MODE_PRIVATE).edit().putString("pin", pin.getText().toString()).apply();
        stopVoice();
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD");
        try {
            startActivityForResult(i, LISTEN);
        } catch (Exception e) {
            show("এই ফোনে ভয়েস ইনপুট পাওয়া যায়নি। Google অ্যাপ চালু আছে কিনা দেখো।");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != LISTEN || result != RESULT_OK || data == null) return;
        ArrayList<String> words = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (words == null || words.isEmpty()) return;
        String said = words.get(0);
        String code = pin.getText().toString();
        show("তুমি: " + said);
        new Thread(() -> {
            try {
                JSONObject cmd = post("/api/command", new JSONObject().put("message", said), code);
                String reply = cmd.optString("reply");
                String audio = null;
                try {
                    JSONObject voice = post("/api/tts", new JSONObject().put("text", reply).put("voice", "Aoede"), code);
                    if (!voice.isNull("audio")) audio = voice.optString("audio", null);
                } catch (Exception ignored) { }
                String sound = audio;
                runOnUiThread(() -> {
                    show("RONI: " + reply);
                    speak(reply, sound, () -> run(cmd));
                });
            } catch (Exception e) {
                runOnUiThread(() -> show("সমস্যা: " + e.getMessage()));
            }
        }).start();
    }

    private JSONObject post(String path, JSONObject body, String code) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(SERVER + path).openConnection();
        c.setConnectTimeout(70000);
        c.setReadTimeout(70000);
        c.setRequestMethod("POST");
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        c.setRequestProperty("x-app-pin", URLEncoder.encode(code, "UTF-8").replace("+", "%20"));
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        if (c.getResponseCode() == 401) throw new Exception("PIN ঠিক হয়নি");
        if (c.getResponseCode() != 200) throw new Exception("সার্ভার error " + c.getResponseCode());
        try (InputStream in = c.getInputStream(); Scanner s = new Scanner(in, "UTF-8")) {
            return new JSONObject(s.useDelimiter("\\A").next());
        }
    }

    private void speak(String text, String audio, Runnable after) {
        stopVoice();
        if (audio != null) {
            try {
                File file = new File(getCacheDir(), "reply.wav");
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(Base64.decode(audio, Base64.DEFAULT));
                }
                player = new MediaPlayer();
                player.setDataSource(file.getPath());
                player.setOnCompletionListener(p -> after.run());
                player.prepare();
                player.start();
                return;
            } catch (Exception ignored) { }
        }
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply");
        log.postDelayed(after, Math.min(1000 + text.length() * 60L, 5000));
    }

    private void stopVoice() {
        if (player != null) { player.release(); player = null; }
        if (tts != null) tts.stop();
    }

    // Calls and messages are only filled in; the user presses the final button.
    private void run(JSONObject cmd) {
        String target = cmd.optString("target");
        Intent i = null;
        switch (cmd.optString("action")) {
            case "open_app":
                i = findApp(target);
                if (i == null) show("অ্যাপ পাওয়া যায়নি: " + target);
                break;
            case "dial":
                i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(target)));
                break;
            case "sms":
                i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(target)))
                        .putExtra("sms_body", cmd.optString("text"));
                break;
            case "youtube":
                i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(target)));
                break;
            case "web_search":
                i = new Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, target);
                break;
            case "map":
                i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(target)));
                break;
            case "alarm":
                i = new Intent(AlarmClock.ACTION_SET_ALARM)
                        .putExtra(AlarmClock.EXTRA_HOUR, cmd.optInt("hour"))
                        .putExtra(AlarmClock.EXTRA_MINUTES, cmd.optInt("minute"));
                break;
            default:
                break;
        }
        if (i == null) return;
        try {
            startActivity(i);
        } catch (Exception e) {
            show("এই কাজটা এই ফোনে খোলা গেল না।");
        }
    }

    private Intent findApp(String name) {
        String wanted = name.toLowerCase(Locale.ROOT).replace(" ", "");
        if (wanted.isEmpty()) return null;
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        String found = null;
        for (ResolveInfo app : getPackageManager().queryIntentActivities(main, 0)) {
            String label = app.loadLabel(getPackageManager()).toString().toLowerCase(Locale.ROOT).replace(" ", "");
            if (label.equals(wanted)) { found = app.activityInfo.packageName; break; }
            if (label.contains(wanted) && found == null) found = app.activityInfo.packageName;
        }
        return found == null ? null : getPackageManager().getLaunchIntentForPackage(found);
    }

    private void show(String line) {
        log.append("\n\n" + line);
    }

    @Override
    protected void onDestroy() {
        stopVoice();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
