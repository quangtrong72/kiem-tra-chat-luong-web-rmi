package com.checker.worker.rmi;

import com.checker.shared.dto.UrlCheckResultDTO;
import com.checker.shared.rmi.ServerRemoteInterface;
import com.checker.shared.rmi.WorkerCallbackInterface;
import com.checker.worker.service.UrlAnalyzerService;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Consumer;

public class WorkerCallbackImpl extends UnicastRemoteObject implements WorkerCallbackInterface {

    private static final long serialVersionUID = 1L;
    private static final int WORKER_THREAD_POOL_SIZE = 5;

    private final transient ServerRemoteInterface serverStub;
    private volatile int workerId = -1;
    private final transient UrlAnalyzerService analyzerService;
    private final transient Consumer<String> logger;
    private final transient Consumer<String> adminDisconnectHandler;
    private final transient ExecutorService scanExecutor;

    private final transient ConcurrentHashMap<Integer, List<Future<?>>> runningJobTasks =
            new ConcurrentHashMap<>();
    private final transient Set<Integer> cancelledJobs = ConcurrentHashMap.newKeySet();
    private volatile boolean stopped = false;

    public WorkerCallbackImpl(
            int callbackPort,
            ServerRemoteInterface serverStub,
            UrlAnalyzerService analyzerService,
            Consumer<String> logger,
            Consumer<String> adminDisconnectHandler) throws RemoteException {
        super(callbackPort);
        this.serverStub = serverStub;
        this.analyzerService = analyzerService;
        this.logger = logger;
        this.adminDisconnectHandler = adminDisconnectHandler;
        this.scanExecutor = Executors.newFixedThreadPool(WORKER_THREAD_POOL_SIZE);
    }

    public void setWorkerId(int workerId) {
        this.workerId = workerId;
    }

    @Override
    public void assignUrlBatch(int jobId, List<String> urls) throws RemoteException {
        if (stopped) {
            return;
        }
        if (urls == null || urls.isEmpty()) {
            log("[Callback] Nhận Job #" + jobId + " nhưng danh sách URL rỗng.");
            return;
        }

        cancelledJobs.remove(jobId);
        List<String> urlCopy = new ArrayList<>(urls);
        log("[Callback] Nhận Job #" + jobId + " gồm " + urlCopy.size()
                + " URL từ Server. Bắt đầu quét song song (5 luồng, nộp ngay từng URL)...");

        submitUrlsToPool(jobId, urlCopy);
    }

    @Override
    public void assignFailoverBatch(int jobId, List<String> urls, String fromWorkerName, String reason)
            throws RemoteException {
        if (stopped) {
            return;
        }
        if (urls == null || urls.isEmpty()) {
            return;
        }

        cancelledJobs.remove(jobId);
        List<String> urlCopy = new ArrayList<>(urls);
        String source = (fromWorkerName != null && !fromWorkerName.isBlank()) ? fromWorkerName : "Worker khác";
        String why = (reason != null && !reason.isBlank()) ? reason : "mất kết nối";

        log("====================================================================");
        log("[FAILOVER] NHẬN BÀN GIAO TỪ " + source + " (" + why + ")");
        log("[FAILOVER] Tiếp nhận thêm " + urlCopy.size() + " URL chưa quét xong của Job #" + jobId + "!");
        log("====================================================================");

        submitUrlsToPool(jobId, urlCopy);
    }

    private void submitUrlsToPool(int jobId, List<String> urls) {
        List<Future<?>> taskFutures = runningJobTasks.computeIfAbsent(
                jobId, k -> Collections.synchronizedList(new ArrayList<>()));

        for (String url : urls) {
            Future<?> future = scanExecutor.submit(() -> executeSingleUrl(jobId, url));
            taskFutures.add(future);
        }
    }

    private void executeSingleUrl(int jobId, String url) {
        if (stopped || cancelledJobs.contains(jobId) || Thread.currentThread().isInterrupted()) {
            return;
        }

        try {
            log("  -> [Job #" + jobId + "] Đang quét: " + url);
            UrlCheckResultDTO result = analyzerService.analyze(url);

            if (stopped || cancelledJobs.contains(jobId) || Thread.currentThread().isInterrupted()) {
                log("  [STOP] Bỏ qua kết quả " + url + " vì Worker đã dừng / Job #" + jobId + " bị hủy.");
                return;
            }

            serverStub.submitSingleResult(jobId, workerId, result);
            log("  <- [Job #" + jobId + "] Đã nộp: " + url
                    + " | IP=" + (result.getResolvedIp() != null ? result.getResolvedIp() : "N/A")
                    + " (DNS " + result.getDnsLookupMs() + "ms, " + (result.isHostReachable() ? "Ping OK" : "No ICMP") + ")"
                    + " | HTTP=" + result.getHttpStatus()
                    + " | " + result.getResponseTimeMs() + "ms"
                    + " | SSL=" + (result.isSslValid() ? "OK(" + result.getSslDaysRemaining() + "d)" : "INVALID")
                    + " | SEO=" + result.getSeoScore() + " (" + result.getSeoGrade() + ")"
                    + (result.getErrorMessage() != null ? " | Err=" + result.getErrorMessage() : ""));
        } catch (Exception ex) {
            if (stopped || cancelledJobs.contains(jobId) || Thread.currentThread().isInterrupted()) {
                log("  [STOP] Dừng quét " + url + " (Job #" + jobId + ").");
            } else {
                log("[ERROR] Lỗi khi quét/nộp URL " + url + " (Job #" + jobId + "): " + ex.getMessage());
            }
        } finally {
            cleanupCompletedJobIfDone(jobId);
        }
    }

    private void cleanupCompletedJobIfDone(int jobId) {
        List<Future<?>> futures = runningJobTasks.get(jobId);
        if (futures == null) {
            return;
        }
        synchronized (futures) {
            boolean allDone = futures.stream().allMatch(Future::isDone);
            if (allDone) {
                runningJobTasks.remove(jobId, futures);
            }
        }
    }

    @Override
    public void cancelJob(int jobId) throws RemoteException {
        cancelledJobs.add(jobId);
        List<Future<?>> futures = runningJobTasks.remove(jobId);
        int cancelledCount = 0;
        if (futures != null) {
            synchronized (futures) {
                for (Future<?> f : futures) {
                    if (!f.isDone() && f.cancel(true)) {
                        cancelledCount++;
                    }
                }
            }
        }
        log("[CANCEL] Nhận lệnh hủy Job #" + jobId + " từ Server — đã hủy " + cancelledCount + " luồng đang chạy.");
    }

    @Override
    public void disconnectByAdmin(String reason) throws RemoteException {
        stopped = true;
        String displayReason = (reason == null || reason.isBlank()) ? "Ngắt kết nối bởi quản trị viên" : reason;
        log("====================================================================");
        log("[ADMIN KICK] BỊ NGẮT KẾT NỐI TỪ SERVER!");
        log("[ADMIN KICK] Lý do: " + displayReason);
        log("====================================================================");

        // Cancel all running tasks across all jobs
        for (Integer jobId : new ArrayList<>(runningJobTasks.keySet())) {
            cancelledJobs.add(jobId);
            List<Future<?>> futures = runningJobTasks.remove(jobId);
            if (futures != null) {
                synchronized (futures) {
                    for (Future<?> f : futures) {
                        f.cancel(true);
                    }
                }
            }
        }

        // Run local cleanup asynchronously so the RMI call returns cleanly to Server
        if (adminDisconnectHandler != null) {
            CompletableFuture.runAsync(() -> adminDisconnectHandler.accept(displayReason));
        }
    }

    @Override
    public boolean ping() throws RemoteException {
        return true;
    }

    public void shutdown() {
        stopped = true;
        for (List<Future<?>> futures : runningJobTasks.values()) {
            synchronized (futures) {
                for (Future<?> f : futures) {
                    f.cancel(true);
                }
            }
        }
        runningJobTasks.clear();
        scanExecutor.shutdownNow();
    }

    private void log(String message) {
        if (logger != null) {
            logger.accept(message);
        }
    }
}
