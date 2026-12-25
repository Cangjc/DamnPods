/*
 * Copyright (C) 2025 LibrePods contributors
 * Adapted from LibrePods 1.0.10-RC3 SpatializerRootCommand (GPL-3.0) for
 * DamnPods's fixed-mode root protocol. Licensed under GPL-3.0-or-later.
 */
package moe.chenxy.hyperpods;

import android.os.IBinder;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * Short-lived root helper launched through app_process. It must not depend on
 * the Android application, resources, AndroidX, or Kotlin runtime classes.
 */
public final class SpatializerRootCommand {
    private static final int DISABLED_HEAD_TRACKING_MODE = -1;
    private static final int MAX_SETTLE_ATTEMPTS = 10;
    private static final long SETTLE_DELAY_MS = 300L;
    private static final long SETTLE_RETRY_MS = 150L;
    private static final long WATCHDOG_MS = 10_000L;

    private SpatializerRootCommand() {}

    public static void main(String[] args) {
        if (args.length != 1 || !isKnownCommand(args[0])) {
            printError("invalid", null);
            System.exit(2);
            return;
        }
        startWatchdog();
        int exitCode = execute(args[0]);
        System.exit(exitCode);
    }

    private static boolean isKnownCommand(String command) {
        return "probe".equals(command)
                || "enable-fixed".equals(command)
                || "disable-fixed".equals(command);
    }

    private static void startWatchdog() {
        Thread watchdog = new Thread(() -> {
            try {
                Thread.sleep(WATCHDOG_MS);
            } catch (InterruptedException ignored) {
                return;
            }
            Runtime.getRuntime().halt(124);
        }, "pods-spatializer-watchdog");
        watchdog.setDaemon(true);
        watchdog.start();
    }

    private static int execute(String command) {
        ServiceHandle service;
        try {
            service = openService();
        } catch (HelperFailure failure) {
            printError(failure.token, null);
            return 1;
        }
        try {
            if ("probe".equals(command)) {
                printSuccess(service.readState());
                return 0;
            }
            boolean enable = "enable-fixed".equals(command);
            State before = service.readState();
            if (enable ? before.enabled : (!before.enabled || before.desired != DISABLED_HEAD_TRACKING_MODE)) {
                printFailure("mismatch", before);
                return 1;
            }
            try {
                if (enable) {
                    service.setEnabled(true);
                    service.setDesiredMode(DISABLED_HEAD_TRACKING_MODE);
                } else {
                    service.setDesiredMode(DISABLED_HEAD_TRACKING_MODE);
                    service.setEnabled(false);
                }
            } catch (HelperFailure failure) {
                if (enable) {
                    try {
                        service.setEnabled(false);
                    } catch (HelperFailure ignored) {
                        // The final probe below is authoritative.
                    }
                }
                State after = tryRead(service);
                if (after != null && matches(after, enable)) {
                    printFailure("mismatch", after);
                } else {
                    printFailure(failure.token, after);
                }
                return 1;
            }
            State after = waitForState(service, enable);
            if (!matches(after, enable)) {
                printFailure("mismatch", after);
                return 1;
            }
            printSuccess(after);
            return 0;
        } catch (HelperFailure failure) {
            printError(failure.token, null);
            return 1;
        } catch (Throwable throwable) {
            printError("failed", null);
            return 1;
        }
    }

    private static boolean matches(State state, boolean enable) {
        return enable
                ? state.enabled && state.desired == DISABLED_HEAD_TRACKING_MODE
                : !state.enabled;
    }

    private static State waitForState(ServiceHandle service, boolean enable) throws HelperFailure {
        State last = null;
        for (int attempt = 0; attempt < MAX_SETTLE_ATTEMPTS; attempt++) {
            try {
                Thread.sleep(attempt == 0 ? SETTLE_DELAY_MS : SETTLE_RETRY_MS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new HelperFailure("failed");
            }
            last = service.readState();
            if (matches(last, enable)) return last;
        }
        return last;
    }

    private static State tryRead(ServiceHandle service) {
        try {
            return service.readState();
        } catch (HelperFailure failure) {
            return null;
        }
    }

    private static ServiceHandle openService() throws HelperFailure {
        try {
            Class<?> serviceManager = Class.forName("android.os.ServiceManager");
            Object binderObject = serviceManager.getMethod("getService", String.class)
                    .invoke(null, "audio");
            if (!(binderObject instanceof IBinder)) {
                throw new HelperFailure("service_unavailable");
            }
            Class<?> stub = Class.forName("android.media.IAudioService$Stub");
            Object service = stub.getMethod("asInterface", IBinder.class)
                    .invoke(null, binderObject);
            if (service == null) {
                throw new HelperFailure("service_unavailable");
            }
            return new ServiceHandle(service);
        } catch (HelperFailure failure) {
            throw failure;
        } catch (InvocationTargetException exception) {
            throw failureFor(exception.getCause());
        } catch (ClassNotFoundException | NoSuchMethodException exception) {
            throw new HelperFailure("unsupported");
        } catch (SecurityException exception) {
            throw new HelperFailure("denied");
        } catch (Throwable throwable) {
            throw failureFor(throwable);
        }
    }

    private static HelperFailure failureFor(Throwable cause) {
        if (cause instanceof SecurityException) return new HelperFailure("denied");
        if (cause instanceof ClassNotFoundException || cause instanceof NoSuchMethodException) {
            return new HelperFailure("unsupported");
        }
        return new HelperFailure("failed");
    }

    private static Method requireMethod(
            Object service,
            String name,
            Class<?> returnType,
            Class<?>... parameters
    ) throws HelperFailure {
        try {
            Method method = service.getClass().getMethod(name, parameters);
            if (!returnType.equals(method.getReturnType())) {
                throw new HelperFailure("unsupported");
            }
            return method;
        } catch (NoSuchMethodException exception) {
            throw new HelperFailure("unsupported");
        } catch (SecurityException exception) {
            throw new HelperFailure("denied");
        }
    }

    private static final class ServiceHandle {
        private final Object service;
        private final Method isEnabled;
        private final Method setEnabled;
        private final Method getDesiredMode;
        private final Method setDesiredMode;
        private final Method getActualMode;

        ServiceHandle(Object service) throws HelperFailure {
            this.service = service;
            this.isEnabled = requireMethod(service, "isSpatializerEnabled", boolean.class);
            this.setEnabled = requireMethod(service, "setSpatializerEnabled", void.class, boolean.class);
            this.getDesiredMode = requireMethod(service, "getDesiredHeadTrackingMode", int.class);
            this.setDesiredMode = requireMethod(
                    service, "setDesiredHeadTrackingMode", void.class, int.class);
            this.getActualMode = requireMethod(service, "getActualHeadTrackingMode", int.class);
        }

        boolean readEnabled() throws HelperFailure {
            Object value = invoke(isEnabled);
            if (!(value instanceof Boolean)) throw new HelperFailure("failed");
            return (Boolean) value;
        }

        int readDesiredMode() throws HelperFailure {
            Object value = invoke(getDesiredMode);
            if (!(value instanceof Integer)) throw new HelperFailure("failed");
            return (Integer) value;
        }

        int readActualMode() throws HelperFailure {
            Object value = invoke(getActualMode);
            if (!(value instanceof Integer)) throw new HelperFailure("failed");
            return (Integer) value;
        }

        void setEnabled(boolean enabled) throws HelperFailure {
            invoke(setEnabled, enabled);
        }

        void setDesiredMode(int mode) throws HelperFailure {
            invoke(setDesiredMode, mode);
        }

        State readState() throws HelperFailure {
            return new State(readEnabled(), readDesiredMode(), readActualMode());
        }

        private Object invoke(Method method, Object... arguments) throws HelperFailure {
            try {
                return method.invoke(service, arguments);
            } catch (InvocationTargetException exception) {
                throw failureFor(exception.getCause());
            } catch (IllegalAccessException | IllegalArgumentException exception) {
                throw new HelperFailure("failed");
            }
        }
    }

    private static final class State {
        final boolean enabled;
        final int desired;
        final int actual;

        State(boolean enabled, int desired, int actual) {
            this.enabled = enabled;
            this.desired = desired;
            this.actual = actual;
        }
    }

    private static final class HelperFailure extends Exception {
        final String token;

        HelperFailure(String token) {
            super(token);
            this.token = token;
        }
    }

    private static void printSuccess(State state) {
        print(true, null, state);
    }

    private static void printFailure(String token, State state) {
        print(false, token, state);
    }

    private static void printError(String token, State state) {
        print(false, token, state);
    }

    private static void print(boolean ok, String error, State state) {
        StringBuilder output = new StringBuilder();
        output.append("ok=").append(ok).append('\n');
        if (error != null) output.append("error=").append(error).append('\n');
        if (state != null) {
            output.append("enabled=").append(state.enabled).append('\n');
            output.append("desired=").append(state.desired).append('\n');
            output.append("actual=").append(state.actual).append('\n');
        }
        System.out.print(output);
        System.out.flush();
    }
}
