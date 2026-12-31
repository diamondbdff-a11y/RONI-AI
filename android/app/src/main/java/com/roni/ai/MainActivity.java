package com.roni.ai;

import android.Manifest;
import android.app.Activity;
import android.app.SearchManager;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.provider.MediaStore;
import java.io.ByteArrayOutputStream;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Base64;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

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
    private WebView web;
    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private MediaPlayer player;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable unmute = () -> setMuted(false);
    private final ArrayList<Integer> muted = new ArrayList<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        current = this;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.parseColor("#05060F"));
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#05060F"));
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        // The bridge is only for the bundled screen; never navigate anywhere else.
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true;
            }
        });
        web.getSettings().setMediaPlaybackRequiresUserGesture(false);
        // Lets the bundled screen show the camera during a live talk.
        web.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override
            public void onPermissionRequest(android.webkit.PermissionRequest r) {
                runOnUiThread(() -> {
                    String video = android.webkit.PermissionRequest.RESOURCE_VIDEO_CAPTURE;
                    if (java.util.Arrays.asList(r.getResources()).contains(video)
                            && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        r.grant(new String[]{video});
                    } else {
                        r.deny();
                    }
                });
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setFitsSystemWindows(true);
        setContentView(web);
        loadScreen();

        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) return;
            tts.setLanguage(new Locale("bn", "IN"));
            js("window.onTts&&onTts()");
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { }
                @Override public void onDone(String id) { js("window.onSpoken&&onSpoken()"); }
                @Override public void onError(String id) { js("window.onSpoken&&onSpoken()"); }
            });
        });
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA}, 1);
        }
    }

    // Shows the last screen fetched from our own server (else the built-in one), then fetches a newer one for next time.
    private void loadScreen() {
        long version = 0;
        try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; }
        catch (PackageManager.NameNotFoundException ignored) { }
        File saved = new File(getFilesDir(), "screen-" + version + ".html");
        String html = null;
        if (saved.exists()) {
            try (Scanner s = new Scanner(saved, "UTF-8")) { html = s.useDelimiter("\\A").next(); }
            catch (Exception ignored) { }
        }
        if (html == null) web.loadUrl("file:///android_asset/index.html");
        else web.loadDataWithBaseURL("file:///android_asset/index.html", html, "text/html", "UTF-8", null);
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(SERVER + "/app-screen").openConnection();
                c.setConnectTimeout(70000);
                c.setReadTimeout(70000);
                if (c.getResponseCode() != 200) return;
                String fresh;
                try (InputStream in = c.getInputStream(); Scanner s = new Scanner(in, "UTF-8")) {
                    fresh = s.useDelimiter("\\A").next();
                }
                if (!fresh.contains("window.onResponse") || !fresh.trim().endsWith("</html>")) return;
                File part = new File(getFilesDir(), "screen.part");
                try (FileOutputStream out = new FileOutputStream(part)) {
                    out.write(fresh.getBytes(StandardCharsets.UTF_8));
                }
                part.renameTo(saved);
            } catch (Exception ignored) { }
        }).start();
    }

    private void js(String code) {
        runOnUiThread(() -> {
            if (web != null) web.evaluateJavascript(code, null);
        });
    }

    private static final int PHOTO = 10, PICK = 11;
    private Uri photo;

    private void openImage(boolean camera) {
        try {
            if (camera) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
                photo = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                        .putExtra(MediaStore.EXTRA_OUTPUT, photo)
                        .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION), PHOTO);
            } else {
                startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), PICK);
            }
        } catch (Exception e) {
            toast("ক্যামেরা বা গ্যালারি খোলা গেল না।");
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PHOTO && request != PICK) return;
        Uri uri = request == PHOTO ? photo : (data == null ? null : data.getData());
        if (uri == null) return;
        boolean temporary = request == PHOTO;
        new Thread(() -> {
            try {
                if (result == RESULT_OK) js("onImage(" + JSONObject.quote(encode(uri)) + ")");
            } catch (Exception e) {
                runOnUiThread(() -> toast("ছবিটা পড়া গেল না।"));
            } finally {
                if (temporary) getContentResolver().delete(uri, null, null);
            }
        }).start();
    }

    // Shrinks to at most 1280px and keeps the camera's rotation.
    private String encode(Uri uri) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, o);
        }
        o.inSampleSize = 1;
        while (Math.max(o.outWidth, o.outHeight) / o.inSampleSize > 1280) o.inSampleSize *= 2;
        o.inJustDecodeBounds = false;
        Bitmap b;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            b = BitmapFactory.decodeStream(in, null, o);
        }
        int turn;
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            turn = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
        }
        Matrix m = new Matrix();
        m.postRotate(turn == 6 ? 90 : turn == 3 ? 180 : turn == 8 ? 270 : 0);
        b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 70, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    private boolean inCall, front = true;
    static MainActivity current;

    void endCall() {
        js("stopAll()");
    }

    private void setCall(boolean on) {
        inCall = on;
        Intent service = new Intent(this, CallService.class);
        if (!on) { stopService(service); return; }
        if (android.os.Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return;
        if (!android.provider.Settings.canDrawOverlays(this)) {
            toast("RONI AI-কে অন্য অ্যাপের ওপরে দেখানোর অনুমতি দাও, তারপর আবার কল শুরু করো।");
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
        }
        if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(service);
        else startService(service);
    }

    @Override
    protected void onResume() {
        super.onResume();
        front = true;
    }

    private class Bridge {
        @JavascriptInterface
        public void status(String text) {
            runOnUiThread(() -> CallService.show(text));
        }

        // Saves generated code into the phone's Download folder.
        @JavascriptInterface
        public void save(String name, String text) {
            runOnUiThread(() -> {
                if (android.os.Build.VERSION.SDK_INT < 29) {
                    toast("এই ফোনে ডাউনলোড চলে না, কপি করো।");
                    return;
                }
                try {
                    android.content.ContentValues v = new android.content.ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    try (OutputStream out = getContentResolver().openOutputStream(uri)) {
                        out.write(text.getBytes(StandardCharsets.UTF_8));
                    }
                    toast("Download ফোল্ডারে রাখা হয়েছে: " + name);
                } catch (Exception e) {
                    toast("ফাইল রাখা গেল না।");
                }
            });
        }

        @JavascriptInterface
        public void call(boolean on) {
            runOnUiThread(() -> setCall(on));
        }

        @JavascriptInterface
        public void pick(boolean camera) {
            runOnUiThread(() -> openImage(camera));
        }

        @JavascriptInterface
        public void send(int id, String path, String body, String pin) {
            new Thread(() -> {
                int status = 0;
                String text = "";
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(SERVER + path).openConnection();
                    c.setConnectTimeout(70000);
                    c.setReadTimeout(70000);
                    c.setRequestMethod("POST");
                    c.setDoOutput(true);
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    c.setRequestProperty("x-app-pin", URLEncoder.encode(pin, "UTF-8").replace("+", "%20"));
                    try (OutputStream out = c.getOutputStream()) {
                        out.write(body.getBytes(StandardCharsets.UTF_8));
                    }
                    status = c.getResponseCode();
                    if (status == 200) {
                        try (InputStream in = c.getInputStream(); Scanner s = new Scanner(in, "UTF-8")) {
                            text = s.useDelimiter("\\A").next();
                        }
                    }
                } catch (Exception e) {
                    status = 0;
                }
                js("onResponse(" + id + "," + status + "," + JSONObject.quote(text) + ")");
            }).start();
        }

        @JavascriptInterface
        public void listen() {
            runOnUiThread(MainActivity.this::startListening);
        }

        @JavascriptInterface
        public void stopListen() {
            runOnUiThread(MainActivity.this::stopListening);
        }

        @JavascriptInterface
        public void play(String audio, String text) {
            runOnUiThread(() -> speak(audio, text));
        }

        // Keeps the phone's own voice close to the chosen character.
        @JavascriptInterface
        public void tone(float pitch) {
            runOnUiThread(() -> { if (tts != null) tts.setPitch(Math.min(pitch, 1f)); });
        }

        @JavascriptInterface
        public void stopVoice() {
            runOnUiThread(MainActivity.this::stopSpeaking);
        }

        @JavascriptInterface
        public void run(String command) {
            runOnUiThread(() -> {
                try {
                    perform(new JSONObject(command));
                } catch (Exception e) {
                    toast("এই কাজটা এই ফোনে খোলা গেল না।");
                }
            });
        }
    }

    private void startListening() {
        stopListening();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            js("onSpeechError(9)");
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            js("onSpeechError(-1)");
            return;
        }
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onResults(Bundle b) {
                String said = first(b);
                if (said.isEmpty()) js("onSpeechError(7)");
                else js("onSpeech(" + JSONObject.quote(said) + ")");
            }
            @Override public void onPartialResults(Bundle b) {
                String said = first(b);
                if (!said.isEmpty()) js("onPartial(" + JSONObject.quote(said) + ")");
            }
            @Override public void onError(int error) { js("onSpeechError(" + error + ")"); }
            @Override public void onRmsChanged(float rms) { js("onLevel(" + (int) rms + ")"); }
            @Override public void onReadyForSpeech(Bundle b) { }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onBufferReceived(byte[] b) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onEvent(int type, Bundle b) { }
        });
        setMuted(true);
        recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "bn-BD")
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true));
    }

    private static String first(Bundle b) {
        ArrayList<String> words = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return words == null || words.isEmpty() ? "" : words.get(0);
    }

    private void stopListening() {
        if (recognizer != null) {
            recognizer.destroy();
            recognizer = null;
        }
        handler.removeCallbacks(unmute);
        handler.postDelayed(unmute, 800);
    }

    // The system recognizer beeps on every restart; silence those streams while listening.
    private void setMuted(boolean on) {
        AudioManager audio = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (on) {
            handler.removeCallbacks(unmute);
            for (int stream : new int[]{AudioManager.STREAM_MUSIC, AudioManager.STREAM_SYSTEM, AudioManager.STREAM_NOTIFICATION}) {
                try {
                    if (audio.isStreamMute(stream) || (!front && stream == AudioManager.STREAM_MUSIC)) continue;
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_MUTE, 0);
                    muted.add(stream);
                } catch (SecurityException ignored) { }
            }
        } else {
            for (int stream : muted) {
                try {
                    audio.adjustStreamVolume(stream, AudioManager.ADJUST_UNMUTE, 0);
                } catch (SecurityException ignored) { }
            }
            muted.clear();
        }
    }

    private void speak(String audio, String text) {
        stopSpeaking();
        handler.removeCallbacks(unmute);
        setMuted(false);
        if (!audio.isEmpty()) {
            try {
                File file = new File(getCacheDir(), "reply.wav");
                try (FileOutputStream out = new FileOutputStream(file)) {
                    out.write(Base64.decode(audio, Base64.DEFAULT));
                }
                player = new MediaPlayer();
                player.setDataSource(file.getPath());
                player.setOnCompletionListener(p -> js("window.onSpoken&&onSpoken()"));
                player.prepare();
                player.start();
                return;
            } catch (Exception ignored) {
                stopSpeaking();
            }
        }
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "reply") != TextToSpeech.SUCCESS) {
            js("window.onSpoken&&onSpoken()");
        }
    }

    private void stopSpeaking() {
        if (player != null) {
            player.release();
            player = null;
        }
        if (tts != null) tts.stop();
    }

    // Calls and messages are only filled in; the user presses the final button.
    private void report(String result) {
        js("onAuto(" + JSONObject.quote(result) + ")");
    }

    private boolean needAccess() {
        if (AutoService.instance != null) return false;
        toast("Accessibility-তে RONI AI চালু করো।");
        startActivity(new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS));
        return true;
    }

    private void perform(JSONObject cmd) {
        String target = cmd.optString("target");
        Intent i = null;
        String action = cmd.optString("action");
        if (action.equals("agent_read")) {
            if (needAccess()) js("onScreen({error:'Accessibility চালু করে আবার বলো।'})");
            else readScreen(10);
            return;
        }
        if (action.equals("agent_do")) {
            String kind = cmd.optString("kind"), result = "অনুমতি নেই";
            if (kind.equals("open_app")) {
                Intent app = findApp(target);
                if (app != null) startActivity(app);
                result = app == null ? "অ্যাপ পাওয়া যায়নি" : "ok";
            } else if (!needAccess()) {
                result = AutoService.instance.act(kind, cmd.optInt("index", -1), cmd.optString("text"));
            }
            js("onActed(" + JSONObject.quote(result) + ")");
            return;
        }
        if (action.matches("home|back|tap|scroll_up|scroll_down|send_now")) {
            if (needAccess()) report("অনুমতি নেই");
            else if (action.equals("send_now")) {
                // The Send button can only be found while Messenger is on screen.
                Intent app = findApp("Messenger");
                if (app != null) startActivity(app);
                AutoService.instance.send(this::report);
            }
            else report(AutoService.instance.command(action, target) ? "done" : "করা গেল না");
            return;
        }
        if (action.equals("messenger") && !target.isEmpty() && !cmd.optString("text").isEmpty()) {
            Intent app = findApp("Messenger");
            if (app == null || needAccess()) { report("মেসেঞ্জার বা অনুমতি নেই"); return; }
            startActivity(app.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK));
            AutoService.instance.compose(target, cmd.optString("text"), this::report);
            return;
        }
        switch (action) {
            case "open_app":
                boolean opened = false;
                try {
                    Intent app = findApp(target);
                    if (app != null) { startActivity(app); opened = true; }
                } catch (Exception ignored) { }
                js("window.onOpened&&onOpened(" + opened + ")");
                return;
            case "messenger":
                i = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_TEXT, cmd.optString("text")).setPackage("com.facebook.orca");
                if (cmd.optString("text").isEmpty()) i = findApp("Messenger");
                else toast(target + " বেছে নিয়ে Send চাপো।");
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
        if (i != null) startActivity(i);
    }

    private void readScreen(int tries) {
        if (AutoService.instance == null) { js("onScreen({error:'Accessibility চালু করে আবার বলো।'})"); return; }
        JSONObject screen = AutoService.instance.screen();
        if (tries > 0 && screen.optString("error").equals("স্ক্রিন পড়তে পারিনি।")) {
            handler.postDelayed(() -> readScreen(tries - 1), 500);
        } else {
            js("onScreen(" + screen + ")");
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

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onPause() {
        front = false;
        // During a call, keep listening and speaking while another app is on screen.
        if (!inCall) {
            stopListening();
            stopSpeaking();
            handler.removeCallbacks(unmute);
            setMuted(false);
            js("window.onPaused&&onPaused()");
        }
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        setCall(false);
        current = null;
        stopListening();
        stopSpeaking();
        if (tts != null) tts.shutdown();
        web.destroy();
        web = null;
        super.onDestroy();
    }
}
