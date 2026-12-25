package com.mera.assistant;

import android.accessibilityservice.AccessibilityService;
import android.app.*;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.hardware.camera2.CameraManager;
import android.media.*;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.*;
import android.provider.AlarmClock;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.StorageService;

public class ListenService extends Service {
    static final String WORDS = "friday,hey,hello,open,please,the,turn,my,torch,flash light,light,"
            + "on,off,volume,brightness,up,down,increase,decrease,wi fi,blue tooth,screen shot,back,"
            + "home,scroll,message,search,send,cancel,snap chat,you tube,what's up,instant gram,call,"
            + "data,type,english,remember,memory,forget,battery,time,saver,papa,mummy,bhai,alarm,"
            + "timer,minutes,seconds,morning,evening,night,zero,one,two,three,four,five,six,seven,"
            + "eight,nine,ten,eleven,twelve,thirteen,fourteen,fifteen,sixteen,seventeen,eighteen,"
            + "nineteen,twenty,thirty,forty,fifty";
    static final List<String> ONES = Arrays.asList(("zero one two three four five six seven "
            + "eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen "
            + "eighteen nineteen").split(" "));
    static final List<String> TENS = Arrays.asList("twenty", "thirty", "forty", "fifty");

    final Handler main = new Handler(Looper.getMainLooper());
    final ToneGenerator tone = new ToneGenerator(AudioManager.STREAM_MUSIC, 80);
    volatile boolean running;
    volatile long confirmUntil;
    TextToSpeech tts;
    Model english, hindi;
    PowerManager.WakeLock lock;
    SharedPreferences prefs;
    String mode = "";

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "stop".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("a", "Friday", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, "a")
                .setContentTitle("Friday chalu hai (band karne ko tap karo)")
                .setSmallIcon(android.R.drawable.ic_btn_speak_now)
                .setContentIntent(PendingIntent.getService(this, 0,
                        new Intent(this, ListenService.class).setAction("stop"),
                        PendingIntent.FLAG_UPDATE_CURRENT))
                .build());
        if (running) return START_STICKY;
        running = true;
        prefs = getSharedPreferences("friday", MODE_PRIVATE);
        tts = new TextToSpeech(this, status -> {});
        lock = getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "friday:listen");
        StorageService.unpack(this, "model", "model", en ->
                StorageService.unpack(this, "hi", "hi", hi -> {
                    english = en;
                    hindi = hi;
                    new Thread(this::loop).start();
                }, error -> show("Model error")),
                error -> say("Model error"));
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        if (tts != null) tts.shutdown();
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }

    void say(String text) {
        main.post(() -> {
            Toast.makeText(this, text, Toast.LENGTH_LONG).show();
            if (tts == null) return;
            boolean devanagari = text.matches("(?s).*[\\u0900-\\u097F].*");
            tts.setLanguage(new Locale(devanagari ? "hi" : "en", "IN"));
            tts.speak(text, TextToSpeech.QUEUE_ADD, null, "f");
        });
    }

    void show(String text) {
        main.post(() -> Toast.makeText(this, text, Toast.LENGTH_SHORT).show());
    }

    static String read(String json, String key) throws Exception {
        return new JSONObject(json).optString(key).replace("[unk]", "").trim();
    }

    static void add(StringBuilder builder, String name) {
        String normalized = name.replaceAll("([a-z])([A-Z])", "$1 $2")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z ]", " ").trim();
        if (!normalized.isEmpty()) builder.append(",\"").append(normalized).append("\"");
    }

    List<ResolveInfo> apps() {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        return getPackageManager().queryIntentActivities(query, 0);
    }

    String grammar() {
        StringBuilder builder = new StringBuilder("[\"[unk]\"");
        for (String word : WORDS.split(",")) builder.append(",\"").append(word).append("\"");
        for (ResolveInfo app : apps()) {
            add(builder, app.loadLabel(getPackageManager()).toString());
        }
        try (Cursor cursor = getContentResolver().query(Phone.CONTENT_URI,
                new String[]{Phone.DISPLAY_NAME}, null, null, null)) {
            while (cursor != null && cursor.moveToNext()) {
                add(builder, String.valueOf(cursor.getString(0)));
            }
        } catch (SecurityException error) {
            show("Contacts permission nahi hai");
        }
        return builder.append("]").toString();
    }

    void loop() {
        AudioRecord mic = null;
        try {
            Recognizer commands = new Recognizer(english, 16000.0f, grammar());
            Recognizer englishDictation = new Recognizer(english, 16000.0f);
            Recognizer hindiDictation = new Recognizer(hindi, 16000.0f);
            Recognizer dictation = hindiDictation;
            mic = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000,
                    AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, 64000);
            PowerManager power = getSystemService(PowerManager.class);
            short[] buffer = new short[1600];
            long awake = 0, heard = 0;
            boolean writing = false, recording = false;
            String message = "", last = "";
            say("Friday ready");
            while (running) {
                if (prefs.getBoolean("saver", false) && !power.isInteractive()) {
                    if (recording) {
                        mic.stop();
                        recording = false;
                        writing = false;
                        commands.reset();
                    }
                    if (lock.isHeld()) lock.release();
                    Thread.sleep(500);
                    continue;
                }
                if (!recording) {
                    mic.startRecording();
                    recording = true;
                }
                if (!lock.isHeld()) lock.acquire();
                int count = mic.read(buffer, 0, buffer.length);
                if (count <= 0) break;
                long now = System.currentTimeMillis();
                if (tts.isSpeaking()) {
                    heard = now;
                    if (!writing) commands.reset();
                    continue;
                }
                for (int i = 0; i < count; i++) {
                    buffer[i] = (short) Math.max(-32768, Math.min(32767, buffer[i] * 3));
                }
                Recognizer recognizer = writing ? dictation : commands;
                boolean end = recognizer.acceptWaveForm(buffer, count);
                String text = end ? read(recognizer.getResult(), "text") : "";
                if (writing) {
                    String partial = end ? "" : read(recognizer.getPartialResult(), "partial");
                    if (!text.isEmpty()) {
                        message += " " + text;
                        heard = now;
                    }
                    if (!partial.isEmpty() && !partial.equals(last)) heard = now;
                    last = partial;
                    if (now - heard > (message.isEmpty() && partial.isEmpty() ? 8000 : 2500)) {
                        String complete = (message + " " + read(dictation.getFinalResult(), "text"))
                                .trim();
                        writing = false;
                        commands.reset();
                        if (!complete.isEmpty()) main.post(() -> deliver(complete));
                    }
                    continue;
                }
                if (text.isEmpty()) continue;
                if (now < confirmUntil) {
                    if (text.contains("cancel")) {
                        confirmUntil = 0;
                        say("Cancelled");
                        continue;
                    }
                    if (text.equals("send")) {
                        confirmUntil = 0;
                        main.post(() -> run("send"));
                        continue;
                    }
                }
                if (text.contains("friday") || text.contains("hello")) {
                    awake = now + 12000;
                    text = text.replaceAll("\\b(friday|hello|hey)\\b", "").trim();
                    tone.startTone(ToneGenerator.TONE_PROP_BEEP);
                }
                if (text.isEmpty() || now > awake) continue;
                awake = 0;
                String command = text.replaceAll("\\b(please|the|turn|my)\\b", "")
                        .replaceAll(" +", " ").trim();
                if (command.isEmpty()) continue;
                show("Suna: " + command);
                if (!command.startsWith("open") && !command.contains("forget")
                        && (command.contains("message") || command.contains("search")
                        || command.equals("type") || command.endsWith("remember"))) {
                    mode = command;
                    writing = true;
                    message = "";
                    last = "";
                    heard = now;
                    dictation = command.contains("english") || command.contains("search")
                            ? englishDictation : hindiDictation;
                    dictation.reset();
                    say("Speak now");
                } else {
                    String captured = command;
                    main.post(() -> run(captured));
                }
            }
            commands.close();
            englishDictation.close();
            hindiDictation.close();
        } catch (Exception error) {
            show("Error: " + error.getMessage());
        } finally {
            if (mic != null) mic.release();
        }
    }

    void start(Intent intent) {
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception error) {
            say("Not possible");
        }
    }

    void deliver(String text) {
        if (mode.endsWith("remember")) {
            prefs.edit().putString("memory", prefs.getString("memory", "") + text + "\n").apply();
            say("I will remember");
            return;
        }
        if (mode.equals("type")) {
            say(ControlService.me != null && ControlService.me.type(text)
                    ? "Typed" : "Tap the text box first");
            return;
        }
        if (mode.contains("search")) {
            start(new Intent(Intent.ACTION_SEARCH)
                    .setPackage("com.google.android.youtube").putExtra("query", text));
            return;
        }
        Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                .putExtra(Intent.EXTRA_TEXT, text);
        if (mode.contains("snap")) {
            start(share.setPackage("com.snapchat.android"));
            return;
        }
        String contact = mode.replaceAll("\\b(message|send|english)\\b", "")
                .replace("what's up", "").trim();
        String phone = number(contact);
        if (phone == null) {
            say("Contact not found");
            start(share.setPackage("com.whatsapp"));
            return;
        }
        start(new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://wa.me/" + phone + "?text=" + Uri.encode(text)))
                .setPackage("com.whatsapp"));
        main.postDelayed(() -> {
            if (ControlService.me == null) {
                say("Accessibility is off. Please press send");
                return;
            }
            confirmUntil = System.currentTimeMillis() + 15000;
            say("Say send or cancel");
        }, 1500);
    }

    String number(String name) {
        if (name.isEmpty()) return null;
        try (Cursor cursor = getContentResolver().query(Phone.CONTENT_URI,
                new String[]{Phone.NUMBER}, Phone.DISPLAY_NAME + " LIKE ?",
                new String[]{name + "%"}, "length(display_name)")) {
            if (cursor == null || !cursor.moveToFirst()) return null;
            String digits = cursor.getString(0).replaceAll("\\D", "");
            if (digits.length() == 11 && digits.startsWith("0")) digits = digits.substring(1);
            return digits.length() == 10 ? "91" + digits : digits;
        } catch (SecurityException error) {
            return null;
        }
    }

    static List<Integer> numbers(String text) {
        List<Integer> result = new ArrayList<>();
        boolean tens = false;
        for (String word : text.split(" ")) {
            int one = ONES.indexOf(word);
            int ten = TENS.indexOf(word);
            if (ten >= 0) {
                result.add(20 + ten * 10);
                tens = true;
                continue;
            }
            if (one >= 0) {
                if (tens && one >= 1 && one <= 9) {
                    result.set(result.size() - 1, result.get(result.size() - 1) + one);
                } else {
                    result.add(one);
                }
            }
            tens = false;
        }
        return result;
    }

    static boolean lower(String text) {
        return text.contains("down") || text.contains("decrease");
    }

    void run(String text) {
        List<Integer> parsedNumbers = numbers(text);
        if (text.equals("send")) {
            say(ControlService.me != null && ControlService.me.press()
                    ? "Sent" : "Please press send");
        } else if (text.startsWith("open")) {
            if (text.contains("wi fi")) start(new Intent(Settings.ACTION_WIFI_SETTINGS));
            else if (text.contains("blue tooth")) start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            else open(text);
        } else if (text.startsWith("call")) {
            String phone = number(text.replace("call", "").trim());
            if (phone == null) say("Contact not found");
            else start(new Intent(Intent.ACTION_CALL,
                    Uri.parse("tel:" + (phone.length() > 10 ? "+" : "") + phone)));
        } else if (text.contains("forget")) {
            prefs.edit().remove("memory").apply();
            say("Memory cleared");
        } else if (text.contains("memory")) {
            String memory = prefs.getString("memory", "");
            say(memory.isEmpty() ? "Memory is empty" : memory);
        } else if (text.contains("saver")) {
            boolean enabled = !text.contains("off");
            prefs.edit().putBoolean("saver", enabled).apply();
            say(enabled ? "Saver on. I listen only when screen is on" : "Saver off");
        } else if (text.contains("battery")) {
            Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                say("Battery " + battery.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100
                        / battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100) + " percent");
            }
        } else if (text.contains("wi fi")) {
            if (text.endsWith("on") || text.endsWith("off")) {
                ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE))
                        .setWifiEnabled(text.endsWith("on"));
                say("Okay");
            } else {
                start(new Intent(Settings.ACTION_WIFI_SETTINGS));
            }
        } else if (text.contains("blue tooth")) {
            start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        } else if (text.contains("data")) {
            start(new Intent(Settings.ACTION_DATA_ROAMING_SETTINGS));
        } else if (text.contains("screen shot") || text.contains("scroll")
                || text.equals("back") || text.equals("home")) {
            gesture(text);
        } else if (text.contains("torch") || text.matches(".*\\blight\\b.*")) {
            torch(!text.contains("off"));
        } else if (text.contains("volume")) {
            volume(lower(text));
        } else if (text.contains("brightness")) {
            brightness(lower(text));
        } else if (text.contains("alarm")) {
            if (parsedNumbers.isEmpty()) { say("Tell me the time"); return; }
            int hour = parsedNumbers.get(0);
            int minute = parsedNumbers.size() > 1 ? parsedNumbers.get(1) : 0;
            if ((text.contains("evening") || text.contains("night")) && hour < 12) hour += 12;
            if (hour > 23 || minute > 59) { say("Wrong time"); return; }
            start(new Intent(AlarmClock.ACTION_SET_ALARM)
                    .putExtra(AlarmClock.EXTRA_HOUR, hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, minute)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true));
            say("Alarm set");
        } else if (text.contains("timer")) {
            if (parsedNumbers.isEmpty()) { say("Tell me how long"); return; }
            start(new Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH,
                            text.contains("seconds") ? parsedNumbers.get(0) : parsedNumbers.get(0) * 60)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true));
        } else if (text.contains("time")) {
            say("Time is " + new SimpleDateFormat("h:mm a", Locale.US).format(new Date()));
        } else {
            open(text);
        }
    }

    void volume(boolean down) {
        AudioManager manager = (AudioManager) getSystemService(AUDIO_SERVICE);
        for (int i = 0; i < 3; i++) {
            manager.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    down ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_RAISE,
                    AudioManager.FLAG_SHOW_UI);
        }
    }

    void brightness(boolean down) {
        if (!Settings.System.canWrite(this)) {
            say("Allow modify settings first");
            return;
        }
        int current = Settings.System.getInt(getContentResolver(),
                Settings.System.SCREEN_BRIGHTNESS, 128);
        Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
        Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS,
                Math.max(10, Math.min(255, current + (down ? -60 : 60))));
    }

    void torch(boolean enabled) {
        try {
            CameraManager camera = (CameraManager) getSystemService(CAMERA_SERVICE);
            camera.setTorchMode(camera.getCameraIdList()[0], enabled);
        } catch (Exception error) {
            say("Torch failed");
        }
    }

    void gesture(String text) {
        ControlService control = ControlService.me;
        if (control == null) { say("Turn on accessibility"); return; }
        if (text.contains("screen shot")) {
            if (Build.VERSION.SDK_INT >= 28) {
                main.postDelayed(() -> control.performGlobalAction(
                        AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT), 2000);
            } else {
                say("Screenshot not supported on this phone");
            }
        } else if (text.contains("scroll")) {
            control.scroll(!text.contains("up"));
        } else {
            control.performGlobalAction(text.contains("back")
                    ? AccessibilityService.GLOBAL_ACTION_BACK
                    : AccessibilityService.GLOBAL_ACTION_HOME);
        }
    }

    static String clean(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    void open(String said) {
        String command = clean(said).replace("whatsup", "whatsapp");
        if (command.contains("instant")) command = "instagram";
        PackageManager manager = getPackageManager();
        String bestPackage = null;
        int bestLength = 1;
        for (ResolveInfo app : apps()) {
            String appName = clean(app.loadLabel(manager).toString());
            if (appName.length() > bestLength && command.contains(appName)) {
                bestPackage = app.activityInfo.packageName;
                bestLength = appName.length();
            }
        }
        if (bestPackage != null) start(manager.getLaunchIntentForPackage(bestPackage));
        else say("I did not understand");
    }
}
