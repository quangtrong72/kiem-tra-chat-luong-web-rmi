package com.checker.server.rmi;

import com.checker.server.entity.ScanJobEntity;
import com.checker.server.entity.WorkerEntity;
import com.checker.server.repository.WorkerRepository;
import com.checker.server.service.DiscordAlertService;
import com.checker.server.service.JobProgressService;
import com.checker.server.service.SseEmitterService;
import com.checker.shared.dto.LoginResponse;
import com.checker.shared.dto.UrlCheckResultDTO;
import com.checker.shared.dto.WorkerTelemetryDTO;
import com.checker.shared.rmi.ServerRemoteInterface;
import com.checker.shared.rmi.WorkerCallbackInterface;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.rmi.RemoteException;
import java.rmi.server.RemoteServer;
import java.rmi.server.ServerNotActiveException;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class ServerRemoteImpl extends UnicastRemoteObject implements ServerRemoteInterface {

    private static final long serialVersionUID = 1L;
    private static final Logger log = LoggerFactory.getLogger(ServerRemoteImpl.class);

    public static final String MODE_LOAD_BALANCE = "LOAD_BALANCE";
    public static final String MODE_MULTI_REGION = "MULTI_REGION";
    private static final long HEARTBEAT_TIMEOUT_MS = 30_000L;

    private final transient WorkerRepository workerRepository;
    private final transient JobProgressService jobProgressService;
    private final transient DiscordAlertService discordAlertService;
    private final transient SseEmitterService sseEmitterService;
    private final transient ConcurrentHashMap<Integer, ActiveWorkerSession> activeWorkers =
            new ConcurrentHashMap<>();

    // Mid-scan failover tracking: workerId -> (jobId -> set of unfinished URLs assigned to this worker)
    private final transient ConcurrentHashMap<Integer, ConcurrentHashMap<Integer, Set<String>>> pendingWorkByWorker =
            new ConcurrentHashMap<>();

    public ServerRemoteImpl(
            WorkerRepository workerRepository,
            JobProgressService jobProgressService,
            DiscordAlertService discordAlertService,
            SseEmitterService sseEmitterService,
            @Value("${rmi.hostname:127.0.0.1}") String rmiHostname,
            @Value("${rmi.object.port:1100}") int rmiObjectPort) throws RemoteException {
        super(configureRmiHostnameAndPort(rmiHostname, rmiObjectPort));
        this.workerRepository = workerRepository;
        this.jobProgressService = jobProgressService;
        this.discordAlertService = discordAlertService;
        this.sseEmitterService = sseEmitterService;
        log.info("ServerRemoteImpl exported on fixed RMI port {} (hostname={})", rmiObjectPort, rmiHostname);
    }

    private static int configureRmiHostnameAndPort(String rmiHostname, int rmiObjectPort) {
        if (rmiHostname != null && !rmiHostname.isBlank()) {
            System.setProperty("java.rmi.server.hostname", rmiHostname.trim());
        }
        return rmiObjectPort;
    }

    // ------------------------------------------------------------------ RMI API

    @Override
    public LoginResponse loginAndRegister(String username, String password,
                                          WorkerCallbackInterface callback)
            throws RemoteException {
        if (username == null || password == null || callback == null) {
            return new LoginResponse(false, -1, null, "Missing username, password or callback");
        }
        try {
            Optional<WorkerEntity> found = workerRepository.findByUsername(username);
            if (found.isEmpty() || !password.equals(found.get().getPassword())) {
                log.warn("Login failed for username '{}'", username);
                return new LoginResponse(false, -1, null, "Invalid username or password");
            }
            WorkerEntity w = found.get();
            String clientIp;
            try {
                clientIp = RemoteServer.getClientHost();
            } catch (ServerNotActiveException ex) {
                clientIp = "127.0.0.1";
            }
            ActiveWorkerSession session = new ActiveWorkerSession(
                    w.getId(), w.getUsername(), w.getNodeName(), w.getRegion(), clientIp, callback);
            activeWorkers.put(w.getId(), session);
            log.info("Worker online: id={} node={} ip={}", w.getId(), w.getNodeName(), clientIp);
            return new LoginResponse(true, w.getId(), w.getNodeName(), "Login successful");
        } catch (Exception ex) {
            log.error("Database/server error during loginAndRegister for '{}'", username, ex);
            return new LoginResponse(false, -1, null, "Lỗi Server/DB: " + rootMessage(ex));
        }
    }

    @Override
    public void submitTaskResult(int jobId, int workerId, List<UrlCheckResultDTO> results)
            throws RemoteException {
        try {
            String workerName = resolveWorkerNameAndTouch(workerId);
            if (results != null) {
                for (UrlCheckResultDTO r : results) {
                    markUrlCompleted(workerId, jobId, r.getUrl());
                }
            }
            jobProgressService.saveResults(jobId, workerId, workerName, results);
            log.info("Received {} result(s) for job {} from worker {}",
                    results == null ? 0 : results.size(), jobId, workerId);
        } catch (Exception ex) {
            log.error("Database/server error during submitTaskResult for job {}", jobId, ex);
            throw new RemoteException("Lỗi Server/DB khi lưu kết quả: " + rootMessage(ex));
        }
    }

    @Override
    public void submitSingleResult(int jobId, int workerId, UrlCheckResultDTO result)
            throws RemoteException {
        if (result == null) {
            return;
        }
        try {
            markUrlCompleted(workerId, jobId, result.getUrl());
            String workerName = resolveWorkerNameAndTouch(workerId);
            JobProgressService.SavedSingleResult saved =
                    jobProgressService.saveSingleResult(jobId, workerId, workerName, result);

            String jobName = saved.job() != null ? saved.job().getJobName() : ("Job #" + jobId);

            // Send Discord alert asynchronously if HTTP != 200 or SSL invalid / expiring < 15 days
            boolean isHttps = result.getUrl() != null && result.getUrl().toLowerCase().startsWith("https://");
            if (result.getHttpStatus() != 200
                    || (isHttps && (!result.isSslValid() || result.getSslDaysRemaining() < 15))) {
                discordAlertService.sendAlert(jobName, workerName, result);
            }

            // Stream result + job progress immediately to all connected web dashboards via SSE
            Map<String, Object> ssePayload = new LinkedHashMap<>();
            ssePayload.put("job", saved.job());
            ssePayload.put("result", saved.result());
            sseEmitterService.broadcast("url-result", ssePayload);

            log.info("Streamed result for job {} from worker {}: {} (HTTP {})",
                    jobId, workerId, result.getUrl(), result.getHttpStatus());
        } catch (Exception ex) {
            log.error("Database/server error during submitSingleResult for job {}", jobId, ex);
            throw new RemoteException("Lỗi Server/DB khi lưu kết quả: " + rootMessage(ex));
        }
    }

    @Override
    public void heartbeat(int workerId) throws RemoteException {
        ActiveWorkerSession session = activeWorkers.get(workerId);
        if (session != null) {
            session.touch();
        }
    }

    @Override
    public void heartbeat(int workerId, WorkerTelemetryDTO telemetry) throws RemoteException {
        ActiveWorkerSession session = activeWorkers.get(workerId);
        if (session != null) {
            session.updateTelemetry(telemetry);
        }
    }

    @Override
    public void logout(int workerId) throws RemoteException {
        ActiveWorkerSession removed = activeWorkers.remove(workerId);
        if (removed != null) {
            log.info("Worker logged out: id={} ({})", workerId, removed.getNodeName());
            reassignPendingWorkFromWorker(workerId, removed.getNodeName(), "Worker ngắt kết nối (logout)");
        }
    }

    // --------------------------------------------------------- Admin Controls

    public boolean kickWorker(int workerId, String reason) {
        ActiveWorkerSession session = activeWorkers.remove(workerId);
        if (session == null) {
            return false;
        }
        log.info("Admin kicking worker id={} ({}) - reason: {}", workerId, session.getNodeName(), reason);
        CompletableFuture.runAsync(() -> {
            try {
                session.getCallback().disconnectByAdmin(reason);
            } catch (RemoteException ex) {
                log.warn("Failed to notify kicked worker {} via callback: {}", workerId, ex.getMessage());
            }
        });
        reassignPendingWorkFromWorker(workerId, session.getNodeName(), "Bị Admin ngắt kết nối (Kick)");
        return true;
    }

    public int kickAllWorkers(String reason) {
        List<ActiveWorkerSession> snapshot = getOnlineWorkers();
        if (snapshot.isEmpty()) {
            return 0;
        }
        int kickedCount = 0;
        for (ActiveWorkerSession session : snapshot) {
            if (activeWorkers.remove(session.getWorkerId(), session)) {
                kickedCount++;
                int wid = session.getWorkerId();
                log.info("Admin kicking ALL — worker id={} ({}) - reason: {}", wid, session.getNodeName(), reason);
                CompletableFuture.runAsync(() -> {
                    try {
                        session.getCallback().disconnectByAdmin(reason);
                    } catch (RemoteException ex) {
                        log.warn("Failed to notify kicked worker {} via callback: {}", wid, ex.getMessage());
                    }
                });
            }
        }
        // Fail any jobs that still had pending work on kicked workers (since 0 workers remain)
        for (ActiveWorkerSession session : snapshot) {
            reassignPendingWorkFromWorker(
                    session.getWorkerId(), session.getNodeName(), "Admin ngắt kết nối toàn bộ Worker");
        }
        return kickedCount;
    }

    public ScanJobEntity cancelJob(int jobId) {
        // Clear pending work for this job across all workers so it won't be reassigned
        for (ConcurrentHashMap<Integer, Set<String>> workerJobs : pendingWorkByWorker.values()) {
            workerJobs.remove(jobId);
        }

        ScanJobEntity updated = jobProgressService.markCancelled(jobId);
        log.info("Cancelling job #{} across {} online worker(s)", jobId, activeWorkers.size());
        for (ActiveWorkerSession session : activeWorkers.values()) {
            CompletableFuture.runAsync(() -> {
                try {
                    session.getCallback().cancelJob(jobId);
                } catch (RemoteException ex) {
                    log.warn("Failed to send cancelJob({}) to worker {}: {}",
                            jobId, session.getWorkerId(), ex.getMessage());
                }
            });
        }
        if (updated != null) {
            Map<String, Object> ssePayload = new LinkedHashMap<>();
            ssePayload.put("job", updated);
            sseEmitterService.broadcast("job-cancelled", ssePayload);
        }
        return updated;
    }

    // ------------------------------------------------------------- Dispatching

    public List<ActiveWorkerSession> getOnlineWorkers() {
        List<ActiveWorkerSession> list = new ArrayList<>(activeWorkers.values());
        list.sort(Comparator.comparingInt(ActiveWorkerSession::getWorkerId));
        return list;
    }

    public void dispatchJob(int jobId, String scanMode, List<String> urls) {
        List<ActiveWorkerSession> online = getOnlineWorkers();
        if (online.isEmpty() || urls == null || urls.isEmpty()) {
            log.warn("Job {} cannot be dispatched: no online worker or no URL", jobId);
            jobProgressService.markFailed(jobId);
            return;
        }

        List<List<String>> batches = new ArrayList<>();
        if (MODE_MULTI_REGION.equals(scanMode)) {
            jobProgressService.updateTotalUrls(jobId, urls.size() * online.size());
            for (int i = 0; i < online.size(); i++) {
                batches.add(new ArrayList<>(urls));
            }
        } else {
            for (int i = 0; i < online.size(); i++) {
                batches.add(new ArrayList<>());
            }
            for (int i = 0; i < urls.size(); i++) {
                batches.get(i % online.size()).add(urls.get(i));
            }
        }

        for (int i = 0; i < online.size(); i++) {
            List<String> batch = batches.get(i);
            if (batch.isEmpty()) {
                continue;
            }
            ActiveWorkerSession target = online.get(i);
            CompletableFuture.runAsync(() -> deliverWithFailover(target, jobId, batch, null, null));
        }
    }

    private void deliverWithFailover(
            ActiveWorkerSession first,
            int jobId,
            List<String> batch,
            String failoverFromName,
            String failoverReason) {
        Set<Integer> tried = new HashSet<>();
        ActiveWorkerSession current = first;
        String currentFromName = failoverFromName;
        String currentReason = failoverReason;

        while (current != null) {
            tried.add(current.getWorkerId());
            registerPendingUrls(current.getWorkerId(), jobId, batch);
            try {
                if (currentFromName != null) {
                    current.getCallback().assignFailoverBatch(
                            jobId, new ArrayList<>(batch), currentFromName, currentReason);
                } else {
                    current.getCallback().assignUrlBatch(jobId, new ArrayList<>(batch));
                }
                log.info("Assigned {} URL(s) of job {} to worker {} ({}){}",
                        batch.size(), jobId, current.getWorkerId(), current.getNodeName(),
                        currentFromName != null ? " [FAILOVER from " + currentFromName + "]" : "");
                return;
            } catch (RemoteException ex) {
                unregisterPendingUrls(current.getWorkerId(), jobId, batch);
                log.warn("[FAILOVER] Worker {} ({}) unreachable ({}), removing and reassigning {} URL(s) of job {}",
                        current.getWorkerId(), current.getNodeName(), ex.getMessage(), batch.size(), jobId);
                activeWorkers.remove(current.getWorkerId(), current);

                ActiveWorkerSession next = activeWorkers.values().stream()
                        .filter(s -> !tried.contains(s.getWorkerId()))
                        .findFirst()
                        .orElse(null);

                if (next != null) {
                    currentFromName = current.getNodeName() + " (#" + current.getWorkerId() + ")";
                    currentReason = "Mất kết nối RMI khi giao việc";
                    broadcastFailoverEvent(jobId, current.getWorkerId(), current.getNodeName(),
                            batch.size(), List.of(next.getNodeName()), currentReason);
                }
                current = next;
            }
        }
        log.error("[FAILOVER] No worker available to take over {} URL(s) of job {}; marking job FAILED",
                batch.size(), jobId);
        jobProgressService.markFailed(jobId);
    }

    // --------------------------------------------------- Mid-Scan Failover

    private void registerPendingUrls(int workerId, int jobId, List<String> urls) {
        pendingWorkByWorker
                .computeIfAbsent(workerId, k -> new ConcurrentHashMap<>())
                .computeIfAbsent(jobId, k -> ConcurrentHashMap.newKeySet())
                .addAll(urls);
    }

    private void unregisterPendingUrls(int workerId, int jobId, List<String> urls) {
        ConcurrentHashMap<Integer, Set<String>> workerJobs = pendingWorkByWorker.get(workerId);
        if (workerJobs == null) {
            return;
        }
        Set<String> pending = workerJobs.get(jobId);
        if (pending != null) {
            pending.removeAll(urls);
            if (pending.isEmpty()) {
                workerJobs.remove(jobId, pending);
            }
        }
    }

    private void markUrlCompleted(int workerId, int jobId, String url) {
        if (url == null) {
            return;
        }
        ConcurrentHashMap<Integer, Set<String>> workerJobs = pendingWorkByWorker.get(workerId);
        if (workerJobs == null) {
            return;
        }
        Set<String> pending = workerJobs.get(jobId);
        if (pending != null) {
            pending.remove(url);
            if (pending.isEmpty()) {
                workerJobs.remove(jobId, pending);
            }
        }
    }

    /**
     * Reassigns any unfinished URLs that belonged to a worker who disconnected, was kicked,
     * or timed out mid-scan across all remaining online workers.
     */
    private void reassignPendingWorkFromWorker(int deadWorkerId, String deadWorkerName, String reason) {
        ConcurrentHashMap<Integer, Set<String>> orphanedJobs = pendingWorkByWorker.remove(deadWorkerId);
        if (orphanedJobs == null || orphanedJobs.isEmpty()) {
            return;
        }

        for (Map.Entry<Integer, Set<String>> entry : orphanedJobs.entrySet()) {
            int jobId = entry.getKey();
            List<String> remainingUrls = new ArrayList<>(entry.getValue());
            if (remainingUrls.isEmpty()) {
                continue;
            }

            List<ActiveWorkerSession> survivors = getOnlineWorkers();
            if (survivors.isEmpty()) {
                log.error("[FAILOVER] Worker {} ({}) disconnected ({}) with {} unfinished URL(s) of job #{}, "
                                + "no active worker remaining — marking job FAILED",
                        deadWorkerId, deadWorkerName, reason, remainingUrls.size(), jobId);
                jobProgressService.markFailed(jobId);
                broadcastFailoverEvent(jobId, deadWorkerId, deadWorkerName,
                        remainingUrls.size(), List.of(), reason + " (không còn Worker nào online)");
                continue;
            }

            List<List<String>> splitBatches = new ArrayList<>(survivors.size());
            for (int i = 0; i < survivors.size(); i++) {
                splitBatches.add(new ArrayList<>());
            }
            for (int i = 0; i < remainingUrls.size(); i++) {
                splitBatches.get(i % survivors.size()).add(remainingUrls.get(i));
            }

            List<String> targetNames = new ArrayList<>();
            for (int i = 0; i < survivors.size(); i++) {
                if (!splitBatches.get(i).isEmpty()) {
                    targetNames.add(survivors.get(i).getNodeName());
                }
            }

            log.warn("[FAILOVER] Worker {} ({}) unreachable/disconnected ({}), removing and reassigning "
                            + "{} unfinished URL(s) of job #{} to active worker(s): {}",
                    deadWorkerId, deadWorkerName, reason, remainingUrls.size(), jobId,
                    String.join(", ", targetNames));

            broadcastFailoverEvent(jobId, deadWorkerId, deadWorkerName,
                    remainingUrls.size(), targetNames, reason);

            String fromLabel = deadWorkerName + " (#" + deadWorkerId + ")";
            for (int i = 0; i < survivors.size(); i++) {
                List<String> subBatch = splitBatches.get(i);
                if (subBatch.isEmpty()) {
                    continue;
                }
                ActiveWorkerSession target = survivors.get(i);
                CompletableFuture.runAsync(() ->
                        deliverWithFailover(target, jobId, subBatch, fromLabel, reason));
            }
        }
    }

    private void broadcastFailoverEvent(
            int jobId,
            int fromWorkerId,
            String fromWorkerName,
            int reassignedCount,
            List<String> targetWorkers,
            String reason) {
        String targetsText = targetWorkers.isEmpty()
                ? "Không có Worker thay thế"
                : targetWorkers.stream().collect(Collectors.joining(", "));

        String message = targetWorkers.isEmpty()
                ? String.format("Failover Job #%d: %s (#%d) ngắt kết nối (%s) khi còn %d URL chưa xong — không còn Worker online!",
                jobId, fromWorkerName, fromWorkerId, reason, reassignedCount)
                : String.format("Failover Job #%d: %s (#%d) ngắt kết nối (%s) — đã tự động dồn %d URL chưa quét xong sang: %s",
                jobId, fromWorkerName, fromWorkerId, reason, reassignedCount, targetsText);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jobId", jobId);
        payload.put("fromWorkerId", fromWorkerId);
        payload.put("fromWorkerName", fromWorkerName);
        payload.put("reassignedCount", reassignedCount);
        payload.put("targetWorkers", targetWorkers);
        payload.put("reason", reason);
        payload.put("message", message);
        payload.put("timestamp", System.currentTimeMillis());

        sseEmitterService.broadcast("failover-event", payload);
    }

    // --------------------------------------------------------------- Heartbeat

    @Scheduled(fixedRate = 15000)
    public void checkHeartbeats() {
        long now = System.currentTimeMillis();
        activeWorkers.values().forEach(s -> {
            if (now - s.getLastHeartbeat() > HEARTBEAT_TIMEOUT_MS) {
                if (activeWorkers.remove(s.getWorkerId(), s)) {
                    log.warn("[FAILOVER] Worker {} ({}) removed: no heartbeat for over 30s",
                            s.getWorkerId(), s.getNodeName());
                    reassignPendingWorkFromWorker(
                            s.getWorkerId(), s.getNodeName(), "Quá hạn heartbeat 30s (mất kết nối/crash)");
                }
            }
        });
    }

    private String resolveWorkerNameAndTouch(int workerId) {
        ActiveWorkerSession session = activeWorkers.get(workerId);
        if (session != null) {
            session.touch();
            return session.getNodeName();
        }
        return workerRepository.findById(workerId)
                .map(WorkerEntity::getNodeName)
                .orElse("worker-" + workerId);
    }

    private static String rootMessage(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }
}
