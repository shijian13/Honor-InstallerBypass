package com.installerbypass.honor;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Honor InstallerBypass v1.0 by shijian
 * LSPosed Modern API 102 module.
 * Bypasses ALL security checks in Honor package installer (v14.0.39.307, MagicOS 11)
 * and auto-clicks install.
 *
 * Core strategy: hook PackageInstallerActivity.onResume() and directly invoke
 * W0(true) — the actual install entry — completely skipping every UI security gate.
 */
public class MainHook extends XposedModule {

    private static final String TAG = "InstallerBypass";
    private static final String TARGET_PKG = "com.android.packageinstaller";
    private static final int LOG_INFO = 4; // android.util.Log.INFO

    public MainHook() {
        super();
    }

    @Override
    public void onModuleLoaded(XposedModuleInterface.ModuleLoadedParam param) {
        log(LOG_INFO, TAG, "=== Honor InstallerBypass v1.0 by shijian (API 102) loaded ===");
        log(LOG_INFO, TAG, "process=" + param.getProcessName() + " systemServer=" + param.isSystemServer());
    }

    @Override
    public void onPackageReady(XposedModuleInterface.PackageReadyParam param) {
        if (!TARGET_PKG.equals(param.getPackageName())) {
            return;
        }
        ClassLoader cl = param.getClassLoader();
        log(LOG_INFO, TAG, "onPackageReady: " + param.getPackageName());

        // Core: bypass everything and go straight to install
        try {
            hookInstallBypass(cl);
        } catch (Throwable t) {
            log(LOG_INFO, TAG, "hookInstallBypass FAILED: " + t);
        }

        // Backup: force security gates to "allow"
        try {
            hookSecurityGates(cl);
        } catch (Throwable t) {
            log(LOG_INFO, TAG, "hookSecurityGates FAILED: " + t);
        }

        // Backup: auto-close SafeMode
        try {
            hookSafeMode(cl);
        } catch (Throwable t) {
            log(LOG_INFO, TAG, "hookSafeMode FAILED: " + t);
        }

        // Backup: suppress risk dialogs + auto-check checkboxes
        try {
            hookRiskDialog(cl);
        } catch (Throwable t) {
            log(LOG_INFO, TAG, "hookRiskDialog FAILED: " + t);
        }
    }

    // ==================== CORE: Direct install bypass ====================

    private void hookInstallBypass(ClassLoader cl) throws Exception {
        Class<?> activityClass = Class.forName("com.android.packageinstaller.PackageInstallerActivity", false, cl);

        Method onResume = null;
        for (Method m : activityClass.getDeclaredMethods()) {
            if ("onResume".equals(m.getName()) && m.getParameterCount() == 0) {
                onResume = m;
                break;
            }
        }
        if (onResume == null) {
            log(LOG_INFO, TAG, "onResume not found");
            return;
        }
        onResume.setAccessible(true);

        hook(onResume).intercept(chain -> {
            Object activity = chain.getThisObject();
            log(LOG_INFO, TAG, "onResume intercepted -> calling W0(true)");

            try {
                Method w0 = findMethod(activityClass, "W0", boolean.class);
                if (w0 != null) {
                    w0.setAccessible(true);
                    w0.invoke(activity, true);
                    log(LOG_INFO, TAG, "W0(true) OK — install initiated");
                } else {
                    log(LOG_INFO, TAG, "W0 not found, trying alternatives");
                    callInstallDirect(activity, activityClass);
                }
            } catch (Throwable t) {
                log(LOG_INFO, TAG, "W0 invoke failed: " + t);
            }

            return chain.proceed();
        });

        log(LOG_INFO, TAG, "hookInstallBypass: onResume -> W0(true) registered");
    }

    // ==================== Security gates ====================

    private void hookSecurityGates(ClassLoader cl) throws Exception {
        Class<?> activityClass = Class.forName("com.android.packageinstaller.PackageInstallerActivity", false, cl);

        // x0() = tencent no-detect check -> always true
        try {
            Method x0 = findMethod(activityClass, "x0");
            if (x0 != null && x0.getReturnType() == boolean.class) {
                x0.setAccessible(true);
                hook(x0).intercept(chain -> true);
                log(LOG_INFO, TAG, "x0() -> true (no-detect gate bypassed)");
            }
        } catch (Throwable t) {
            log(LOG_INFO, TAG, "x0 hook failed: " + t);
        }

        // HnControlResult: force allow=true, riskDialog=false, passwordDialog=false
        try {
            Class<?> hcrClass = Class.forName("com.hihonor.packageinstaller.hncust.checkapk.HnControlResult", false, cl);
            for (Constructor<?> ctor : hcrClass.getDeclaredConstructors()) {
                ctor.setAccessible(true);
                hook(ctor).intercept(chain -> {
                    chain.proceed();
                    Object obj = chain.getThisObject();
                    setField(obj, "b", true);   // allowContinueInstall
                    setField(obj, "o", false);  // isShowRiskDialog
                    setField(obj, "p", false);  // isShowPasswordDialog
                    log(LOG_INFO, TAG, "HnControlResult forced: allow=true, risk=false, pwd=false");
                    return null;
                });
            }
            log(LOG_INFO, TAG, "hookSecurityGates: HnControlResult OK");
        } catch (ClassNotFoundException e) {
            log(LOG_INFO, TAG, "HnControlResult not found");
        }
    }

    // ==================== SafeMode auto-close ====================

    private void hookSafeMode(ClassLoader cl) {
        String[] safeModeClasses = {
            "com.hihonor.packageinstaller.hncust.safemode.sheet.SafeModeBottomSheetActivity",
            "com.hihonor.packageinstaller.hncust.safemode.SafeModeActivity",
        };
        for (String clsName : safeModeClasses) {
            try {
                Class<?> cls = Class.forName(clsName, false, cl);
                Method onCreate = findMethod(cls, "onCreate", android.os.Bundle.class);
                if (onCreate != null) {
                    onCreate.setAccessible(true);
                    hook(onCreate).intercept(chain -> {
                        chain.proceed();
                        Object activity = chain.getThisObject();
                        try {
                            Method finish = activity.getClass().getMethod("finish");
                            finish.invoke(activity);
                            log(LOG_INFO, TAG, "SafeMode auto-closed: " + clsName);
                        } catch (Throwable ignored) {}
                        return null;
                    });
                    log(LOG_INFO, TAG, "hookSafeMode: " + clsName + " OK");
                }
            } catch (Throwable t) {
                log(LOG_INFO, TAG, "hookSafeMode " + clsName + " skipped");
            }
        }
    }

    // ==================== Risk dialog suppression ====================

    private void hookRiskDialog(ClassLoader cl) {
        // InstallRiskTipDialog — suppress show()/onCreate()
        try {
            Class<?> dialogClass = Class.forName("com.android.packageinstaller.fragment.InstallRiskTipDialog", false, cl);
            for (Method m : dialogClass.getDeclaredMethods()) {
                String name = m.getName();
                if (("show".equals(name) || "onStart".equals(name) || "onCreate".equals(name))) {
                    m.setAccessible(true);
                    hook(m).intercept(chain -> {
                        log(LOG_INFO, TAG, "InstallRiskTipDialog." + name + " suppressed");
                        return null; // don't proceed
                    });
                }
            }
            log(LOG_INFO, TAG, "hookRiskDialog: InstallRiskTipDialog OK");
        } catch (Throwable t) {
            log(LOG_INFO, TAG, "InstallRiskTipDialog skipped");
        }

        // updateRiskCheckBoxView — auto-check all CheckBoxes after call
        try {
            Class<?> activityClass = Class.forName("com.android.packageinstaller.PackageInstallerActivity", false, cl);
            Method m = findMethod(activityClass, "updateRiskCheckBoxView");
            if (m != null) {
                m.setAccessible(true);
                hook(m).intercept(chain -> {
                    chain.proceed();
                    Object activity = chain.getThisObject();
                    try {
                        Method getWindow = activity.getClass().getMethod("getWindow");
                        Object window = getWindow.invoke(activity);
                        Method getDecor = window.getClass().getMethod("getDecorView");
                        Object decor = getDecor.invoke(window);
                        checkAllCheckBoxes(decor);
                        log(LOG_INFO, TAG, "All CheckBoxes auto-checked");
                    } catch (Throwable ignored) {}
                    return null;
                });
                log(LOG_INFO, TAG, "hookRiskDialog: updateRiskCheckBoxView OK");
            }
        } catch (Throwable t) {
            log(LOG_INFO, TAG, "updateRiskCheckBoxView skipped");
        }
    }

    // ==================== Helpers ====================

    private void callInstallDirect(Object activity, Class<?> cls) {
        String[] candidates = {"W0", "w0", "V0", "v0", "E0", "e0"};
        for (String name : candidates) {
            for (Method m : cls.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == boolean.class) {
                    try {
                        m.setAccessible(true);
                        m.invoke(activity, true);
                        log(LOG_INFO, TAG, "callInstallDirect: " + name + "(true) OK");
                        return;
                    } catch (Throwable ignored) {}
                }
            }
        }
        log(LOG_INFO, TAG, "callInstallDirect: no suitable method found");
    }

    private void checkAllCheckBoxes(Object view) {
        if (view == null) return;
        try {
            Class<?> cbClass = Class.forName("android.widget.CheckBox");
            if (cbClass.isInstance(view)) {
                Method setChecked = cbClass.getMethod("setChecked", boolean.class);
                Method isChecked = cbClass.getMethod("isChecked");
                if (!(Boolean) isChecked.invoke(view)) {
                    setChecked.invoke(view, true);
                }
            }
            Class<?> vgClass = Class.forName("android.view.ViewGroup");
            if (vgClass.isInstance(view)) {
                Method getChildCount = vgClass.getMethod("getChildCount");
                Method getChildAt = vgClass.getMethod("getChildAt", int.class);
                int count = (Integer) getChildCount.invoke(view);
                for (int i = 0; i < count; i++) {
                    Object child = getChildAt.invoke(view, i);
                    checkAllCheckBoxes(child);
                }
            }
        } catch (Throwable ignored) {}
    }

    private Method findMethod(Class<?> cls, String name, Class<?>... params) {
        try {
            return cls.getDeclaredMethod(name, params);
        } catch (NoSuchMethodException e) {
            Class<?> sup = cls.getSuperclass();
            while (sup != null) {
                try {
                    return sup.getDeclaredMethod(name, params);
                } catch (NoSuchMethodException ignored) {}
                sup = sup.getSuperclass();
            }
            return null;
        }
    }

    private void setField(Object obj, String fieldName, Object value) {
        try {
            Field f = obj.getClass().getDeclaredField(fieldName);
            f.setAccessible(true);
            f.set(obj, value);
        } catch (Throwable ignored) {}
    }
}
