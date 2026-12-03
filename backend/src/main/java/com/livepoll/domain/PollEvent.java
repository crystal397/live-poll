package com.livepoll.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "poll_event")
public class PollEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 6)
    private String code;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(name = "background_image", length = 100)
    private String backgroundImage;

    /** 지금 화면에 띄운 질문. null 이면 대기 화면. */
    @Column(name = "current_question_id")
    private Long currentQuestionId;

    @Column(name = "results_hidden", nullable = false)
    private boolean resultsHidden;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    /** 장면별로 올린 음악 파일 이름. null 이면 기본 곡. */
    @Column(name = "music_lobby", length = 100)
    private String musicLobby;

    @Column(name = "music_question", length = 100)
    private String musicQuestion;

    protected PollEvent() {
    }

    public PollEvent(String code, String title) {
        this.code = code;
        this.title = title;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getBackgroundImage() { return backgroundImage; }
    public void setBackgroundImage(String backgroundImage) { this.backgroundImage = backgroundImage; }
    public Long getCurrentQuestionId() { return currentQuestionId; }
    public void setCurrentQuestionId(Long currentQuestionId) { this.currentQuestionId = currentQuestionId; }
    public boolean isResultsHidden() { return resultsHidden; }
    public void setResultsHidden(boolean resultsHidden) { this.resultsHidden = resultsHidden; }
    public Instant getCreatedAt() { return createdAt; }

    public String getMusic(MusicScene scene) {
        return switch (scene) {
            case LOBBY -> musicLobby;
            case QUESTION -> musicQuestion;
        };
    }

    public void setMusic(MusicScene scene, String file) {
        switch (scene) {
            case LOBBY -> musicLobby = file;
            case QUESTION -> musicQuestion = file;
        }
    }
}
