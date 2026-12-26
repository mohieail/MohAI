package com.robot.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.os.BatteryManager;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.speech.RecognizerIntent;
import org.json.JSONObject;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.*;
import android.widget.Toast;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final String HOST = "app.local";
    private static final int PICK = 1, SAVE = 2, VOICE = 3, SCREEN = 5;
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private String pending;

    // نافذة محادثة صغيرة تظهر فوق التطبيق المفتوح
    public static class Quick extends MainActivity {
        @Override
        protected void onCreate(Bundle state) {
            super.onCreate(state);
            getWindow().setLayout(-1, (int) (getResources().getDisplayMetrics().heightPixels * 0.65));
            getWindow().setGravity(android.view.Gravity.BOTTOM);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        showTab(intent.getStringExtra("tab"));
    }

    private void showTab(String tab) {
        if ("set".equals(tab)) web.evaluateJavascript("document.querySelector('[data-t=set]').click()", null);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        web.setFitsSystemWindows(true);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.addJavascriptInterface(this, "Android");
        web.setWebViewClient(new WebViewClient() {
            // ملفات التطبيق تُقرأ من داخله، فتعمل دون إنترنت
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (!HOST.equals(r.getUrl().getHost())) return null;
                String file = r.getUrl().getPath().substring(1);
                String type = file.endsWith(".html") ? "text/html" : file.endsWith(".svg") ? "image/svg+xml"
                        : file.endsWith(".js") ? "text/javascript" : "application/json";
                try {
                    return new WebResourceResponse(type, "UTF-8", getAssets().open(file));
                } catch (IOException e) {
                    return new WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", null, null);
                }
            }
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return !HOST.equals(r.getUrl().getHost());
            }
            @Override
            public void onPageFinished(WebView v, String url) {
                // الشاشة الرئيسية تظهر في التطبيق الكامل، بينما نافذة الروبوت تفتح المحادثة مباشرة.
                String startup = MainActivity.this instanceof Quick
                        ? "document.getElementById('panel').hidden=false;" : "";
                v.evaluateJavascript(startup
                        + "document.getElementById('save').onclick=()=>Android.save(fileName,cleaned);", null);
                showTab(getIntent().getStringExtra("tab"));
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest r) {
                String mic = android.Manifest.permission.RECORD_AUDIO;
                if (HOST.equals(r.getOrigin().getHost())
                        && checkSelfPermission(mic) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                } else {
                    r.deny();
                    requestPermissions(new String[]{mic}, 4);
                }
            }
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> callback, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = callback;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
                        .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, p.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                startActivityForResult(i, PICK);
                return true;
            }
        });
        setContentView(web);
        web.loadUrl("https://" + HOST + "/index.html");
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "اسمح بالظهور فوق التطبيقات ليظهر الروبوت", Toast.LENGTH_LONG).show();
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
        }
    }

    @Override
    public void onBackPressed() {
        // نافذة المحادثة العائمة تُغلق بزر الرجوع، أما التطبيق الكامل فيعود إلى الرئيسية.
        if (this instanceof Quick) {
            finish();
            return;
        }
        if (web == null) {
            super.onBackPressed();
            return;
        }
        web.evaluateJavascript(
                "(function(){var p=document.getElementById('panel');if(p&&!p.hidden){p.hidden=true;return true;}return false;})()",
                value -> {
                    if (!"true".equals(value)) MainActivity.super.onBackPressed();
                });
    }

    @Override
    protected void onResume() {
        super.onResume();
        BubbleService.setHidden(true);
        boolean robotVisible = getSharedPreferences("look", MODE_PRIVATE).getBoolean("robot_visible", true);
        if (robotVisible && Settings.canDrawOverlays(this)) startForegroundService(new Intent(this, BubbleService.class));
    }

    @Override
    protected void onPause() {
        super.onPause();
        BubbleService.setHidden(false);
    }

    @JavascriptInterface
    public String battery() {
        BatteryManager b = getSystemService(BatteryManager.class);
        return "نسبة البطارية " + b.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) + "%"
                + (b.isCharging() ? "، والجهاز يشحن الآن." : ".");
    }

    @JavascriptInterface
    public void close() {
        runOnUiThread(() -> {
            if (this instanceof Quick) finish();
            else moveTaskToBack(true);
        });
    }

    @JavascriptInterface
    public void speak(String text) {
        runOnUiThread(() -> BubbleService.speak(text));
    }

    @JavascriptInterface
    public void setLook(String classes, String style, int size, String mode, String path) {
        getSharedPreferences("look", MODE_PRIVATE).edit()
                .putString("classes", classes.replaceAll("[^a-z ]", ""))
                .putString("style", style.replaceAll("[^a-z0-9#:;-]", ""))
                .putInt("size", Math.max(60, Math.min(size, 180)))
                .putString("mode", mode).putString("path", path.replaceAll("[^0-9.,;]", "")).apply();
        runOnUiThread(BubbleService::refresh);
    }

    @JavascriptInterface
    public void robot(boolean visible) {
        getSharedPreferences("look", MODE_PRIVATE).edit().putBoolean("robot_visible", visible).apply();
        Intent service = new Intent(this, BubbleService.class);
        if (visible && Settings.canDrawOverlays(this)) startForegroundService(service);
        else stopService(service);
    }

    @JavascriptInterface
    public void screen() {
        runOnUiThread(() -> {
            if (BubbleService.Recorder.running != null) {
                stopService(new Intent(this, BubbleService.Recorder.class));
                return;
            }
            String mic = android.Manifest.permission.RECORD_AUDIO;
            if (checkSelfPermission(mic) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                String[] needed = android.os.Build.VERSION.SDK_INT >= 33
                        ? new String[]{mic, android.Manifest.permission.POST_NOTIFICATIONS} : new String[]{mic};
                requestPermissions(needed, 4);
                Toast.makeText(this, "اسمح ثم اضغط زر التسجيل مرة أخرى", Toast.LENGTH_LONG).show();
                return;
            }
            startActivityForResult(getSystemService(android.media.projection.MediaProjectionManager.class)
                    .createScreenCaptureIntent(), SCREEN);
        });
    }

    @JavascriptInterface
    public void setVoice(float rate, float pitch) {
        getSharedPreferences("look", MODE_PRIVATE).edit().putFloat("rate", rate).putFloat("pitch", pitch).apply();
    }

    @JavascriptInterface
    public void alarm(int hour, int minute) {
        open(new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour)
                .putExtra(AlarmClock.EXTRA_MINUTES, minute));
    }

    @JavascriptInterface
    public void event(String title, String millis) {
        open(new Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI)
                .putExtra(CalendarContract.Events.TITLE, title)
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, Long.parseLong(millis)));
    }

    private void open(Intent intent) {
        runOnUiThread(() -> {
            try {
                startActivity(intent);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "لا يوجد تطبيق مناسب", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @JavascriptInterface
    public void listen() {
        runOnUiThread(() -> {
            try {
                startActivityForResult(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM), VOICE);
            } catch (ActivityNotFoundException e) {
                Toast.makeText(this, "الإدخال الصوتي غير متوفر", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @JavascriptInterface
    public void save(String name, String text) {
        runOnUiThread(() -> {
            pending = text;
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).setType("application/octet-stream")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE, "clean-" + name), SAVE);
        });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        boolean ok = result == RESULT_OK && data != null;
        if (request == SCREEN && ok) {
            startForegroundService(new Intent(this, BubbleService.Recorder.class)
                    .putExtra("code", result).putExtra("data", data));
            close();
        } else if (request == VOICE && ok) {
            java.util.ArrayList<String> said = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (said != null && !said.isEmpty())
                web.evaluateJavascript("voice=true;setQuestion(" + JSONObject.quote(said.get(0)) + ")", null);
        } else if (request == PICK && picker != null) {
            Uri[] uris = null;
            if (ok && data.getClipData() != null) {
                uris = new Uri[data.getClipData().getItemCount()];
                for (int i = 0; i < uris.length; i++) uris[i] = data.getClipData().getItemAt(i).getUri();
            } else if (ok && data.getData() != null) {
                uris = new Uri[]{data.getData()};
            }
            picker.onReceiveValue(uris);
            picker = null;
        } else if (request == SAVE && ok && pending != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                out.write(pending.getBytes(StandardCharsets.UTF_8));
            } catch (IOException e) {
                Toast.makeText(this, "تعذر الحفظ", Toast.LENGTH_SHORT).show();
            }
        }
    }
}
