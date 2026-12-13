package com.checker.server.controller;

import com.checker.server.entity.ScanJobEntity;
import com.checker.server.entity.ScanResultEntity;
import com.checker.server.repository.ScanJobRepository;
import com.checker.server.repository.ScanResultRepository;
import com.checker.server.rmi.ServerRemoteImpl;
import com.checker.server.service.SseEmitterService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api")
public class DashboardRestController {

    private final ServerRemoteImpl serverRemote;
    private final ScanJobRepository jobRepository;
    private final ScanResultRepository resultRepository;
    private final SseEmitterService sseEmitterService;

    public DashboardRestController(ServerRemoteImpl serverRemote,
                                   ScanJobRepository jobRepository,
                                   ScanResultRepository resultRepository,
                                   SseEmitterService sseEmitterService) {
        this.serverRemote = serverRemote;
        this.jobRepository = jobRepository;
        this.resultRepository = resultRepository;
        this.sseEmitterService = sseEmitterService;
    }

    public record CreateJobRequest(String jobName, String scanMode, String urlsText) {
    }

    public record OnlineWorkerView(
            int workerId,
            String username,
            String nodeName,
            String region,
            String ip,
            long connectedAt,
            long lastHeartbeat,
            double cpuUsagePercent,
            long usedRamMb,
            long maxRamMb) {
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamEvents() {
        return sseEmitterService.createEmitter();
    }

    @GetMapping("/workers")
    public List<OnlineWorkerView> getOnlineWorkers() {
        return serverRemote.getOnlineWorkers().stream()
                .map(s -> new OnlineWorkerView(
                        s.getWorkerId(),
                        s.getUsername(),
                        s.getNodeName(),
                        s.getRegion(),
                        s.getIp(),
                        s.getConnectedAt(),
                        s.getLastHeartbeat(),
                        s.getCpuUsagePercent(),
                        s.getUsedRamMb(),
                        s.getMaxRamMb()))
                .toList();
    }

    @PostMapping("/workers/{workerId}/kick")
    public ResponseEntity<Map<String, Object>> kickWorker(
            @PathVariable("workerId") int workerId,
            @RequestParam(value = "reason", required = false) String reason) {
        String kickReason = (reason == null || reason.isBlank()) ? "Bị ngắt kết nối bởi Admin" : reason.trim();
        boolean kicked = serverRemote.kickWorker(workerId, kickReason);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("workerId", workerId);
        body.put("kicked", kicked);
        if (!kicked) {
            body.put("message", "Worker không còn online");
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(body);
        }
        body.put("message", "Đã gửi lệnh ngắt kết nối tới Worker #" + workerId);
        return ResponseEntity.ok(body);
    }

    @PostMapping("/workers/kick-all")
    public ResponseEntity<Map<String, Object>> kickAllWorkers(
            @RequestParam(value = "reason", required = false) String reason) {
        String kickReason = (reason == null || reason.isBlank())
                ? "Admin ngắt kết nối toàn bộ Worker"
                : reason.trim();
        int count = serverRemote.kickAllWorkers(kickReason);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("kickedCount", count);
        body.put("message", count > 0
                ? "Đã ngắt kết nối " + count + " Worker khỏi Server."
                : "Không có Worker nào đang online.");
        return ResponseEntity.ok(body);
    }

    @GetMapping("/jobs")
    public List<ScanJobEntity> getJobs() {
        return jobRepository.findAllByOrderByIdDesc();
    }

    @GetMapping("/jobs/{jobId}/results")
    public List<ScanResultEntity> getJobResults(@PathVariable("jobId") Integer jobId) {
        return resultRepository.findByJobIdOrderByIdAsc(jobId);
    }

    @PostMapping("/jobs/{jobId}/cancel")
    public ResponseEntity<?> cancelJob(@PathVariable("jobId") Integer jobId) {
        ScanJobEntity updated = serverRemote.cancelJob(jobId);
        if (updated == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", "Không tìm thấy Job #" + jobId));
        }
        return ResponseEntity.ok(updated);
    }

    @GetMapping("/jobs/{jobId}/export")
    public ResponseEntity<byte[]> exportJobCsv(@PathVariable("jobId") Integer jobId) {
        List<ScanResultEntity> results = resultRepository.findByJobIdOrderByIdAsc(jobId);

        StringBuilder sb = new StringBuilder();
        // UTF-8 BOM for proper Vietnamese rendering in Microsoft Excel
        sb.append('\uFEFF');
        sb.append("ID,URL,Resolved IP,DNS (ms),Host Reachable,Node,HTTP Status,Latency (ms),SSL Valid,SSL Days Remaining,SEO Score,SEO Grade,SEO Title,Has Meta Description,H1 Count,Error Message,Checked At\r\n");

        for (ScanResultEntity r : results) {
            sb.append(csvCell(r.getId())).append(',')
              .append(csvCell(r.getUrl())).append(',')
              .append(csvCell(r.getResolvedIp())).append(',')
              .append(csvCell(r.getDnsLookupMs())).append(',')
              .append(csvCell(r.getHostReachable())).append(',')
              .append(csvCell(r.getWorkerName())).append(',')
              .append(csvCell(r.getHttpStatus())).append(',')
              .append(csvCell(r.getResponseTimeMs())).append(',')
              .append(csvCell(r.getSslValid())).append(',')
              .append(csvCell(r.getSslDaysRemaining())).append(',')
              .append(csvCell(r.getSeoScore())).append(',')
              .append(csvCell(r.getSeoGrade())).append(',')
              .append(csvCell(r.getSeoTitle())).append(',')
              .append(csvCell(r.getHasMetaDescription())).append(',')
              .append(csvCell(r.getH1Count())).append(',')
              .append(csvCell(r.getErrorMessage())).append(',')
              .append(csvCell(r.getCheckedAt())).append("\r\n");
        }

        byte[] csvBytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"job-" + jobId + ".csv\"")
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .body(csvBytes);
    }

    @PostMapping("/jobs")
    public ResponseEntity<?> createJob(@RequestBody CreateJobRequest request) {
        if (request == null || request.urlsText() == null || request.urlsText().isBlank()) {
            return error("urlsText must not be empty");
        }
        String mode = request.scanMode() == null ? "" : request.scanMode().trim().toUpperCase();
        if (!ServerRemoteImpl.MODE_LOAD_BALANCE.equals(mode)
                && !ServerRemoteImpl.MODE_MULTI_REGION.equals(mode)) {
            return error("scanMode must be LOAD_BALANCE or MULTI_REGION");
        }

        Set<String> urlSet = new LinkedHashSet<>();
        for (String token : request.urlsText().split("[\\s,;]+")) {
            String u = token.trim();
            if (u.isEmpty()) {
                continue;
            }
            if (!u.contains("://")) {
                u = "https://" + u;
            }
            urlSet.add(u);
        }
        if (urlSet.isEmpty()) {
            return error("No valid URL found in urlsText");
        }
        List<String> urls = List.copyOf(urlSet);

        String name = (request.jobName() == null || request.jobName().isBlank())
                ? "Job " + System.currentTimeMillis()
                : request.jobName().trim();
        if (name.length() > 150) {
            name = name.substring(0, 150);
        }

        ScanJobEntity job = new ScanJobEntity();
        job.setJobName(name);
        job.setScanMode(mode);
        job.setTotalUrls(urls.size());
        job.setCompletedUrls(0);
        job.setStatus("RUNNING");
        job = jobRepository.save(job);

        serverRemote.dispatchJob(job.getId(), mode, urls);

        ScanJobEntity fresh = jobRepository.findById(job.getId()).orElse(job);
        return ResponseEntity.status(HttpStatus.CREATED).body(fresh);
    }

    private ResponseEntity<Map<String, String>> error(String message) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("error", message);
        return ResponseEntity.badRequest().body(body);
    }

    private static String csvCell(Object value) {
        if (value == null) {
            return "";
        }
        String text = String.valueOf(value);
        if (text.contains(",") || text.contains("\"") || text.contains("\n") || text.contains("\r")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
