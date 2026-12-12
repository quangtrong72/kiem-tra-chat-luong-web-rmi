package com.checker.server.repository;

import com.checker.server.entity.WorkerEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface WorkerRepository extends JpaRepository<WorkerEntity, Integer> {

    Optional<WorkerEntity> findByUsername(String username);
}
