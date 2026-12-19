package moe.dwcphng.launcherfx;

import java.util.HashMap;
import java.util.Map;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * Hook vào com.android.launcher (ColorOS 14, v14.1.21) để ép hiệu ứng flagship.
 * Tên class/method lấy từ việc giải mã APK; hook nào không tìm thấy chỉ ghi log, không làm crash.
 */
public class MainHook implements IXposedHookLoadPackage {

    private static final String TAG = "LauncherFX";

    private static final String C_APP_FEATURE = "com.android.common.util.AppFeatureUtils";
    private static final String C_PLATFORM = "com.android.common.util.PlatformLevelUtils";
    private static final String C_PRESSURE = "com.android.common.util.LauncherAnimationLevelUtils";
    private static final String C_ANIM_HELPER = "com.oplus.quickstep.utils.AnimationFeatureHelper";
    private static final String C_FEATURE_PROVIDER = "com.oplus.coreapp.appfeature.AppFeatureProviderUtils";
    private static final String C_FEATURE_MGR = "com.oplus.content.OplusFeatureConfigManager";
    private static final String C_BTV = "com.android.launcher3.BubbleTextView";
    private static final String C_KG_UTILS = "com.android.keyguardservice.KeyGuardDismissedUtils";
    private static final String C_SUPER_TEXT = "android.widget.OplusSuperTextHelper";
    private static final String C_SPEED_HANDLER = "com.android.launcher3.anim.AppLaunchAnimSpeedHandler";
    private static final String C_VALUE_ANIM = "com.android.launcher3.OplusLauncherAppTransitionValueAnimator";
    private static final String C_APP_ANIMATOR_COMPANION = "com.android.launcher3.anim.AppTransitionAnimator$Companion";

    /** Độ sâu lồng nhau của các hàm tính thời lượng, để chỉ nhân tốc độ 1 lần ở lớp ngoài cùng. */
    private static final ThreadLocal<int[]> DUR_DEPTH = new ThreadLocal<int[]>() {
        @Override
        protected int[] initialValue() {
            return new int[1];
        }
    };

    private static void log(String s) {
        XposedBridge.log("[" + TAG + "] " + s);
    }

    @Override
    public void handleLoadPackage(LoadPackageParam lp) {
        if (!Prefs.LAUNCHER_PKG.equals(lp.packageName)) return;

        final XSharedPreferences p = new XSharedPreferences(Prefs.MODULE_PKG, Prefs.FILE);
        p.makeWorldReadable();
        p.reload();

        if (!p.getBoolean(Prefs.K_ENABLED, true)) {
            log("tắt từ công tắc tổng, bỏ qua");
            return;
        }

        final int level = p.getInt(Prefs.K_LEVEL, 2);
        final boolean aAsAPlus = p.getBoolean(Prefs.K_A_AS_A_PLUS, true);
        final boolean noLight = p.getBoolean(Prefs.K_NO_LIGHT, true);
        final boolean blur = p.getBoolean(Prefs.K_BLUR, true);
        final boolean unlock = p.getBoolean(Prefs.K_UNLOCK, true);
        final boolean rus = p.getBoolean(Prefs.K_RUS, true);
        final boolean noPressure = p.getBoolean(Prefs.K_NO_PRESSURE, true);
        final boolean experimental = p.getBoolean(Prefs.K_EXPERIMENTAL, false);
        final int speedPct = Math.max(100, Math.min(200, p.getInt(Prefs.K_APP_SPEED, 100)));
        log("cấu hình: level=" + level + " aAsAPlus=" + aAsAPlus + " noLight=" + noLight
                + " blur=" + blur + " unlock=" + unlock + " rus=" + rus
                + " noPressure=" + noPressure + " experimental=" + experimental
                + " appSpeed=" + speedPct + "%");

        final ClassLoader cl = lp.classLoader;

        // ---------- 1) Cấp độ animation ----------
        if (level >= 1 && level <= 4) {
            hookAnimLevel(cl, level, aAsAPlus);
        }

        // ---------- 2) Tên feature (OplusFeatureConfigManager + AppFeatureProviderUtils) ----------
        final Map<String, Boolean> feat = new HashMap<>();
        if (level >= 1 && level <= 4) {
            feat.put("com.android.launcher.animation_level_disable", false);
            feat.put("com.android.launcher.animation_level_a_as_a_plus", aAsAPlus);
        }
        if (noLight) {
            for (String f : new String[]{
                    "com.android.launcher.light_animator",
                    "com.android.launcher.light_weight_os",
                    "com.android.launcher.light_launch_app_animation",
                    "com.android.launcher.light_folder_animation",
                    "com.android.launcher.light_enter_recents_animation",
                    "com.android.launcher.home_gesture_light_animation",
                    "com.android.launcher.overlay_disable_scale_animation",
                    "oplus.software.windowanimaiton.light",
                    "oplus.software.windowanimaiton.low.end.config"}) {
                feat.put(f, false);
            }
        }
        if (blur) {
            for (String f : new String[]{
                    "com.android.launcher.recent_disable_blur",
                    "com.android.launcher.start_app_disable_blur",
                    "com.android.launcher.all_apps_disable_blur",
                    "com.android.launcher.spring_loaded_disable_blur",
                    "com.android.launcher.toggle_bar_disable_blur",
                    "com.android.launcher.page_preview_disable_blur",
                    "com.android.launcher.LOW_GAUSSIAN_BLUR",
                    "com.android.launcher.ICON_BLUR_DISABLED"}) {
                feat.put(f, false);
            }
            feat.put("com.android.launcher.is_support_icon_blur", true);
            feat.put("com.android.launcher.DEVICE_LEVEL_HIGH", true);
        }
        if (unlock) {
            feat.put("com.android.launcher.disable_unlock_anim", false);
        }
        if (experimental) {
            feat.put("com.android.launcher.support_spring_animation_app_start", true);
            feat.put("com.android.launcher.APP_LAUNCH_S_ANIMATION", true);
        }
        if (!feat.isEmpty()) {
            hookFeatureNames(cl, feat);
        }

        // ---------- 3) Getter của AppFeatureUtils (chắc ăn, phòng khi giá trị đã được cache) ----------
        final Class<?> afu = XposedHelpers.findClassIfExists(C_APP_FEATURE, cl);
        if (afu == null) {
            log("KHÔNG thấy " + C_APP_FEATURE);
        } else {
            if (level >= 1 && level <= 4) {
                constant(afu, "isAnimationLevelDisable", false);
                constant(afu, "isAnimationLevelAAsAPlus", aAsAPlus);
            }
            if (noLight) {
                for (String m : new String[]{
                        "isLightWeightOS", "isLightOSAnimation", "isNotHighOSAnimation",
                        "isDisableWallPaperZoomOut", "isLightFolderAnimation",
                        "isLightEnterRecentsAnimation", "isFeatureAppTransitionByLight",
                        "isHomeGestureLightAnimation", "isOverlayDisableScaleAnimation",
                        "isDisableNewWallpaperAnimation", "isDisableIconHoverAnim"}) {
                    constant(afu, m, false);
                }
            }
            if (blur) {
                for (String m : new String[]{
                        "isAllAppsDisableBlur", "isRecentsDisableBlur", "isStartAppDisableBlur",
                        "isSpringLoadedDisableBlur", "isToggleBarDisableBlur",
                        "isPagePreviewDisableBlur", "isLowGaussianBlur", "isIconBlurDisabled"}) {
                    constant(afu, m, false);
                }
                constant(afu, "getAllowLauncherBlur", true);
            }
            if (unlock) {
                constant(afu, "isDisableUnlockAnim", false);
            }
            if (experimental) {
                constant(afu, "isSupportSpringAnimationAppStart", true);
                constant(afu, "isAppLaunchSAnimation", true);
            }
        }

        // ---------- 4) Cờ RUS (cấu hình đẩy từ xa của OPPO) ----------
        if (rus) {
            final Class<?> afh = XposedHelpers.findClassIfExists(C_ANIM_HELPER, cl);
            if (afh == null) {
                log("KHÔNG thấy " + C_ANIM_HELPER);
            } else {
                constant(afh, "getRTUnlockEnable", 1);
                constant(afh, "getAsyncEnable", 1);
                constant(afh, "getIconBlurEnable", 1);
            }
        }

        // ---------- 5) Không hạ hiệu ứng khi nóng / CPU cao ----------
        if (noPressure) {
            final Class<?> pr = XposedHelpers.findClassIfExists(C_PRESSURE, cl);
            if (pr == null) {
                log("KHÔNG thấy " + C_PRESSURE);
            } else {
                constant(pr, "isPressure", false);
            }
        }

        // ---------- 5b) Tốc độ animation mở/đóng app (1x..2x) ----------
        if (speedPct > 100) {
            hookAppSpeed(cl, speedPct / 100f);
        }

        // ---------- 6) Tương thích framework thiếu API multi-node (chống crash lúc mở khóa) ----------
        hookMultiNodeCompat(cl);
    }

    // ------------------------------------------------------------------

    /**
     * Animation mở khóa gọi BubbleTextView.setMultiNodeEnable -> OplusSuperTextHelper.setMultiNodeText/Icon.
     * Framework của một số máy (vd. A3x) không có các hàm này => NoSuchMethodError làm launcher crash.
     */
    private void hookMultiNodeCompat(ClassLoader cl) {
        boolean supported = false;
        try {
            Class<?> h = XposedHelpers.findClassIfExists(C_SUPER_TEXT, cl);
            Class<?> tv = android.widget.TextView.class;
            supported = h != null
                    && XposedHelpers.findMethodExactIfExists(h, "setMultiNodeText", tv, boolean.class) != null
                    && XposedHelpers.findMethodExactIfExists(h, "setMultiNodeIcon", tv, boolean.class) != null;
        } catch (Throwable t) {
            log("kiểm tra OplusSuperTextHelper lỗi: " + t);
        }
        log("OplusSuperTextHelper multi-node được hỗ trợ: " + supported);

        if (!supported) {
            // Bỏ hẳn bước bật/tắt multi-node trong luồng mở khóa (không đụng alpha chữ nên nhãn app vẫn hiện).
            Class<?> kg = XposedHelpers.findClassIfExists(C_KG_UTILS, cl);
            if (kg != null) {
                constant(kg, "setMultiNodeEnable", null);
            } else {
                log("KHÔNG thấy " + C_KG_UTILS);
            }
            Class<?> btv = XposedHelpers.findClassIfExists(C_BTV, cl);
            if (btv != null) {
                constant(btv, "setMultiNodeEnable", null);
            } else {
                log("KHÔNG thấy " + C_BTV);
            }
        }

        // Lưới an toàn: nếu vẫn dính NoSuchMethodError thì nuốt lỗi thay vì crash.
        Class<?> btv2 = XposedHelpers.findClassIfExists(C_BTV, cl);
        if (btv2 != null) {
            XposedBridge.hookAllMethods(btv2, "setMultiNodeEnable", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (param.getThrowable() instanceof NoSuchMethodError) {
                        log("nuốt NoSuchMethodError ở setMultiNodeEnable");
                        param.setThrowable(null);
                    }
                }
            });
        }
    }

    /**
     * Tăng tốc animation mở/đóng app, chỉ đụng các đường mở/đóng app:
     *  - Đường spring (AppTransitionSpringAnim, SwipeUpSpringAnim, RectFSpringAnim, vuốt về nhà):
     *    launcher chia stiffness cho sDurationScale^2, nên đặt sDurationScale = gốc / speed
     *    => stiffness nhân speed^2 => chu kỳ spring giảm speed lần.
     *  - Đường theo thời lượng (ObjectAnimator + OSpringInterpolator, content/depth/blur):
     *    chia thời lượng cho speed.
     */
    private void hookAppSpeed(ClassLoader cl, final float speed) {
        // 1) Hệ số thời lượng dùng cho các spring
        final Class<?> h = XposedHelpers.findClassIfExists(C_SPEED_HANDLER, cl);
        if (h == null) {
            log("KHÔNG thấy " + C_SPEED_HANDLER);
        } else {
            final XC_MethodHook apply = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        float cur = XposedHelpers.getStaticFloatField(h, "sDurationScale");
                        if (cur != 0f) { // 0 = người dùng đã tắt animation hệ thống, giữ nguyên
                            XposedHelpers.setStaticFloatField(h, "sDurationScale", cur / speed);
                        }
                    } catch (Throwable t) {
                        log("đặt sDurationScale lỗi: " + t);
                    }
                }
            };
            log("hook " + C_SPEED_HANDLER + " <init> x" + XposedBridge.hookAllConstructors(h, apply).size());
            Class<?> obs = XposedHelpers.findClassIfExists(C_SPEED_HANDLER + "$SystemAnimDurationObserver", cl);
            if (obs != null) {
                XposedBridge.hookAllMethods(obs, "onChange", apply);
            } else {
                log("KHÔNG thấy SystemAnimDurationObserver");
            }
        }

        // 2) Thời lượng: chỉ nhân ở lớp gọi ngoài cùng (tránh nhân đôi vì các hàm gọi lẫn nhau)
        final XC_MethodHook dur = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                DUR_DEPTH.get()[0]++;
            }

            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                int[] d = DUR_DEPTH.get();
                d[0]--;
                if (d[0] > 0) return;
                d[0] = 0;
                if (param.hasThrowable()) return;
                Object r = param.getResult();
                if (r instanceof Long) {
                    long v = (Long) r;
                    if (v > 0) param.setResult(Math.max(1L, Math.round(v / speed)));
                }
            }
        };
        Class<?> va = XposedHelpers.findClassIfExists(C_VALUE_ANIM, cl);
        if (va == null) {
            log("KHÔNG thấy " + C_VALUE_ANIM);
        } else {
            for (String m : new String[]{"getAppLaunchAnimDuration",
                    "getAppLaunchContentAnimDuration", "getAppLaunchDepthAnimDuration"}) {
                log("hook duration " + m + " x" + XposedBridge.hookAllMethods(va, m, dur).size());
            }
        }
        Class<?> comp = XposedHelpers.findClassIfExists(C_APP_ANIMATOR_COMPANION, cl);
        if (comp == null) {
            log("KHÔNG thấy " + C_APP_ANIMATOR_COMPANION);
        } else {
            for (String m : new String[]{"getAnimDuration", "getRlmOpenAnimDuration"}) {
                log("hook duration Companion." + m + " x" + XposedBridge.hookAllMethods(comp, m, dur).size());
            }
        }
        log("tốc độ mở/đóng app = " + speed + "x");
    }

    private void hookAnimLevel(ClassLoader cl, final int level, final boolean aAsAPlus) {
        // Prop mà PlatformLevelUtils đọc (cache 1 lần khi khởi động process).
        try {
            XposedHelpers.findAndHookMethod("android.os.SystemProperties", cl, "getInt",
                    String.class, int.class, new XC_MethodHook() {
                        @Override
                        protected void beforeHookedMethod(MethodHookParam param) {
                            if ("persist.sys.oplus.anim_level".equals(param.args[0])) {
                                param.setResult(level);
                            }
                        }
                    });
        } catch (Throwable t) {
            log("hook SystemProperties.getInt lỗi: " + t);
        }

        final Class<?> plu = XposedHelpers.findClassIfExists(C_PLATFORM, cl);
        if (plu == null) {
            log("KHÔNG thấy " + C_PLATFORM);
            return;
        }
        // Thang cũ (Low=1, Middle=2, High=3) suy ra từ thang mới (1=A+ ... 4=B)
        final int legacy;
        switch (level) {
            case 1: legacy = 3; break;
            case 2: legacy = aAsAPlus ? 3 : 2; break;
            case 3: legacy = 2; break;
            default: legacy = 1; break;
        }
        constant(plu, "isAnimationLevelValid", true);
        XposedBridge.hookAllMethods(plu, "isAnimationLevel", new XC_MethodReplacement() {
            @Override
            protected Object replaceHookedMethod(MethodHookParam param) {
                int i = (Integer) param.args[0];
                return (aAsAPlus && level == 2) ? (i == 1) : (i == level);
            }
        });
        constant(plu, "getAnimationLevel", legacy);
        constant(plu, "getGaussianLevel", legacy);
        log("PlatformLevelUtils: level=" + level + " legacy=" + legacy);
    }

    private void hookFeatureNames(ClassLoader cl, final Map<String, Boolean> map) {
        final XC_MethodHook h = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (param.args == null) return;
                for (Object a : param.args) {
                    if (a instanceof String) {
                        Boolean v = map.get(a);
                        if (v != null) param.setResult(v);
                        return;
                    }
                }
            }
        };
        Class<?> mgr = XposedHelpers.findClassIfExists(C_FEATURE_MGR, cl);
        if (mgr != null) {
            log("hook " + C_FEATURE_MGR + ".hasFeature x" + XposedBridge.hookAllMethods(mgr, "hasFeature", h).size());
        } else {
            log("KHÔNG thấy " + C_FEATURE_MGR);
        }
        Class<?> prov = XposedHelpers.findClassIfExists(C_FEATURE_PROVIDER, cl);
        if (prov != null) {
            log("hook " + C_FEATURE_PROVIDER + ".isFeatureSupport x" + XposedBridge.hookAllMethods(prov, "isFeatureSupport", h).size());
        } else {
            log("KHÔNG thấy " + C_FEATURE_PROVIDER);
        }
    }

    private void constant(Class<?> c, String method, Object value) {
        try {
            int n = XposedBridge.hookAllMethods(c, method, XC_MethodReplacement.returnConstant(value)).size();
            if (n == 0) log("không có method " + c.getSimpleName() + "." + method);
        } catch (Throwable t) {
            log("hook " + c.getSimpleName() + "." + method + " lỗi: " + t);
        }
    }
}
