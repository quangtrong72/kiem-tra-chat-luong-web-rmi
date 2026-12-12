package com.checker.server.service;

import com.checker.server.entity.ScanJobEntity;
import com.checker.server.entity.ScanResultEntity;
import com.checker.server.repository.ScanJobRepository;
import com.checker.server.repository.ScanResultRepository;
import com.checker.shared.dto.UrlCheckResultDTO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Transactional DB operations for job progress. Kept separate from the RMI-exported
 * object so that Spring never has to proxy the UnicastRemoteObject.
 */
@Service
public class JobProgressService {

    public record SavedSingleResult(ScanJobEntity job, ScanResultEntity result) {
    }

    private final ScanJobRepository jobRepository;
    private final ScanResultRepository resultRepository;

    public JobProgressService(ScanJobRepository jobRepository, ScanResultRepository resultRepository) {
        this.jobRepository = jobRepository;
        this.resultRepository = resultRepository;
    }

    @Transactional
    public SavedSingleResult saveSingleResult(int jobId, int workerId, String workerName, UrlCheckResultDTO dto) {
        ScanResultEntity entity = toEntity(jobId, workerId, workerName, dto);
        entity = resultRepository.saveAndFlush(entity);

        jobRepository.incrementCompleted(jobId, 1);
        ScanJobEntity job = jobRepository.findById(jobId).orElse(null);
        if (job != null
                && !"CANCELLED".equals(job.getStatus())
                && job.getTotalUrls() != null
                && job.getCompletedUrls() != null
                && job.getCompletedUrls() >= job.getTotalUrls()) {
            job.setStatus("COMPLETED");
            job = jobRepository.save(job);
        }
        return new SavedSingleResult(job, entity);
    }

    /**
     * Saves batch results then atomically increments completed_urls (row lock held until commit,
     * so concurrent submissions are serialized). Marks the job COMPLETED when done.
     */
    @Transactional
    public void saveResults(int jobId, int workerId, String workerName, List<UrlCheckResultDTO> results) {
        if (results == null || results.isEmpty()) {
            return;
        }
        List<ScanResultEntity> entities = new ArrayList<>(results.size());
        for (UrlCheckResultDTO dto : results) {
            entities.add(toEntity(jobId, workerId, workerName, dto));
        }
        resultRepository.saveAll(entities);
        resultRepository.flush();

        jobRepository.incrementCompleted(jobId, entities.size());
        ScanJobEntity job = jobRepository.findById(jobId).orElse(null);
        if (job != null
                && !"CANCELLED".equals(job.getStatus())
                && job.getTotalUrls() != null
                && job.getCompletedUrls() != null
                && job.getCompletedUrls() >= job.getTotalUrls()) {
            job.setStatus("COMPLETED");
            jobRepository.save(job);
        }
    }

    @Transactional
    public void updateTotalUrls(int jobId, int total) {
        jobRepository.updateTotalUrls(jobId, total);
    }

    @Transactional
    public void markFailed(int jobId) {
        jobRepository.updateStatus(jobId, "FAILED");
    }

    @Transactional
    public ScanJobEntity markCancelled(int jobId) {
        jobRepository.updateStatus(jobId, "CANCELLED");
        return jobRepository.findById(jobId).orElse(null);
    }

    private ScanResultEntity toEntity(int jobId, int workerId, String workerName, UrlCheckResultDTO dto) {
        ScanResultEntity e = new ScanResultEntity();
        e.setJobId(jobId);
        e.setWorkerId(workerId);
        e.setWorkerName(workerName);
        e.setUrl(dto.getUrl());
        e.setResolvedIp(truncate(dto.getResolvedIp(), 64));
        e.setDnsLookupMs(dto.getDnsLookupMs());
        e.setHostReachable(dto.isHostReachable());
        e.setHttpStatus(dto.getHttpStatus());
        e.setResponseTimeMs(dto.getResponseTimeMs());
        e.setSslValid(dto.isSslValid());
        e.setSslDaysRemaining(dto.getSslDaysRemaining());
        e.setSeoTitle(truncate(dto.getSeoTitle(), 255));
        e.setHasMetaDescription(dto.isHasMetaDescription());
        e.setH1Count(dto.getH1Count());
        e.setSeoScore(dto.getSeoScore());
        e.setSeoGrade(truncate(dto.getSeoGrade(), 5));
        e.setErrorMessage(dto.getErrorMessage());
        return e;
    }

    private static String truncate(String s, int max) {
        if (s == null || s.length() <= max) {
            return s;
        }
        return s.substring(0, max);
    }
}
