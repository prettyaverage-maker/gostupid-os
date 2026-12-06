package android.service.trust;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;

/** Compile-only stand-in for Android's system TrustAgentService. The phone supplies the real one. */
public class TrustAgentService extends Service {
    public static final String SERVICE_INTERFACE = "android.service.trust.TrustAgentService";

    @Override public IBinder onBind(Intent intent) { throw new RuntimeException("stub"); }
    public final void grantTrust(CharSequence message, long durationMs, int flags) { throw new RuntimeException("stub"); }
    public final void revokeTrust() { throw new RuntimeException("stub"); }
    public final void setManagingTrust(boolean managingTrust) { throw new RuntimeException("stub"); }
    public void onUnlockAttempt(boolean successful) {}
    public void onTrustTimeout() {}
    public void onDeviceLocked() {}
    public void onDeviceUnlocked() {}
}
