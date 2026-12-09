package dev.arclauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.Binder;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.RemoteException;

import java.util.ArrayList;
import java.util.List;

/**
 * Listens to the head unit's own system service (package com.syu.ms, used on FYT-style UIS units).
 * On these units the MCU and CAN decoder report buttons and knob movements to that service instead of
 * sending normal Android key events, so this is the only way an app can see them.
 *
 * The binder protocol (interface names and transaction numbers) is the unit's public IPC contract;
 * the code here is written from scratch.
 */
final class SyuBridge implements ServiceConnection {
    interface Listener {
        /** Called on the main thread. */
        void onSyuUpdate(int module, int code, int[] ints, String[] strings);

        void onSyuConnected(boolean ok);
    }

    static final String PKG = "com.syu.ms";
    private static final String SERVICE = "app.ToolkitService";
    private static final String TOOLKIT = "com.syu.ipc.IRemoteToolkit";
    private static final String MODULE = "com.syu.ipc.IRemoteModule";
    private static final String CALLBACK = "com.syu.ipc.IModuleCallback";

    private final Context ctx;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private HandlerThread thread;
    private Handler worker;
    private IBinder toolkit;
    private boolean bound;
    private final List<int[]> wanted = new ArrayList<>(); // {module, code}
    private final List<Object[]> registrations = new ArrayList<>(); // {IBinder module, Callback, Integer code}
    private volatile int generation;
    private final List<int[][]> pendingCmds = new ArrayList<>(); // {{module, code}, ints}

    SyuBridge(Context c, Listener l) {
        ctx = c.getApplicationContext();
        listener = l;
    }

    static boolean available(Context c) {
        try {
            c.getPackageManager().getPackageInfo(PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Subscribe to the given (module, code) pairs once connected. */
    void connect(List<int[]> pairs) {
        wanted.clear();
        wanted.addAll(pairs);
        if (bound) return;
        thread = new HandlerThread("syu");
        thread.start();
        worker = new Handler(thread.getLooper());
        Intent i = new Intent();
        i.setClassName(PKG, SERVICE);
        try {
            bound = ctx.bindService(i, this, Context.BIND_AUTO_CREATE);
        } catch (SecurityException e) {
            bound = false;
        }
        if (!bound) {
            main.post(new Runnable() { public void run() { listener.onSyuConnected(false); } });
        }
    }

    void disconnect() {
        generation++; // callbacks from older connections are ignored from now on
        final List<Object[]> regs = new ArrayList<>(registrations);
        registrations.clear();
        final Handler w = worker;
        if (w != null && !regs.isEmpty()) {
            w.post(new Runnable() {
                @Override
                public void run() {
                    for (Object[] r : regs) {
                        try {
                            unregister((IBinder) r[0], (Binder) r[1], (Integer) r[2]);
                        } catch (RemoteException | RuntimeException ignored) {
                        }
                    }
                }
            });
        }
        if (bound) {
            try {
                ctx.unbindService(this);
            } catch (IllegalArgumentException ignored) {
            }
        }
        bound = false;
        toolkit = null;
        if (thread != null) thread.quitSafely(); // runs the pending unregister calls first
        thread = null;
        worker = null;
    }

    @Override
    public void onServiceConnected(ComponentName name, final IBinder binder) {
        toolkit = binder;
        final Handler w = worker;
        final int gen = generation;
        if (w == null) return;
        w.post(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                IBinder[] modules = new IBinder[64];
                Callback[] cbs = new Callback[64];
                for (int[] p : wanted) {
                    if (gen != generation) return;
                    int m = p[0];
                    if (m < 0 || m >= modules.length) continue;
                    try {
                        if (modules[m] == null) modules[m] = getModule(m);
                        if (modules[m] == null) continue;
                        if (cbs[m] == null) cbs[m] = new Callback(m, gen);
                        register(modules[m], cbs[m], p[1], m != KNOB_MODULE);
                        synchronized (registrations) {
                            registrations.add(new Object[]{modules[m], cbs[m], p[1]});
                        }
                        ok = true;
                    } catch (RemoteException | RuntimeException ignored) {
                    }
                }
                synchronized (pendingCmds) {
                    for (int[][] c : pendingCmds) sendCmd(c[0][0], c[0][1], c[1]);
                    pendingCmds.clear();
                }
                final boolean result = ok;
                main.post(new Runnable() { public void run() { listener.onSyuConnected(result); } });
            }
        });
    }

    @Override
    public void onServiceDisconnected(ComponentName name) {
        toolkit = null;
    }

    /**
     * Sends a command to one of the unit's modules, e.g. module 4 (sound), command 0 (volume) with
     * {-1} up, {-2} down, {-5} mute on/off. Queued until connected.
     */
    void cmd(final int module, final int code, final int[] ints) {
        final Handler w = worker;
        if (w == null || toolkit == null) {
            synchronized (pendingCmds) {
                pendingCmds.add(new int[][]{{module, code}, ints});
            }
            return;
        }
        w.post(new Runnable() {
            @Override
            public void run() {
                sendCmd(module, code, ints);
            }
        });
    }

    /**
     * Asks a module for its current value of `code` (IRemoteModule transaction 2) and hands any answer
     * to the listener as if it were an update. Many units only answer through updates; then nothing happens.
     */
    void get(final int module, final int code) {
        final Handler w = worker;
        if (w == null || toolkit == null) return;
        w.post(new Runnable() {
            @Override
            public void run() {
                Parcel data = Parcel.obtain(), reply = Parcel.obtain();
                try {
                    IBinder m = getModule(module);
                    if (m == null) return;
                    data.writeInterfaceToken(MODULE);
                    data.writeInt(code);
                    data.writeIntArray(null);
                    data.writeFloatArray(null);
                    data.writeStringArray(null);
                    m.transact(2, data, reply, 0);
                    reply.readException();
                    if (reply.readInt() == 0) return;
                    final int[] ints = reply.createIntArray();
                    reply.createFloatArray();
                    final String[] strings = reply.createStringArray();
                    if (ints == null || ints.length == 0) return;
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            listener.onSyuUpdate(module, code, ints, strings);
                        }
                    });
                } catch (RemoteException | RuntimeException ignored) {
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }
        });
    }

    private void sendCmd(int module, int code, int[] ints) {
        Parcel data = Parcel.obtain();
        try {
            IBinder m = getModule(module);
            if (m == null) return;
            data.writeInterfaceToken(MODULE);
            data.writeInt(code);
            data.writeIntArray(ints);
            data.writeFloatArray(null);
            data.writeStringArray(null);
            m.transact(1, data, null, IBinder.FLAG_ONEWAY);
        } catch (RemoteException | RuntimeException ignored) {
        } finally {
            data.recycle();
        }
    }

    private IBinder getModule(int module) throws RemoteException {
        IBinder t = toolkit;
        if (t == null) return null;
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(TOOLKIT);
            data.writeInt(module);
            t.transact(1, data, reply, 0);
            reply.readException();
            return reply.readStrongBinder();
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    /** replay: ask the unit to send the current value straight away (never for the knob, or it would move). */
    private void register(IBinder module, Binder cb, int code, boolean replay) throws RemoteException {
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(MODULE);
            data.writeStrongBinder(cb);
            data.writeInt(code);
            data.writeInt(replay ? 1 : 0);
            module.transact(3, data, reply, 0);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void unregister(IBinder module, Binder cb, int code) throws RemoteException {
        Parcel data = Parcel.obtain(), reply = Parcel.obtain();
        try {
            data.writeInterfaceToken(MODULE);
            data.writeStrongBinder(cb);
            data.writeInt(code);
            module.transact(4, data, reply, 0);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private final class Callback extends Binder {
        private final int module;
        private final int gen;

        Callback(int module, int gen) {
            this.module = module;
            this.gen = gen;
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
            if (code == INTERFACE_TRANSACTION) {
                if (reply != null) reply.writeString(CALLBACK);
                return true;
            }
            if (code == 1) {
                data.enforceInterface(CALLBACK);
                if (gen != generation) return true;
                final int update = data.readInt();
                final int[] ints = data.createIntArray();
                data.createFloatArray();
                final String[] strings = data.createStringArray();
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        if (gen != generation) return;
                        listener.onSyuUpdate(module, update, ints, strings);
                    }
                });
                return true;
            }
            return super.onTransact(code, data, reply, flags);
        }
    }

    // ---- learned mappings: "module.code.value" -> action ----

    /**
     * Builds a pattern from two repeats of the same movement: positions that differ become "*".
     * Returns null if the two events aren't from the same signal.
     */
    static String pattern(int module, int code, int[] a, int mb, int cb, int[] b) {
        if (module != mb || code != cb) return null;
        int la = a == null ? 0 : a.length, lb = b == null ? 0 : b.length;
        if (la != lb) return null;
        StringBuilder sb = new StringBuilder().append(module).append('.').append(code).append('.');
        boolean any = false;
        for (int i = 0; i < la; i++) {
            if (i > 0) sb.append(',');
            if (a[i] == b[i]) { sb.append(a[i]); any = true; } else sb.append('*');
        }
        if (la > 0 && !any) return null; // nothing stable to match on
        return sb.toString();
    }

    /** True if the update matches a learned pattern ("module.code.v0,v1,*"). */
    static boolean matches(String pattern, int module, int code, int[] ints) {
        String[] p = pattern.split("\\.", 3);
        if (p.length < 3) return false;
        try {
            if (Integer.parseInt(p[0]) != module || Integer.parseInt(p[1]) != code) return false;
            if (p[2].isEmpty() || p[2].equals("-1") && (ints == null || ints.length == 0)) return true;
            String[] vals = p[2].split(",");
            if (ints == null || ints.length < vals.length) return false;
            for (int i = 0; i < vals.length; i++) {
                if (vals[i].equals("*")) continue;
                if (Integer.parseInt(vals[i]) != ints[i]) return false;
            }
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    static List<int[]> pairsFor(java.util.Collection<String> sigs) {
        List<int[]> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String s : sigs) {
            String[] p = s.split("\\.");
            if (p.length < 2) continue;
            String k = p[0] + "." + p[1];
            if (!seen.add(k)) continue;
            try {
                out.add(new int[]{Integer.parseInt(p[0]), Integer.parseInt(p[1])});
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    /** The module the commander knob reports on (module 0 on Reuben's unit); other modules are just chatter. */
    static final int KNOB_MODULE = 0;

    /** Every code on the knob's module, for the scan. */
    static List<int[]> everything() {
        List<int[]> out = new ArrayList<>();
        for (int c = 0; c < 256; c++) out.add(new int[]{KNOB_MODULE, c});
        return out;
    }
}
