package app.holdtap;
oneway interface IHoldListener {
    void onReady(String deviceName);
    void onState(long sentAtUptimeMs, in int[] trackingIds);
    void onError(String reason);
}
