package com.livepoll.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "poll_question")
public class Question {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private QuestionType type;

    @Column(nullable = false, length = 300)
    private String title;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "poll_option", joinColumns = @JoinColumn(name = "question_id"))
    @OrderColumn(name = "sort_order")
    @Column(name = "label", nullable = false, length = 100)
    private List<String> options = new ArrayList<>();

    @Column(name = "max_entries", nullable = false)
    private int maxEntries = 1;

    @Column(name = "scale_min", nullable = false)
    private int scaleMin = 1;

    @Column(name = "scale_max", nullable = false)
    private int scaleMax = 10;

    /** 이 질문으로 넘어갈 때 결과를 가린 상태로 시작할지. */
    @Column(name = "hide_results_initially", nullable = false)
    private boolean hideResultsInitially;

    protected Question() {
    }

    public Question(Long eventId, int sortOrder) {
        this.eventId = eventId;
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public Long getEventId() { return eventId; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
    public QuestionType getType() { return type; }
    public void setType(QuestionType type) { this.type = type; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public List<String> getOptions() { return options; }
    public void setOptions(List<String> options) {
        this.options.clear();
        this.options.addAll(options);
    }
    public int getMaxEntries() { return maxEntries; }
    public void setMaxEntries(int maxEntries) { this.maxEntries = maxEntries; }
    public int getScaleMin() { return scaleMin; }
    public void setScaleMin(int scaleMin) { this.scaleMin = scaleMin; }
    public int getScaleMax() { return scaleMax; }
    public void setScaleMax(int scaleMax) { this.scaleMax = scaleMax; }
    public boolean isHideResultsInitially() { return hideResultsInitially; }
    public void setHideResultsInitially(boolean hideResultsInitially) { this.hideResultsInitially = hideResultsInitially; }
}
