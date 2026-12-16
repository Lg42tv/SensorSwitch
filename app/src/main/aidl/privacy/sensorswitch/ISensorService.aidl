package privacy.sensorswitch;

import privacy.sensorswitch.IForegroundListener;

interface ISensorService {
    // Required by Shizuku's UserService contract.
    void destroy() = 16777114;

    // True if sensors are currently turned off.
    boolean isRestricted() = 1;

    // Turns sensors off (true) or back on (false). Returns the resulting state.
    boolean setRestricted(boolean restricted) = 2;

    // Human-readable details about the last failure (for troubleshooting).
    String lastError() = 3;

    // Starts (or with null, stops) telling the listener which app is in the foreground. It is
    // told right away and then on every change. Returns "" if it works, or the reason it does not.
    String setForegroundListener(IForegroundListener listener) = 5;
}
