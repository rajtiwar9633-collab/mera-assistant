}

String number(String name) {
    if (name.isEmpty()) return null;
    try (android.database.Cursor c = getContentResolver().query(Phone.CONTENT_URI,
            new String[]{Phone.NUMBER}, Phone.DISPLAY_NAME + " LIKE ?",
            new String[]{name + "%"}, "length(display_name)")) {
        if (c == null || !c.moveToFirst()) return null;
        String d = c.getString(0).replaceAll("\\D", "");
        if (d.length() == 11 && d.startsWith("0")) d = d.substring(1);
        return d.length() == 10 ? "91" + d : d;
    } catch (SecurityException e) { return null; }
}

static List<Integer> numbers(String s) {
    List<Integer> out = new ArrayList<>();
    boolean tens = false;
    for (String w : s.split(" ")) {
        int one = ONES.indexOf(w), ten = TENS.indexOf(w);
        if (ten >= 0) { out.add(20 + ten * 10); tens = true; continue; }
        if (one >= 0) {
            if (tens && one >= 1 && one <= 9)
                out.set(out.size() - 1, out.get(out.size() - 1) + one);
            else out.add(one);
        }
        tens = false;
    }
    return out;
}

static boolean lower(String s) { return s.contains("down") || s.contains("decrease"); }

void volume(boolean down) {
    AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
    for (int i = 0; i < 3; i++)
        am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                down ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_RAISE,
                AudioManager.FLAG_SHOW_UI);
}

void brightness(boolean down) {
    if (!Settings.System.canWrite(this)) { say("Allow modify settings first"); return; }
    int now = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 128);
    Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, 0);
    Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS,
            Math.max(10, Math.min(255, now + (down ? -60 : 60))));
}

void torch(boolean on) {
    try {
        CameraManager c = (CameraManager) getSystemService(CAMERA_SERVICE);
        c.setTorchMode(c.getCameraIdList()[0], on);
    } catch (Exception e) { say("Torch failed"); }
}

void gesture(String s) {
    Control c = Control.me;
    if (c == null) { say("Turn on accessibility"); return; }
    if (s.contains("screen shot")) {
        if (Build.VERSION.SDK_INT >= 28)
            main.postDelayed(() -> c.performGlobalAction(
                    AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT), 2000);
        else say("Screenshot not supported on this phone");
    } else if (s.contains("scroll")) {
        c.scroll(!s.contains("up"));
    } else {
        c.performGlobalAction(s.contains("back")
                ? AccessibilityService.GLOBAL_ACTION_BACK
                : AccessibilityService.GLOBAL_ACTION_HOME);
    }
}

void run(String s) {
    List<Integer> n = numbers(s);
    if (s.contains("wi fi")) start(new Intent(Settings.ACTION_WIFI_SETTINGS));
    else if (s.contains("blue tooth")) start(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
    else if (s.startsWith("open")) open(s);
    else if (s.contains("screen shot") || s.contains("scroll")
            || s.equals("back") || s.equals("home")) gesture(s);
    else if (s.contains("torch") || s.contains("flash")) torch(!s.contains("off"));
    else if (s.contains("volume")) volume(lower(s));
    else if (s.contains("brightness")) brightness(lower(s));
    else if (s.contains("alarm")) {
        if (n.isEmpty()) { say("Tell me the time"); return; }
        int h = n.get(0), m = n.size() > 1 ? n.get(1) : 0;
        if ((s.contains("evening") || s.contains("night")) && h < 12) h += 12;
        if (h > 23 || m > 59) { say("Wrong time"); return; }
        start(new Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, h)
                .putExtra(AlarmClock.EXTRA_MINUTES, m)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true));
        say("Alarm set");
    } else if (s.contains("timer")) {
        if (n.isEmpty()) { say("Tell me how long"); return; }
        start(new Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH,
                        s.contains("seconds") ? n.get(0) : n.get(0) * 60)
                .putExtra(AlarmClock.EXTRA_SKIP_UI, true));
    } else open(s);
}

static String clean(String s) { return s.toLowerCase().replaceAll("[^\\p{L}\\p{N}]", ""); }

void open(String said) {
    String c = clean(said).replace("whatsup", "whatsapp");
    if (c.contains("instant")) c = "instagram";
    PackageManager pm = getPackageManager();
    Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
    String best = null;
    int len = 1;
    for (ResolveInfo app : pm.queryIntentActivities(q, 0)) {
        String name = clean(app.loadLabel(pm).toString());
        if (name.length() > len && c.contains(name)) {
            best = app.activityInfo.packageName;
            len = name.length();
        }
    }
    if (best != null) start(pm.getLaunchIntentForPackage(best));
    else say("I did not understand");
}
}
