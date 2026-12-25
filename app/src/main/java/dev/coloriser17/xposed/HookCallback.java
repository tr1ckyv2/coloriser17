package dev.coloriser17.xposed;

import java.lang.reflect.Member;

import io.github.libxposed.api.XposedInterface;

/**
 * Before/after callback in the familiar Xposed style. Built on the libxposed API 101 chain.
 * Hook failures are caught and logged so a UI tweak never crashes SystemUI.
 */
public abstract class HookCallback implements XposedInterface.Hooker {
    protected void before(HookParam param) throws Throwable {}

    protected void after(HookParam param) throws Throwable {}

    @Override
    public final Object intercept(XposedInterface.Chain chain) throws Throwable {
        HookParam param = new HookParam();
        param.method = chain.getExecutable();
        param.thisObject = chain.getThisObject();
        param.args = chain.getArgs().toArray(new Object[0]);

        try {
            before(param);
        } catch (Throwable t) {
            Xp.log("before failed: " + param.method, t);
            param.result = null;
            param.throwable = null;
            param.returnEarly = false;
        }

        if (!param.returnEarly) {
            try {
                param.result = chain.proceed(param.args);
                param.throwable = null;
            } catch (Throwable t) {
                param.throwable = t;
                param.result = null;
            }
        }

        Object lastResult = param.result;
        Throwable lastThrowable = param.throwable;
        try {
            after(param);
        } catch (Throwable t) {
            Xp.log("after failed: " + param.method, t);
            if (lastThrowable != null) {
                param.result = null;
                param.throwable = lastThrowable;
            } else {
                param.result = lastResult;
                param.throwable = null;
            }
        }

        if (param.throwable != null) throw param.throwable;
        return param.result;
    }

    public static final class HookParam {
        public Member method;
        public Object thisObject;
        public Object[] args;

        private Object result;
        private Throwable throwable;
        private boolean returnEarly;
        private Object extra;

        public Object getResult() {
            return result;
        }

        /** Skips the original method; from {@link #after} it replaces the result. */
        public void setResult(Object result) {
            this.result = result;
            this.throwable = null;
            this.returnEarly = true;
        }

        public boolean hasThrowable() {
            return throwable != null;
        }

        /** State passed from {@link #before} to {@link #after} for the same call. */
        public Object getExtra() {
            return extra;
        }

        public void setExtra(Object extra) {
            this.extra = extra;
        }
    }
}
