package com.checker.server.repository;

import com.checker.server.entity.ScanResultEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ScanResultRepository extends JpaRepository<ScanResultEntity, Integer> {

    List<ScanResultEntity> findByJobIdOrderByIdAsc(Integer jobId);
}
