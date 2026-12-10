package privacy.sensorswitch;

interface ISensorService {
    // Required by Shizuku's UserService contract.
    void destroy() = 16777114;

    // True if sensorservice is currently in RESTRICTED mode (sensors off).
    boolean isRestricted() = 1;

    // Turns sensors off (true) or back on (false). Returns the resulting state.
    boolean setRestricted(boolean restricted) = 2;
}
