package com.xiao.safecamvideo24;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.net.Inet4Address;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private static final int REQ = 44;

    private TextView status;
    private EditText pinInput;
    private EditText portInput;
    private CheckBox videoRecordingCheck;
    private EditText segmentMinutesInput;
    private EditText retentionHoursInput;
    private EditText maxStorageInput;
    private CheckBox autoStartCheck;
    private CheckBox torchCheck;
    private CheckBox previewNightCheck;
    private CheckBox previewGrayCheck;
    private EditText previewBrightnessInput;
    private EditText previewContrastInput;
    private EditText qualityInput;

    private final int bg = Color.rgb(7, 13, 28);
    private final int card = Color.rgb(17, 24, 39);
    private final int text = Color.rgb(248, 250, 252);
    private final int muted = Color.rgb(148, 163, 184);
    private final int blue = Color.rgb(37, 99, 235);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(bg);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(24), dp(18), dp(24));
        scroll.addView(root);

        root.addView(heroCard());

        pinInput = input("访问 PIN，至少 4 位", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        portInput = input("端口，例如 8080", InputType.TYPE_CLASS_NUMBER);
        videoRecordingCheck = checkbox("开启 MP4 分段录像");
        segmentMinutesInput = input("每段视频分钟数，建议 5-10", InputType.TYPE_CLASS_NUMBER);
        retentionHoursInput = input("保留小时数，例如 72 / 168 / 720", InputType.TYPE_CLASS_NUMBER);
        maxStorageInput = input("最大占用空间 MB，例如 60000 / 100000", InputType.TYPE_CLASS_NUMBER);
        qualityInput = input("视频质量：SD / HD / FHD", InputType.TYPE_CLASS_TEXT);
        autoStartCheck = checkbox("开机后自动启动监控服务");
        torchCheck = checkbox("远程打开手电筒补光");
        previewNightCheck = checkbox("实时预览低光增强，不影响 MP4 原始录像");
        previewGrayCheck = checkbox("实时预览黑白增强，不影响 MP4 原始录像");
        previewBrightnessInput = input("实时预览提亮 0-100", InputType.TYPE_CLASS_NUMBER);
        previewContrastInput = input("实时预览对比 0-100", InputType.TYPE_CLASS_NUMBER);

        LinearLayout settingsCard = cardLayout();
        settingsCard.addView(sectionTitle("MP4 录像设置"));
        settingsCard.addView(label("PIN"));
        settingsCard.addView(pinInput);
        settingsCard.addView(label("端口"));
        settingsCard.addView(portInput);
        settingsCard.addView(videoRecordingCheck);
        settingsCard.addView(label("视频质量"));
        settingsCard.addView(qualityInput);
        settingsCard.addView(label("每段视频时长"));
        settingsCard.addView(segmentMinutesInput);
        settingsCard.addView(label("保留时间"));
        settingsCard.addView(retentionHoursInput);
        settingsCard.addView(label("最大存储空间"));
        settingsCard.addView(maxStorageInput);
        settingsCard.addView(torchCheck);
        settingsCard.addView(autoStartCheck);
        root.addView(settingsCard);

        LinearLayout previewCard = cardLayout();
        previewCard.addView(sectionTitle("实时预览增强"));
        previewCard.addView(previewNightCheck);
        previewCard.addView(previewGrayCheck);
        previewCard.addView(label("提亮强度"));
        previewCard.addView(previewBrightnessInput);
        previewCard.addView(label("对比增强"));
        previewCard.addView(previewContrastInput);
        root.addView(previewCard);

        LinearLayout buttons = cardLayout();
        Button save = primaryButton("保存设置");
        Button start = primaryButton("START CAMERA SERVER");
        Button stop = ghostButton("STOP");
        Button battery = ghostButton("打开电池设置，关闭省电限制");

        buttons.addView(save);
        buttons.addView(start);
        buttons.addView(stop);
        buttons.addView(battery);
        root.addView(buttons);

        LinearLayout statusCard = cardLayout();
        statusCard.addView(sectionTitle("访问地址"));
        status = new TextView(this);
        status.setTextColor(muted);
        status.setTextSize(15);
        status.setLineSpacing(0, 1.15f);
        statusCard.addView(status);
        root.addView(statusCard);

        setContentView(scroll);
        loadSettingsToUi();
        updateStatus();

        save.setOnClickListener(v -> {
            saveSettings();
            updateStatus();
        });

        start.setOnClickListener(v -> {
            saveSettings();
            if (!hasPermissions()) {
                requestNeededPermissions();
                return;
            }
            startServiceNow();
        });

        stop.setOnClickListener(v -> {
            Intent i = new Intent(this, CameraStreamService.class);
            i.setAction(CameraStreamService.ACTION_STOP);
            startService(i);
            status.setText("已发送停止指令。");
        });

        battery.setOnClickListener(v -> {
            try {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            } catch (Exception ignored) {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            }
        });
    }

    private LinearLayout heroCard() {
        LinearLayout h = cardLayout();
        GradientDrawable g = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{Color.rgb(30, 64, 175), Color.rgb(8, 145, 178)}
        );
        g.setCornerRadius(dp(26));
        h.setBackground(g);

        TextView title = new TextView(this);
        title.setText("SafeCam Video 24");
        title.setTextColor(Color.WHITE);
        title.setTextSize(30);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        h.addView(title);

        TextView sub = new TextView(this);
        sub.setText("实时预览 · MP4分段录像 · 远程回放 · 循环覆盖");
        sub.setTextColor(Color.rgb(219, 234, 254));
        sub.setTextSize(15);
        sub.setPadding(0, dp(6), 0, 0);
        h.addView(sub);
        return h;
    }

    private LinearLayout cardLayout() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(16), dp(16), dp(16));

        GradientDrawable gd = new GradientDrawable();
        gd.setColor(card);
        gd.setCornerRadius(dp(22));
        gd.setStroke(dp(1), Color.rgb(31, 41, 55));
        l.setBackground(gd);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, dp(14));
        l.setLayoutParams(lp);
        return l;
    }

    private TextView sectionTitle(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(text);
        t.setTextSize(19);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, 0, 0, dp(10));
        return t;
    }

    private TextView label(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextColor(muted);
        t.setTextSize(14);
        t.setPadding(0, dp(10), 0, dp(4));
        return t;
    }

    private EditText input(String hint, int type) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(Color.rgb(100, 116, 139));
        e.setTextColor(text);
        e.setTextSize(16);
        e.setInputType(type);
        e.setSingleLine(true);
        e.setPadding(dp(12), dp(10), dp(12), dp(10));

        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.rgb(2, 6, 23));
        gd.setCornerRadius(dp(14));
        gd.setStroke(dp(1), Color.rgb(51, 65, 85));
        e.setBackground(gd);
        return e;
    }

    private CheckBox checkbox(String s) {
        CheckBox c = new CheckBox(this);
        c.setText(s);
        c.setTextColor(text);
        c.setTextSize(15);
        c.setPadding(0, dp(8), 0, dp(4));
        return c;
    }

    private Button primaryButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(Color.WHITE);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{blue, Color.rgb(6, 182, 212)});
        gd.setCornerRadius(dp(16));
        b.setBackground(gd);
        b.setPadding(0, dp(10), 0, dp(10));
        return withButtonMargin(b);
    }

    private Button ghostButton(String s) {
        Button b = new Button(this);
        b.setText(s);
        b.setTextColor(text);
        b.setTextSize(15);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.rgb(30, 41, 59));
        gd.setCornerRadius(dp(16));
        gd.setStroke(dp(1), Color.rgb(51, 65, 85));
        b.setBackground(gd);
        b.setPadding(0, dp(10), 0, dp(10));
        return withButtonMargin(b);
    }

    private Button withButtonMargin(Button b) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(5), 0, dp(5));
        b.setLayoutParams(lp);
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void loadSettingsToUi() {
        pinInput.setText(AppSettings.pin(this));
        portInput.setText(String.valueOf(AppSettings.port(this)));
        videoRecordingCheck.setChecked(AppSettings.videoRecording(this));
        segmentMinutesInput.setText(String.valueOf(AppSettings.segmentMinutes(this)));
        retentionHoursInput.setText(String.valueOf(AppSettings.retentionHours(this)));
        maxStorageInput.setText(String.valueOf(AppSettings.maxStorageMb(this)));
        qualityInput.setText(AppSettings.videoQuality(this));
        autoStartCheck.setChecked(AppSettings.autoStart(this));
        torchCheck.setChecked(AppSettings.torchEnabled(this));
        previewNightCheck.setChecked(AppSettings.previewNight(this));
        previewGrayCheck.setChecked(AppSettings.previewGray(this));
        previewBrightnessInput.setText(String.valueOf(AppSettings.previewBrightness(this)));
        previewContrastInput.setText(String.valueOf(AppSettings.previewContrast(this)));
    }

    private void saveSettings() {
        String pin = pinInput.getText().toString().trim();
        if (pin.length() < 4) pin = "123456";

        int port = parseInt(portInput.getText().toString(), 8080);
        int seg = parseInt(segmentMinutesInput.getText().toString(), 5);
        int hours = parseInt(retentionHoursInput.getText().toString(), 72);
        int mb = parseInt(maxStorageInput.getText().toString(), 60000);
        int brightness = parseInt(previewBrightnessInput.getText().toString(), 35);
        int contrast = parseInt(previewContrastInput.getText().toString(), 20);
        String q = qualityInput.getText().toString().trim().toUpperCase();
        if (!"SD".equals(q) && !"HD".equals(q) && !"FHD".equals(q)) q = "HD";

        SharedPreferences.Editor e = AppSettings.prefs(this).edit();
        e.putString(AppSettings.KEY_PIN, pin);
        e.putInt(AppSettings.KEY_PORT, AppSettings.clamp(port, 1024, 65535));
        e.putBoolean(AppSettings.KEY_VIDEO_RECORDING, videoRecordingCheck.isChecked());
        e.putString(AppSettings.KEY_VIDEO_QUALITY, q);
        e.putInt(AppSettings.KEY_SEGMENT_MINUTES, AppSettings.clamp(seg, 1, 60));
        e.putInt(AppSettings.KEY_RETENTION_HOURS, AppSettings.clamp(hours, 1, 24 * 30));
        e.putInt(AppSettings.KEY_MAX_STORAGE_MB, AppSettings.clamp(mb, 100, 102400));
        e.putBoolean(AppSettings.KEY_AUTO_START, autoStartCheck.isChecked());
        e.putBoolean(AppSettings.KEY_TORCH, torchCheck.isChecked());
        e.putBoolean(AppSettings.KEY_PREVIEW_NIGHT, previewNightCheck.isChecked());
        e.putBoolean(AppSettings.KEY_PREVIEW_GRAY, previewGrayCheck.isChecked());
        e.putInt(AppSettings.KEY_PREVIEW_BRIGHTNESS, AppSettings.clamp(brightness, 0, 100));
        e.putInt(AppSettings.KEY_PREVIEW_CONTRAST, AppSettings.clamp(contrast, 0, 100));
        e.apply();
    }

    private int parseInt(String s, int fallback) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return fallback; }
    }

    private boolean hasPermissions() {
        boolean cam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
        boolean notifyOk = true;
        if (Build.VERSION.SDK_INT >= 33) {
            notifyOk = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
        }
        return cam && notifyOk;
    }

    private void requestNeededPermissions() {
        List<String> ps = new ArrayList<>();
        ps.add(Manifest.permission.CAMERA);
        if (Build.VERSION.SDK_INT >= 33) ps.add(Manifest.permission.POST_NOTIFICATIONS);
        ActivityCompat.requestPermissions(this, ps.toArray(new String[0]), REQ);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ && hasPermissions()) {
            startServiceNow();
        } else {
            status.setText("需要允许摄像头权限和通知权限，否则无法长期运行。");
        }
    }

    private void startServiceNow() {
        Intent i = new Intent(this, CameraStreamService.class);
        i.setAction(CameraStreamService.ACTION_START);
        ContextCompat.startForegroundService(this, i);
        status.setText(buildStatusText());
    }

    private void updateStatus() {
        status.setText(buildStatusText());
    }

    private String buildStatusText() {
        int port = AppSettings.port(this);
        String pin = AppSettings.pin(this);
        List<String> ips = getLocalIpv4Addresses();

        StringBuilder sb = new StringBuilder();
        sb.append("实时查看：\n");
        if (ips.isEmpty()) {
            sb.append("请先连接 Wi-Fi / Tailscale / ZeroTier，再点击 START。\n");
        } else {
            for (String ip : ips) {
                sb.append("http://").append(ip).append(":").append(port).append("/?pin=").append(pin).append("\n");
            }
        }

        sb.append("\n远程设置：\n");
        if (!ips.isEmpty()) {
            for (String ip : ips) {
                sb.append("http://").append(ip).append(":").append(port).append("/settings?pin=").append(pin).append("\n");
            }
        }

        sb.append("\n录像回放：\n");
        if (!ips.isEmpty()) {
            for (String ip : ips) {
                sb.append("http://").append(ip).append(":").append(port).append("/videos?pin=").append(pin).append("\n");
            }
        }

        sb.append("\nMP4录像：").append(AppSettings.videoRecording(this) ? "开启" : "关闭");
        sb.append(" ｜ 质量：").append(AppSettings.videoQuality(this));
        sb.append(" ｜ 分段：").append(AppSettings.segmentMinutes(this)).append(" 分钟");
        sb.append(" ｜ 保留：").append(AppSettings.retentionHours(this)).append(" 小时");
        sb.append(" ｜ 上限：").append(AppSettings.maxStorageMb(this)).append(" MB");
        sb.append("\n已用空间：").append(VideoManager.humanSize(VideoManager.totalBytes(this)));
        sb.append("\n手电补光：").append(AppSettings.torchEnabled(this) ? "开启" : "关闭");
        sb.append("\n\n说明：真实录像帧率由手机系统决定，通常为 24/30fps。长期运行请插电、关闭省电限制、允许后台运行。");
        return sb.toString();
    }

    private List<String> getLocalIpv4Addresses() {
        List<String> result = new ArrayList<>();
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return result;
            for (Network network : cm.getAllNetworks()) {
                LinkProperties lp = cm.getLinkProperties(network);
                if (lp == null) continue;
                for (LinkAddress addr : lp.getLinkAddresses()) {
                    if (addr.getAddress() instanceof Inet4Address && !addr.getAddress().isLoopbackAddress()) {
                        result.add(addr.getAddress().getHostAddress());
                    }
                }
            }
        } catch (Exception ignored) {}
        return result;
    }
}
