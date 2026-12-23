package com.webwatch;
public final class LatencyAnomaly {
    private LatencyAnomaly() {}
    public static boolean isAnomaly(long samples,double mean,double sd,int currentMs) {
        return samples>=10 && Double.isFinite(mean) && Double.isFinite(sd)
            && currentMs>mean+Math.max(150,3*sd) && currentMs>mean*1.5;
    }
}
