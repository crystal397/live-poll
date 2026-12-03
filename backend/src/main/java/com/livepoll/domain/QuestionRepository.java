package com.livepoll.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionRepository extends JpaRepository<Question, Long> {
    List<Question> findByEventIdOrderBySortOrderAsc(Long eventId);

    int countByEventId(Long eventId);
}
