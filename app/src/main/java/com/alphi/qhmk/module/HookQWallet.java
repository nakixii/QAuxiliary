package com.alphi.qhmk.module;

import android.os.Bundle;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import cc.ioctl.util.HookUtils;
import io.github.qauxv.util.xpcompat.XC_MethodHook;
import io.github.qauxv.util.xpcompat.XposedBridge;
import io.github.qauxv.base.annotation.FunctionHookEntry;
import io.github.qauxv.base.annotation.UiItemAgentEntry;
import io.github.qauxv.dsl.FunctionEntryRouter;
import io.github.qauxv.hook.CommonSwitchFunctionHook;
import io.github.qauxv.util.Initiator;
import io.github.qauxv.util.SyncUtils;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import kotlin.collections.ArraysKt;

@UiItemAgentEntry
@FunctionHookEntry
public class HookQWallet extends CommonSwitchFunctionHook {

    private HookQWallet() {
        super(SyncUtils.PROC_MAIN | SyncUtils.PROC_TOOL);
    }

    public static final HookQWallet INSTANCE = new HookQWallet();

    @Override
    protected boolean initOnce() throws Exception {
        // NT
        Class<?> kQWalletHomeFragment = Initiator.load("com/tencent/mobileqq/qwallet/home/QWalletHomeFragment");
        if (kQWalletHomeFragment != null) {
            Class<?> kQWalletHomePreviewController = Initiator.load("com/tencent/mobileqq/qwallet/home/QWalletHomePreviewController");
            Method methodIsShowAdView = null;
            if (kQWalletHomePreviewController != null) {
                // 预防广告视图显示导致的黑屏
                // public final QWalletHomePreviewController.?(QWallBaseFragment|QWalletBaseFragment)Z
                methodIsShowAdView = ArraysKt.singleOrNull(kQWalletHomePreviewController.getDeclaredMethods(),
                        it -> it.getReturnType() == boolean.class &&
                                it.getParameterTypes().length == 1 &&
                                it.getParameterTypes()[0].getSimpleName().endsWith("BaseFragment"));
            }
            Method onViewCreated = kQWalletHomeFragment.getDeclaredMethod("onViewCreated", View.class, Bundle.class);
            if (methodIsShowAdView != null) {
                HookUtils.hookBeforeIfEnabled(this, methodIsShowAdView, param -> param.setResult(true));
                HookUtils.hookBeforeIfEnabled(this, onViewCreated, param -> {
                    // 加载广告及视图初始化
                    param.setResult(null);
                });
                return true;
            }
            // QQ 9.3.55+ / 9.5.0+: hide HomeAdView and its top Space without skipping QWalletHomeFragment.onViewCreated
            Class<?> kHomeAdView = Initiator.load("com/tencent/mobileqq/qwallet/home/HomeAdView");
            if (kHomeAdView == null) {
                return false;
            }
            try {
                Method onFinishInflate = kHomeAdView.getDeclaredMethod("onFinishInflate");
                HookUtils.hookAfterIfEnabled(this, onFinishInflate, param -> {
                    if (param.thisObject instanceof View) {
                        ((View) param.thisObject).setVisibility(View.GONE);
                    }
                });
            } catch (NoSuchMethodException ignored) {
            }
            Class<?> kAdObserver = Initiator.load("com/tencent/mobileqq/qwallet/home/QWalletHomeFragment$addDataObservers$1");
            if (kAdObserver != null) {
                for (Method m : kAdObserver.getDeclaredMethods()) {
                    if ("invoke".equals(m.getName()) && m.getParameterTypes().length == 1
                            && "kotlin.Pair".equals(m.getParameterTypes()[0].getName())) {
                        HookUtils.hookBeforeIfEnabled(this, m, param -> param.setResult(null));
                    }
                }
            }
            List<Field> adFields = new ArrayList<>();
            List<Field> spaceFields = new ArrayList<>();
            for (Field f : kQWalletHomeFragment.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) {
                    continue;
                }
                Class<?> ft = f.getType();
                if (ft == kHomeAdView) {
                    f.setAccessible(true);
                    adFields.add(f);
                } else if ("android.widget.Space".equals(ft.getName())) {
                    f.setAccessible(true);
                    spaceFields.add(f);
                }
            }
            if (spaceFields.size() == 1) {
                adFields.add(spaceFields.get(0));
            }
            HookUtils.hookAfterIfEnabled(this, onViewCreated, param -> {
                Object frag = param.thisObject;
                if (frag == null) {
                    return;
                }
                for (Field f : adFields) {
                    try {
                        Object v = f.get(frag);
                        if (v instanceof View) {
                            ((View) v).setVisibility(View.GONE);
                        }
                    } catch (IllegalAccessException ignored) {
                    }
                }
            });
            return true;
        }
        // 高版本 已测试 8.8.50
        Class<?> aClass = Initiator.load("Lcom/tencent/mobileqq/qwallet/config/impl/QWalletConfigServiceImpl;");
        if (aClass != null) {
            for (Method method : aClass.getDeclaredMethods()) {
                HookUtils.hookBeforeIfEnabled(this, method, new HookUtils.BeforeHookedMethod() {
                    @Override
                    public void beforeHookedMethod(XC_MethodHook.MethodHookParam param) {
                        param.setResult(resultObj());
                    }

                    private Object resultObj() {
                        if (method.getReturnType() == boolean.class) {
                            return false;
                        }
                        if (method.getReturnType() == int.class) {
                            return 0;
                        }
                        if (method.getReturnType() == long.class) {
                            return 0L;
                        }
                        return null;
                    }
                });
            }
            return true;
        }

        // 针对低版本 8.4.0
        aClass = Initiator.loadClass("Lcom/tencent/mobileqq/activity/qwallet/config/QWalletConfigManager;");
        XposedBridge.hookAllConstructors(aClass, HookUtils.beforeIfEnabled(this, param -> param.args[0] = null));
        return true;
    }

    @NonNull
    @Override
    public String getName() {
        return "隐藏QQ钱包超值精选";
    }

    @Nullable
    @Override
    public CharSequence getDescription() {
        return "致敬 QHMK";
    }

    @Override
    public boolean isApplicationRestartRequired() {
        return true;
    }

    @NonNull
    @Override
    public String[] getUiItemLocation() {
        return FunctionEntryRouter.Locations.Simplify.SLIDING_UI;
    }

}
