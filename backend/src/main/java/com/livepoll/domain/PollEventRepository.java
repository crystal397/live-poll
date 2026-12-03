package com.livepoll.domain;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PollEventRepository extends JpaRepository<PollEvent, Long> {
    Optional<PollEvent> findByCode(String code);

    boolean existsByCode(String code);

    List<PollEvent> findAllByOrderByCreatedAtDesc();
}
