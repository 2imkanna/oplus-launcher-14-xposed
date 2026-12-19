package moe.dwcphng.launcherfx;

/** Tên file + khóa cài đặt, dùng chung cho UI và hook. */
public final class Prefs {
    private Prefs() {}

    public static final String MODULE_PKG = "moe.dwcphng.launcherfx";
    public static final String FILE = "settings";

    public static final String K_ENABLED = "enabled";            // công tắc tổng
    public static final String K_LEVEL = "level";                // 0 = mặc định hệ thống, 1..4
    public static final String K_A_AS_A_PLUS = "a_as_a_plus";    // coi mức 2 như A+
    public static final String K_NO_LIGHT = "no_light";          // tắt chế độ "nhẹ"
    public static final String K_BLUR = "force_blur";            // ép bật blur
    public static final String K_UNLOCK = "force_unlock";        // bật animation mở khóa
    public static final String K_RUS = "force_rus";              // ép cờ RUS (rt unlock, async, icon blur)
    public static final String K_NO_PRESSURE = "no_pressure";    // bỏ giảm hiệu ứng khi nóng/tải cao
    public static final String K_APP_SPEED = "app_anim_speed_pct"; // tốc độ mở/đóng app, 100..200 (%), 100 = 1x
    public static final String K_EXPERIMENTAL = "experimental";  // thử nghiệm: spring/S-animation khi mở app

    public static final String LAUNCHER_PKG = "com.android.launcher";
}
