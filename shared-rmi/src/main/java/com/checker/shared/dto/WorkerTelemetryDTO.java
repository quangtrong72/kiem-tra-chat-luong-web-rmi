package com.checker.shared.dto;

import java.io.Serializable;

public class WorkerTelemetryDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private double cpuUsagePercent;
    private long usedRamMb;
    private long maxRamMb;

    public WorkerTelemetryDTO() {
    }

    public WorkerTelemetryDTO(double cpuUsagePercent, long usedRamMb, long maxRamMb) {
        this.cpuUsagePercent = cpuUsagePercent;
        this.usedRamMb = usedRamMb;
        this.maxRamMb = maxRamMb;
    }

    public double getCpuUsagePercent() {
        return cpuUsagePercent;
    }

    public void setCpuUsagePercent(double cpuUsagePercent) {
        this.cpuUsagePercent = cpuUsagePercent;
    }

    public long getUsedRamMb() {
        return usedRamMb;
    }

    public void setUsedRamMb(long usedRamMb) {
        this.usedRamMb = usedRamMb;
    }

    public long getMaxRamMb() {
        return maxRamMb;
    }

    public void setMaxRamMb(long maxRamMb) {
        this.maxRamMb = maxRamMb;
    }

    @Override
    public String toString() {
        return "WorkerTelemetryDTO{"
                + "cpuUsagePercent=" + cpuUsagePercent
                + ", usedRamMb=" + usedRamMb
                + ", maxRamMb=" + maxRamMb
                + '}';
    }
}
