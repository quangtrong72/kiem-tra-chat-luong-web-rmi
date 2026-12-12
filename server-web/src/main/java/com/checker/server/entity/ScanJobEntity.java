package com.checker.server.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "scan_jobs")
public class ScanJobEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(name = "job_name", length = 150)
    private String jobName;

    @Column(name = "scan_mode", length = 30)
    private String scanMode;

    @Column(name = "total_urls")
    private Integer totalUrls;

    @Column(name = "completed_urls")
    private Integer completedUrls = 0;

    @Column(name = "status", length = 20)
    private String status;

    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    public ScanJobEntity() {
    }

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public String getScanMode() {
        return scanMode;
    }

    public void setScanMode(String scanMode) {
        this.scanMode = scanMode;
    }

    public Integer getTotalUrls() {
        return totalUrls;
    }

    public void setTotalUrls(Integer totalUrls) {
        this.totalUrls = totalUrls;
    }

    public Integer getCompletedUrls() {
        return completedUrls;
    }

    public void setCompletedUrls(Integer completedUrls) {
        this.completedUrls = completedUrls;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
