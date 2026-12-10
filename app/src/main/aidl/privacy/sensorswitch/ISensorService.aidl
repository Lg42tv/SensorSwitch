package privacy.sensorswitch;

interface ISensorService {
    // Required by Shizuku's UserService contract.
    void destroy() = 16777114;

    // True if sensors are currently turned off.
    boolean isRestricted() = 1;

    // Turns sensors off (true) or back on (false). Returns the resulting state.
    boolean setRestricted(boolean restricted) = 2;

    // Human-readable details about the last failure (for troubleshooting).
    String lastError() = 3;
}
