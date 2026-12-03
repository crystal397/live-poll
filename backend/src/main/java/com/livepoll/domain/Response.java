package com.livepoll.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "poll_response")
public class Response {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "question_id", nullable = false)
    private Long questionId;

    @Column(name = "participant_id", nullable = false, length = 64)
    private String participantId;

    /** 워드클라우드·주관식은 글자 그대로, 객관식은 보기 번호(0부터), 척도는 숫자. */
    @Column(nullable = false, length = 500)
    private String answer;

    /** 관리자가 숨긴 답변은 결과 화면에서 빠진다. */
    @Column(nullable = false)
    private boolean hidden;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Response() {
    }

    public Response(Long questionId, String participantId, String answer) {
        this.questionId = questionId;
        this.participantId = participantId;
        this.answer = answer;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getQuestionId() { return questionId; }
    public String getParticipantId() { return participantId; }
    public String getAnswer() { return answer; }
    public boolean isHidden() { return hidden; }
    public void setHidden(boolean hidden) { this.hidden = hidden; }
    public Instant getCreatedAt() { return createdAt; }
}
