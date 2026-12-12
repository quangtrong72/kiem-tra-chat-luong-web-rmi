package com.checker.server.repository;

import com.checker.server.entity.ScanJobEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ScanJobRepository extends JpaRepository<ScanJobEntity, Integer> {

    List<ScanJobEntity> findAllByOrderByIdDesc();

    /**
     * Atomic increment executed in the database (row-level lock), safe under concurrency.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ScanJobEntity j SET j.completedUrls = COALESCE(j.completedUrls, 0) + :delta WHERE j.id = :jobId")
    int incrementCompleted(@Param("jobId") Integer jobId, @Param("delta") int delta);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ScanJobEntity j SET j.totalUrls = :total WHERE j.id = :jobId")
    int updateTotalUrls(@Param("jobId") Integer jobId, @Param("total") int total);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE ScanJobEntity j SET j.status = :status WHERE j.id = :jobId AND j.status <> 'COMPLETED'")
    int updateStatus(@Param("jobId") Integer jobId, @Param("status") String status);
}
