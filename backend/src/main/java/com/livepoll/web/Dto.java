package com.livepoll.web;

import com.livepoll.domain.MusicScene;
import com.livepoll.domain.PollEvent;
import com.livepoll.domain.Question;
import com.livepoll.service.FileStorage;
import com.livepoll.domain.QuestionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

/** API 로 주고받는 JSON 모양. record 는 필드 이름이 그대로 JSON 키가 된다. */
public final class Dto {

    private Dto() {
    }

    // ---------- 공통 ----------

    public record QuestionView(long id, QuestionType type, String title, List<String> options,
                               int maxEntries, int scaleMin, int scaleMax, boolean hideResultsInitially) {
        public static QuestionView of(Question q) {
            return new QuestionView(q.getId(), q.getType(), q.getTitle(), List.copyOf(q.getOptions()),
                    q.getMaxEntries(), q.getScaleMin(), q.getScaleMax(), q.isHideResultsInitially());
        }
    }

    public record WordCount(String text, long count) {
    }

    public record AnswerItem(Long id, String text, boolean hidden, Instant createdAt) {
    }

    /**
     * 질문 유형별 결과. 유형에 맞는 필드만 채운다.
     * WORD_CLOUD → words, OPEN_ENDED → answers, MULTIPLE_CHOICE → counts, SCALE → counts + average.
     */
    public record Results(List<WordCount> words, List<AnswerItem> answers, List<Long> counts, Double average) {
    }

    /** 장면별로 올린 음악 파일 주소. null 이면 화면이 기본 곡을 튼다. */
    public record Music(String lobby, String question) {
        public static Music of(PollEvent e) {
            return new Music(FileStorage.url(e.getMusic(MusicScene.LOBBY)), FileStorage.url(e.getMusic(MusicScene.QUESTION)));
        }
    }

    // ---------- 참가자·진행자 화면 ----------

    public record ParticipantState(long version, String title, String backgroundUrl,
                                   QuestionView question, boolean submitted) {
    }

    public record SubmitRequest(@NotNull Long questionId,
                                @NotBlank @Size(max = 64) String participantId,
                                @NotNull @Size(min = 1, max = 10) List<String> answers) {
    }

    public record ScreenState(long version, String code, String title, String backgroundUrl,
                              QuestionView question, int questionIndex, int questionCount,
                              boolean resultsHidden, int participantCount, long responseCount,
                              Results results, Music music) {
    }

    // ---------- 관리자 ----------

    public record LoginRequest(String password) {
    }

    public record LoginResponse(String token) {
    }

    public record EventRequest(@NotBlank @Size(max = 200) String title) {
    }

    public record EventSummary(long id, String code, String title, String backgroundUrl,
                               int questionCount, Instant createdAt) {
    }

    public record EventDetail(long id, String code, String title, String backgroundUrl,
                              Long currentQuestionId, boolean resultsHidden, List<QuestionView> questions,
                              Music music) {
    }

    public record QuestionRequest(@NotNull QuestionType type,
                                  @NotBlank @Size(max = 300) String title,
                                  List<String> options,
                                  Integer maxEntries,
                                  Integer scaleMin,
                                  Integer scaleMax,
                                  Boolean hideResultsInitially) {
    }

    public record OrderRequest(@NotNull List<Long> questionIds) {
    }

    public record GotoRequest(Long questionId) {
    }

    public record HiddenRequest(boolean hidden) {
    }

    public record AdminLive(long version, Long currentQuestionId, boolean resultsHidden,
                            QuestionView question, int participantCount, long responseCount,
                            Results results) {
    }
}
