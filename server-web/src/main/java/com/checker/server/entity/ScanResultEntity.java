package com.checker.server.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "scan_results")
public class ScanResultEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "job_id")
    private Integer jobId;

    @Column(name = "worker_id")
    private Integer workerId;

    @Column(name = "worker_name", length = 100)
    private String workerName;

    @Column(name = "url", columnDefinition = "TEXT")
    private String url;

    @Column(name = "resolved_ip", length = 64)
    private String resolvedIp;

    @Column(name = "dns_lookup_ms")
    private Long dnsLookupMs;

    @Column(name = "host_reachable")
    private Boolean hostReachable;

    @Column(name = "http_status")
    private Integer httpStatus;

    @Column(name = "response_time_ms")
    private Long responseTimeMs;

    @Column(name = "ssl_valid")
    private Boolean sslValid;

    @Column(name = "ssl_days_remaining")
    private Integer sslDaysRemaining;

    @Column(name = "seo_title", length = 255)
    private String seoTitle;

    @Column(name = "has_meta_description")
    private Boolean hasMetaDescription;

    @Column(name = "h1_count")
    private Integer h1Count;

    @Column(name = "seo_score")
    private Integer seoScore;

    @Column(name = "seo_grade", length = 5)
    private String seoGrade;

    @Column(name = "error_message", columnDefinition = "TEXT")
    private String errorMessage;

    @Column(name = "checked_at", insertable = false, updatable = false)
    private LocalDateTime checkedAt;

    public ScanResultEntity() {
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public Integer getJobId() {
        return jobId;
    }

    public void setJobId(Integer jobId) {
        this.jobId = jobId;
    }

    public Integer getWorkerId() {
        return workerId;
    }

    public void setWorkerId(Integer workerId) {
        this.workerId = workerId;
    }

    public String getWorkerName() {
        return workerName;
    }

    public void setWorkerName(String workerName) {
        this.workerName = workerName;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getResolvedIp() {
        return resolvedIp;
    }

    public void setResolvedIp(String resolvedIp) {
        this.resolvedIp = resolvedIp;
    }

    public Long getDnsLookupMs() {
        return dnsLookupMs;
    }

    public void setDnsLookupMs(Long dnsLookupMs) {
        this.dnsLookupMs = dnsLookupMs;
    }

    public Boolean getHostReachable() {
        return hostReachable;
    }

    public void setHostReachable(Boolean hostReachable) {
        this.hostReachable = hostReachable;
    }

    public Integer getHttpStatus() {
        return httpStatus;
    }

    public void setHttpStatus(Integer httpStatus) {
        this.httpStatus = httpStatus;
    }

    public Long getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(Long responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public Boolean getSslValid() {
        return sslValid;
    }

    public void setSslValid(Boolean sslValid) {
        this.sslValid = sslValid;
    }

    public Integer getSslDaysRemaining() {
        return sslDaysRemaining;
    }

    public void setSslDaysRemaining(Integer sslDaysRemaining) {
        this.sslDaysRemaining = sslDaysRemaining;
    }

    public String getSeoTitle() {
        return seoTitle;
    }

    public void setSeoTitle(String seoTitle) {
        this.seoTitle = seoTitle;
    }

    public Boolean getHasMetaDescription() {
        return hasMetaDescription;
    }

    public void setHasMetaDescription(Boolean hasMetaDescription) {
        this.hasMetaDescription = hasMetaDescription;
    }

    public Integer getH1Count() {
        return h1Count;
    }

    public void setH1Count(Integer h1Count) {
        this.h1Count = h1Count;
    }

    public Integer getSeoScore() {
        return seoScore;
    }

    public void setSeoScore(Integer seoScore) {
        this.seoScore = seoScore;
    }

    public String getSeoGrade() {
        return seoGrade;
    }

    public void setSeoGrade(String seoGrade) {
        this.seoGrade = seoGrade;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public LocalDateTime getCheckedAt() {
        return checkedAt;
    }

    public void setCheckedAt(LocalDateTime checkedAt) {
        this.checkedAt = checkedAt;
    }
}
