package privacy.sensorswitch;

// Called by the privileged service whenever the app in the foreground changes.
oneway interface IForegroundListener {
    void onForegroundChanged(String packageName);
}
