package com.checker.server.service;

import com.checker.shared.dto.UrlCheckResultDTO;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

@Service
public class DiscordAlertService {

    private static final Logger log = LoggerFactory.getLogger(DiscordAlertService.class);
    private static final int COLOR_RED = 15158332;
    private static final int COLOR_YELLOW = 16776960;

    private final ObjectMapper objectMapper;
    private final HttpClient httpClient;

    @Value("${discord.webhook.url:}")
    private String webhookUrl;

    public DiscordAlertService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @PostConstruct
    public void logConfigStatus() {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            log.info("Discord Webhook alert is DISABLED (discord.webhook.url is empty)");
        } else {
            log.info("Discord Webhook alert is ENABLED");
        }
    }

    public void sendAlert(String jobName, String workerName, UrlCheckResultDTO result) {
        if (webhookUrl == null || webhookUrl.isBlank() || result == null) {
            return;
        }

        boolean isHttps = result.getUrl() != null && result.getUrl().toLowerCase().startsWith("https://");
        boolean isHttpError = result.getHttpStatus() != 200;
        boolean isSslInvalid = isHttps && !result.isSslValid();
        boolean isSslExpiringSoon = isHttps && result.isSslValid() && result.getSslDaysRemaining() < 15;

        if (!isHttpError && !isSslInvalid && !isSslExpiringSoon) {
            return;
        }

        boolean isCritical = isHttpError || isSslInvalid;
        int color = isCritical ? COLOR_RED : COLOR_YELLOW;
        String title = isCritical
                ? "Cảnh báo sự cố Uptime / SSL"
                : "Cảnh báo chứng chỉ SSL sắp hết hạn";

        String httpStatusText = result.getHttpStatus() > 0
                ? String.valueOf(result.getHttpStatus())
                : "ERROR / TIMEOUT";

        String sslStatusText;
        if (!isHttps) {
            sslStatusText = "HTTP (Không dùng SSL)";
        } else if (result.isSslValid()) {
            sslStatusText = "Hợp lệ (" + result.getSslDaysRemaining() + " ngày còn lại)";
        } else {
            sslStatusText = "Không hợp lệ (" + result.getSslDaysRemaining() + " ngày)";
        }

        String errorDetail = (result.getErrorMessage() != null && !result.getErrorMessage().isBlank())
                ? result.getErrorMessage()
                : (isHttpError ? "HTTP Status khác 200" : (isSslInvalid ? "Chứng chỉ SSL không hợp lệ" : "SSL sắp hết hạn (< 15 ngày)"));

        CompletableFuture.runAsync(() -> {
            try {
                List<Map<String, Object>> fields = new ArrayList<>();
                fields.add(field("Tên Job", jobName != null ? jobName : "N/A", true));
                fields.add(field("Node phát hiện", workerName != null ? workerName : "N/A", true));
                fields.add(field("URL", result.getUrl() != null ? result.getUrl() : "N/A", false));
                fields.add(field("HTTP Status", httpStatusText, true));
                fields.add(field("Trạng thái SSL", sslStatusText, true));
                fields.add(field("Chi tiết lỗi", errorDetail, false));

                Map<String, Object> embed = new LinkedHashMap<>();
                embed.put("title", title);
                embed.put("color", color);
                embed.put("fields", fields);
                embed.put("timestamp", Instant.now().toString());

                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("embeds", List.of(embed));

                String jsonBody = objectMapper.writeValueAsString(payload);

                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(webhookUrl.trim()))
                        .timeout(Duration.ofSeconds(10))
                        .header("Content-Type", "application/json")
                        .header("User-Agent", "DistributedUptimeChecker/1.0")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody))
                        .build();

                HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    log.warn("Discord webhook returned HTTP {}: {}", response.statusCode(), response.body());
                } else {
                    log.info("Discord alert sent successfully for URL {} (HTTP {})", result.getUrl(), response.statusCode());
                }
            } catch (Exception ex) {
                log.warn("Failed to send Discord alert for URL {}: {}", result.getUrl(), ex.getMessage());
            }
        });
    }

    private Map<String, Object> field(String name, String value, boolean inline) {
        Map<String, Object> f = new LinkedHashMap<>();
        f.put("name", name);
        f.put("value", value);
        f.put("inline", inline);
        return f;
    }
}
