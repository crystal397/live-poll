package com.livepoll.domain;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ResponseRepository extends JpaRepository<Response, Long> {
    boolean existsByQuestionIdAndParticipantId(Long questionId, String participantId);

    List<Response> findByQuestionIdOrderByCreatedAtDescIdDesc(Long questionId);

    List<Response> findByQuestionIdInOrderByCreatedAtAscIdAsc(Collection<Long> questionIds);

    @Query("select count(distinct r.participantId) from Response r where r.questionId = :questionId")
    long countParticipants(@Param("questionId") Long questionId);

    @Modifying
    @Query("delete from Response r where r.questionId in :questionIds")
    int deleteByQuestionIds(@Param("questionIds") Collection<Long> questionIds);
}
