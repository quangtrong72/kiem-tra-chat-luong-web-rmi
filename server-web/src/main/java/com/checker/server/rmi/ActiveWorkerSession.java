package com.checker.server.rmi;

import com.checker.shared.dto.WorkerTelemetryDTO;
import com.checker.shared.rmi.WorkerCallbackInterface;

public class ActiveWorkerSession {

    private final int workerId;
    private final String username;
    private final String nodeName;
    private final String region;
    private final String ip;
    private final WorkerCallbackInterface callback;
    private final long connectedAt;
    private volatile long lastHeartbeat;
    private volatile double cpuUsagePercent;
    private volatile long usedRamMb;
    private volatile long maxRamMb;

    public ActiveWorkerSession(int workerId, String username, String nodeName, String region,
                               String ip, WorkerCallbackInterface callback) {
        this.workerId = workerId;
        this.username = username;
        this.nodeName = nodeName;
        this.region = region;
        this.ip = ip;
        this.callback = callback;
        this.connectedAt = System.currentTimeMillis();
        this.lastHeartbeat = this.connectedAt;
    }

    public int getWorkerId() {
        return workerId;
    }

    public String getUsername() {
        return username;
    }

    public String getNodeName() {
        return nodeName;
    }

    public String getRegion() {
        return region;
    }

    public String getIp() {
        return ip;
    }

    public WorkerCallbackInterface getCallback() {
        return callback;
    }

    public long getConnectedAt() {
        return connectedAt;
    }

    public long getLastHeartbeat() {
        return lastHeartbeat;
    }

    public double getCpuUsagePercent() {
        return cpuUsagePercent;
    }

    public long getUsedRamMb() {
        return usedRamMb;
    }

    public long getMaxRamMb() {
        return maxRamMb;
    }

    public void touch() {
        this.lastHeartbeat = System.currentTimeMillis();
    }

    public void updateTelemetry(WorkerTelemetryDTO telemetry) {
        this.lastHeartbeat = System.currentTimeMillis();
        if (telemetry != null) {
            this.cpuUsagePercent = telemetry.getCpuUsagePercent();
            this.usedRamMb = telemetry.getUsedRamMb();
            this.maxRamMb = telemetry.getMaxRamMb();
        }
    }
}
