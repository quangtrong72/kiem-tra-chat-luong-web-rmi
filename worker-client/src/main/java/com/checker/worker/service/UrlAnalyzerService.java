package com.checker.worker.service;

import com.checker.shared.dto.UrlCheckResultDTO;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collections;

public class UrlAnalyzerService {

    private static final int TIMEOUT_SECONDS = 10;
    private static final int TIMEOUT_MS = TIMEOUT_SECONDS * 1000;
    private static final String USER_AGENT =
            "Mozilla/5.0 (compatible; DistributedUptimeChecker/1.0)";

    private final HttpClient httpClient;

    public UrlAnalyzerService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    public UrlCheckResultDTO analyze(String rawUrl) {
        UrlCheckResultDTO dto = new UrlCheckResultDTO();
        dto.setUrl(rawUrl);
        dto.setHttpStatus(-1);
        dto.setResponseTimeMs(0L);
        dto.setSslValid(false);
        dto.setSslDaysRemaining(0);
        dto.setSeoTitle("");
        dto.setHasMetaDescription(false);
        dto.setH1Count(0);
        dto.setSeoScore(0);
        dto.setSeoGrade("F");
        dto.setResolvedIp(null);
        dto.setDnsLookupMs(0L);
        dto.setHostReachable(false);
        dto.setErrorMessage(null);

        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                dto.setErrorMessage("Invalid URL: " + rawUrl);
                return dto;
            }
        } catch (IllegalArgumentException ex) {
            dto.setErrorMessage("Invalid URL syntax: " + ex.getMessage());
            return dto;
        }

        // 1. Network layer check using InetAddress (DNS resolution + ICMP/Echo reachability)
        checkNetworkLayer(uri, dto);

        // 2. Check SSL certificate if HTTPS
        if ("https".equalsIgnoreCase(uri.getScheme())) {
            checkSslCertificate(uri, dto);
        }

        // 3. Execute HTTP request and measure latency with System.nanoTime()
        long startNanos = System.nanoTime();
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(uri)
                    .timeout(Duration.ofSeconds(TIMEOUT_SECONDS))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .GET()
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;

            dto.setHttpStatus(response.statusCode());
            dto.setResponseTimeMs(elapsedMs);

            String body = response.body();
            if (body != null && !body.isBlank()) {
                parseSeoMetadata(body, dto);
            }
        } catch (Exception ex) {
            long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
            dto.setHttpStatus(-1);
            dto.setResponseTimeMs(elapsedMs);
            dto.setErrorMessage(formatException(ex));
        }

        // 3. Calculate SEO score (0-100) and grade (A/B/C/F)
        calculateSeoScoreAndGrade(dto);

        return dto;
    }

    private void calculateSeoScoreAndGrade(UrlCheckResultDTO dto) {
        int score = 0;

        String title = dto.getSeoTitle();
        if (title != null && !title.isBlank()) {
            int len = title.trim().length();
            if (len >= 30 && len <= 60) {
                score += 25;
            } else {
                score += 15;
            }
        }

        if (dto.isHasMetaDescription()) {
            score += 25;
        }

        if (dto.getH1Count() == 1) {
            score += 20;
        }

        if (dto.isSslValid()) {
            score += 15;
        }

        if (dto.getHttpStatus() > 0 && dto.getResponseTimeMs() < 500) {
            score += 15;
        }

        dto.setSeoScore(score);

        String grade;
        if (score >= 85) {
            grade = "A";
        } else if (score >= 70) {
            grade = "B";
        } else if (score >= 50) {
            grade = "C";
        } else {
            grade = "F";
        }
        dto.setSeoGrade(grade);
    }

    private void checkNetworkLayer(URI uri, UrlCheckResultDTO dto) {
        String host = uri.getHost();
        long dnsStartNanos = System.nanoTime();
        try {
            InetAddress address = InetAddress.getByName(host);
            long dnsMs = (System.nanoTime() - dnsStartNanos) / 1_000_000L;
            dto.setResolvedIp(address.getHostAddress());
            dto.setDnsLookupMs(dnsMs);

            boolean reachable = address.isReachable(3000);
            dto.setHostReachable(reachable);
        } catch (UnknownHostException ex) {
            long dnsMs = (System.nanoTime() - dnsStartNanos) / 1_000_000L;
            dto.setResolvedIp(null);
            dto.setDnsLookupMs(dnsMs);
            dto.setHostReachable(false);
        } catch (Exception ex) {
            dto.setHostReachable(false);
        }
    }

    private void checkSslCertificate(URI uri, UrlCheckResultDTO dto) {
        String host = uri.getHost();
        int port = uri.getPort() > 0 ? uri.getPort() : 443;

        final X509Certificate[][] capturedChain = new X509Certificate[1][];
        final boolean[] trustedBySystem = new boolean[]{false};

        try {
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((KeyStore) null);

            X509TrustManager defaultTm = null;
            for (TrustManager tm : tmf.getTrustManagers()) {
                if (tm instanceof X509TrustManager x509Tm) {
                    defaultTm = x509Tm;
                    break;
                }
            }

            final X509TrustManager systemTrustManager = defaultTm;
            X509TrustManager inspectingTm = new X509TrustManager() {
                @Override
                public void checkClientTrusted(X509Certificate[] chain, String authType) {
                }

                @Override
                public void checkServerTrusted(X509Certificate[] chain, String authType) {
                    capturedChain[0] = chain;
                    if (systemTrustManager != null) {
                        try {
                            systemTrustManager.checkServerTrusted(chain, authType);
                            trustedBySystem[0] = true;
                        } catch (CertificateException ignored) {
                            trustedBySystem[0] = false;
                        }
                    }
                }

                @Override
                public X509Certificate[] getAcceptedIssuers() {
                    return new X509Certificate[0];
                }
            };

            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{inspectingTm}, null);
            SSLSocketFactory factory = sslContext.getSocketFactory();

            try (SSLSocket socket = (SSLSocket) factory.createSocket()) {
                SSLParameters params = socket.getSSLParameters();
                params.setServerNames(Collections.singletonList(new SNIHostName(host)));
                socket.setSSLParameters(params);

                socket.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
                socket.setSoTimeout(TIMEOUT_MS);
                socket.startHandshake();

                X509Certificate leafCert = null;
                if (capturedChain[0] != null && capturedChain[0].length > 0) {
                    leafCert = capturedChain[0][0];
                } else {
                    Certificate[] peerCerts = socket.getSession().getPeerCertificates();
                    if (peerCerts != null && peerCerts.length > 0 && peerCerts[0] instanceof X509Certificate x509) {
                        leafCert = x509;
                    }
                }

                if (leafCert != null) {
                    Instant notAfter = leafCert.getNotAfter().toInstant();
                    long daysRemaining = ChronoUnit.DAYS.between(Instant.now(), notAfter);
                    dto.setSslDaysRemaining((int) daysRemaining);

                    boolean dateValid;
                    try {
                        leafCert.checkValidity();
                        dateValid = true;
                    } catch (Exception ignored) {
                        dateValid = false;
                    }

                    dto.setSslValid(trustedBySystem[0] && dateValid && daysRemaining >= 0);
                }
            }
        } catch (Exception ex) {
            dto.setSslValid(false);
        }
    }

    private void parseSeoMetadata(String htmlBody, UrlCheckResultDTO dto) {
        Document doc = Jsoup.parse(htmlBody);

        String title = doc.title();
        if (title != null) {
            title = title.trim();
            if (title.length() > 255) {
                title = title.substring(0, 255);
            }
            dto.setSeoTitle(title);
        }

        Element metaDesc = doc.selectFirst("meta[name~=(?i)^description$]");
        boolean hasMeta = metaDesc != null && !metaDesc.attr("content").trim().isEmpty();
        dto.setHasMetaDescription(hasMeta);

        int h1Count = doc.select("h1").size();
        dto.setH1Count(h1Count);
    }

    private String formatException(Throwable ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String name = root.getClass().getSimpleName();
        String msg = root.getMessage();
        return (msg == null || msg.isBlank()) ? name : name + ": " + msg;
    }
}
