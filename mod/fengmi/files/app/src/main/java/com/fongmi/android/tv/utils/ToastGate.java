package com.fongmi.android.tv.utils;

import android.widget.Toast;
import com.fongmi.android.tv.setting.Setting;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Controls app and spider Toast enqueueing through the global-toast preference. */
public final class ToastGate {
    private static volatile boolean installed;
    private ToastGate() {}

    public static void install() {
        if (installed) return;
        synchronized (ToastGate.class) {
            if (installed) return;
            try {
                installed = hookToastService();
            } catch (Throwable ignored) {
            }
        }
    }

    private static boolean hookToastService() throws Exception {
        Object service = null;
        Field serviceField = null;
        for (String name : new String[]{"sService", "INotificationManager", "sServiceInstance"}) {
            try {
                Field field = Toast.class.getDeclaredField(name);
                field.setAccessible(true);
                Object value = field.get(null);
                if (value != null) {
                    service = value;
                    serviceField = field;
                    break;
                }
            } catch (Throwable ignored) {
            }
        }
        if (service == null) {
            try {
                Method getService = Toast.class.getDeclaredMethod("getService");
                getService.setAccessible(true);
                service = getService.invoke(null);
            } catch (Throwable ignored) {
            }
            try {
                Field field = Toast.class.getDeclaredField("sService");
                field.setAccessible(true);
                if (service == null) service = field.get(null);
                serviceField = field;
            } catch (Throwable ignored) {
            }
        }
        if (service == null || serviceField == null) return false;
        if (Proxy.isProxyClass(service.getClass())) return true;
        Object original = service;
        ClassLoader loader = original.getClass().getClassLoader();
        Class<?>[] interfaces = original.getClass().getInterfaces();
        if (interfaces == null || interfaces.length == 0) {
            try {
                interfaces = new Class<?>[]{Class.forName("android.app.INotificationManager")};
            } catch (Throwable ignored) {
                return false;
            }
        }
        Object proxy = Proxy.newProxyInstance(loader, interfaces, (ignoredProxy, method, args) -> {
            String name = method.getName();
            if (name != null && (name.startsWith("enqueueToast") || name.startsWith("enqueueTextToast")) && !Setting.isGlobalToast()) {
                return defaultValue(method.getReturnType());
            }
            try {
                return method.invoke(original, args);
            } catch (java.lang.reflect.InvocationTargetException error) {
                Throwable cause = error.getCause();
                if (cause != null) throw cause;
                throw error;
            }
        });
        serviceField.set(null, proxy);
        return true;
    }

    private static Object defaultValue(Class<?> type) {
        if (type == null || type == void.class || type == Void.class) return null;
        if (type == boolean.class) return false;
        if (type == Boolean.class) return Boolean.FALSE;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        if (type == double.class) return 0d;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == char.class) return (char) 0;
        return null;
    }
}
