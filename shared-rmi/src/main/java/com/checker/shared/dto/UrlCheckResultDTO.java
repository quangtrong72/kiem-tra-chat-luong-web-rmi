package com.checker.shared.dto;

import java.io.Serializable;

public class UrlCheckResultDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private String url;
    private int httpStatus;
    private long responseTimeMs;
    private boolean sslValid;
    private int sslDaysRemaining;
    private String seoTitle;
    private boolean hasMetaDescription;
    private int h1Count;
    private String errorMessage;
    private int seoScore;
    private String seoGrade;
    private String resolvedIp;
    private long dnsLookupMs;
    private boolean hostReachable;

    public UrlCheckResultDTO() {
    }

    public UrlCheckResultDTO(
            String url,
            int httpStatus,
            long responseTimeMs,
            boolean sslValid,
            int sslDaysRemaining,
            String seoTitle,
            boolean hasMetaDescription,
            int h1Count,
            String errorMessage) {
        this.url = url;
        this.httpStatus = httpStatus;
        this.responseTimeMs = responseTimeMs;
        this.sslValid = sslValid;
        this.sslDaysRemaining = sslDaysRemaining;
        this.seoTitle = seoTitle;
        this.hasMetaDescription = hasMetaDescription;
        this.h1Count = h1Count;
        this.errorMessage = errorMessage;
    }

    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public int getHttpStatus() {
        return httpStatus;
    }

    public void setHttpStatus(int httpStatus) {
        this.httpStatus = httpStatus;
    }

    public long getResponseTimeMs() {
        return responseTimeMs;
    }

    public void setResponseTimeMs(long responseTimeMs) {
        this.responseTimeMs = responseTimeMs;
    }

    public boolean isSslValid() {
        return sslValid;
    }

    public void setSslValid(boolean sslValid) {
        this.sslValid = sslValid;
    }

    public int getSslDaysRemaining() {
        return sslDaysRemaining;
    }

    public void setSslDaysRemaining(int sslDaysRemaining) {
        this.sslDaysRemaining = sslDaysRemaining;
    }

    public String getSeoTitle() {
        return seoTitle;
    }

    public void setSeoTitle(String seoTitle) {
        this.seoTitle = seoTitle;
    }

    public boolean isHasMetaDescription() {
        return hasMetaDescription;
    }

    public void setHasMetaDescription(boolean hasMetaDescription) {
        this.hasMetaDescription = hasMetaDescription;
    }

    public int getH1Count() {
        return h1Count;
    }

    public void setH1Count(int h1Count) {
        this.h1Count = h1Count;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public int getSeoScore() {
        return seoScore;
    }

    public void setSeoScore(int seoScore) {
        this.seoScore = seoScore;
    }

    public String getSeoGrade() {
        return seoGrade;
    }

    public void setSeoGrade(String seoGrade) {
        this.seoGrade = seoGrade;
    }

    public String getResolvedIp() {
        return resolvedIp;
    }

    public void setResolvedIp(String resolvedIp) {
        this.resolvedIp = resolvedIp;
    }

    public long getDnsLookupMs() {
        return dnsLookupMs;
    }

    public void setDnsLookupMs(long dnsLookupMs) {
        this.dnsLookupMs = dnsLookupMs;
    }

    public boolean isHostReachable() {
        return hostReachable;
    }

    public void setHostReachable(boolean hostReachable) {
        this.hostReachable = hostReachable;
    }

    @Override
    public String toString() {
        return "UrlCheckResultDTO{"
                + "url='" + url + '\''
                + ", resolvedIp='" + resolvedIp + '\''
                + ", dnsLookupMs=" + dnsLookupMs
                + ", hostReachable=" + hostReachable
                + ", httpStatus=" + httpStatus
                + ", responseTimeMs=" + responseTimeMs
                + ", sslValid=" + sslValid
                + ", sslDaysRemaining=" + sslDaysRemaining
                + ", seoTitle='" + seoTitle + '\''
                + ", hasMetaDescription=" + hasMetaDescription
                + ", h1Count=" + h1Count
                + ", seoScore=" + seoScore
                + ", seoGrade='" + seoGrade + '\''
                + ", errorMessage='" + errorMessage + '\''
                + '}';
    }
}
