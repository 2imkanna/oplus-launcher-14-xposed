package moe.dwcphng.launcherfx;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.InputStreamReader;

public class MainActivity extends Activity {

    private SharedPreferences sp;
    private TextView hint;

    @SuppressWarnings({"deprecation", "WorldReadableFiles"})
    private SharedPreferences openPrefs() {
        try {
            return getSharedPreferences(Prefs.FILE, Context.MODE_WORLD_READABLE);
        } catch (SecurityException e) {
            Toast.makeText(this, "Module chưa được bật trong LSPosed, cài đặt có thể không có tác dụng", Toast.LENGTH_LONG).show();
            return getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE);
        }
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sp = openPrefs();

        ScrollView sv = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(32));
        sv.addView(root, new ViewGroup.LayoutParams(-1, -2));
        sv.setFitsSystemWindows(true);

        TextView title = new TextView(this);
        title.setText("LauncherFX");
        title.setTextSize(26);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Ép ColorOS Launcher (com.android.launcher) bật hiệu ứng flagship.\nBật module trong LSPosed, chọn phạm vi launcher, rồi khởi động lại launcher để áp dụng.");
        sub.setPadding(0, dp(4), 0, dp(16));
        root.addView(sub);

        addSwitch(root, Prefs.K_ENABLED, "Bật module", "Công tắc tổng. Tắt thì launcher chạy như gốc.", true);

        section(root, "Cấp độ animation (persist.sys.oplus.anim_level)");
        final int[] ids = {101, 102, 103, 104, 105};
        String[] names = {
                "Mặc định hệ thống (không can thiệp)",
                "1 – A+ (cao nhất)",
                "2 – A",
                "3 – B+",
                "4 – B (thấp nhất)"};
        RadioGroup rg = new RadioGroup(this);
        int cur = sp.getInt(Prefs.K_LEVEL, 2);
        for (int i = 0; i < 5; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(ids[i]);
            rb.setText(names[i]);
            rg.addView(rb);
            if (i == cur) rb.setChecked(true);
        }
        rg.setOnCheckedChangeListener((g, id) -> {
            sp.edit().putInt(Prefs.K_LEVEL, id - 101).apply();
            changed();
        });
        root.addView(rg);

        addSwitch(root, Prefs.K_A_AS_A_PLUS, "Coi mức 2 như A+",
                "Máy A3x của bạn cho kết quả đầy đủ nhất ở mức 2. Tắt nếu muốn mức 2 đúng nghĩa là A.", true);

        section(root, "Nhóm hiệu ứng");
        addSwitch(root, Prefs.K_NO_LIGHT, "Tắt chế độ \"nhẹ\"",
                "Bỏ light_animator, light_weight_os, hiệu ứng nhẹ cho thư mục, recents, mở app, vuốt về nhà, wallpaper zoom...", true);
        addSwitch(root, Prefs.K_BLUR, "Bật blur",
                "Recents, tất cả app, thư mục, thanh bật tắt, xem trước trang, icon blur.", true);
        addSwitch(root, Prefs.K_UNLOCK, "Animation mở khóa",
                "Bỏ cờ disable_unlock_anim.", true);
        addSwitch(root, Prefs.K_RUS, "Ép cờ RUS",
                "Ép rt_unlock, async, icon_blur của AnimationFeatureHelper về bật, tránh bị cấu hình từ xa tắt.", true);
        addSwitch(root, Prefs.K_NO_PRESSURE, "Không giảm hiệu ứng khi nóng/tải cao",
                "Launcher gốc hạ hiệu ứng khi CPU ≥ 95% hoặc nhiệt độ ≥ 45°C. Tắt cơ chế này; máy có thể nóng hơn.", true);

        section(root, "Tốc độ mở/đóng app");
        final TextView speedLabel = new TextView(this);
        speedLabel.setTextSize(15);
        speedLabel.setPadding(0, 0, 0, dp(2));
        root.addView(speedLabel);
        final SeekBar speedBar = new SeekBar(this);
        speedBar.setMax(20); // 0..20 => 1.00x..2.00x, mỗi nấc 0.05x
        int pct = Math.max(100, Math.min(200, sp.getInt(Prefs.K_APP_SPEED, 100)));
        speedBar.setProgress((pct - 100) / 5);
        speedLabel.setText(speedText(speedBar.getProgress()));
        speedBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                speedLabel.setText(speedText(progress));
                if (fromUser) {
                    sp.edit().putInt(Prefs.K_APP_SPEED, 100 + progress * 5).apply();
                    changed();
                }
            }

            @Override public void onStartTrackingTouch(SeekBar bar) {}
            @Override public void onStopTrackingTouch(SeekBar bar) {}
        });
        root.addView(speedBar);
        TextView speedDesc = new TextView(this);
        speedDesc.setText("Chỉ ảnh hưởng animation mở và đóng app (gồm vuốt về nhà). 1.00x là mặc định, không can thiệp.");
        speedDesc.setTextSize(12);
        speedDesc.setAlpha(0.7f);
        root.addView(speedDesc);

        section(root, "Thử nghiệm");
        addSwitch(root, Prefs.K_EXPERIMENTAL, "Spring + S-animation khi mở app",
                "Ép support_spring_animation_app_start và APP_LAUNCH_S_ANIMATION. Chưa kiểm chứng, nếu lỗi thì tắt.", false);

        section(root, "Áp dụng");
        hint = new TextView(this);
        hint.setText("Thay đổi chỉ có tác dụng sau khi khởi động lại launcher.");
        root.addView(hint);

        Button restart = new Button(this);
        restart.setText("Khởi động lại Launcher (cần root)");
        restart.setOnClickListener(v -> restartLauncher());
        root.addView(restart);

        Button info = new Button(this);
        info.setText("Mở thông tin app Launcher (Buộc dừng thủ công)");
        info.setOnClickListener(v -> {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + Prefs.LAUNCHER_PKG));
            startActivity(i);
        });
        root.addView(info);

        setContentView(sv);
    }

    private static String speedText(int progress) {
        return String.format(java.util.Locale.US, "Tốc độ: %.2fx", 1.0 + progress * 0.05);
    }

    private void section(LinearLayout root, String t) {
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextSize(16);
        tv.setPadding(0, dp(20), 0, dp(6));
        tv.setAllCaps(false);
        root.addView(tv);
    }

    private void addSwitch(LinearLayout root, final String key, String label, String desc, boolean def) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setChecked(sp.getBoolean(key, def));
        sw.setPadding(0, dp(8), 0, 0);
        sw.setOnCheckedChangeListener((CompoundButton c, boolean on) -> {
            sp.edit().putBoolean(key, on).apply();
            changed();
        });
        root.addView(sw);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(12);
        d.setAlpha(0.7f);
        d.setPadding(0, 0, 0, dp(4));
        root.addView(d);
    }

    private void changed() {
        if (hint != null) hint.setText("Đã lưu. Khởi động lại launcher để áp dụng.");
    }

    private void restartLauncher() {
        new Thread(() -> {
            String msg;
            try {
                Process p = Runtime.getRuntime().exec(new String[]{"su", "-c",
                        "am force-stop " + Prefs.LAUNCHER_PKG});
                BufferedReader er = new BufferedReader(new InputStreamReader(p.getErrorStream()));
                String line, err = "";
                while ((line = er.readLine()) != null) err += line + "\n";
                int code = p.waitFor();
                msg = code == 0 ? "Đã khởi động lại launcher" : "Lỗi (" + code + "): " + err.trim();
            } catch (Throwable t) {
                msg = "Không chạy được su: " + t.getMessage();
            }
            final String m = msg;
            runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show());
        }).start();
    }
}
