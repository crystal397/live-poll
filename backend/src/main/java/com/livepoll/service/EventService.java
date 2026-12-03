package com.livepoll.service;

import com.livepoll.domain.MusicScene;
import com.livepoll.domain.PollEvent;
import com.livepoll.domain.PollEventRepository;
import com.livepoll.domain.Question;
import com.livepoll.domain.QuestionRepository;
import com.livepoll.domain.Response;
import com.livepoll.domain.ResponseRepository;
import com.livepoll.web.ApiException;
import com.livepoll.web.Dto.AdminLive;
import com.livepoll.web.Dto.EventDetail;
import com.livepoll.web.Dto.EventSummary;
import com.livepoll.web.Dto.Music;
import com.livepoll.web.Dto.ParticipantState;
import com.livepoll.web.Dto.QuestionRequest;
import com.livepoll.web.Dto.QuestionView;
import com.livepoll.web.Dto.ScreenState;
import java.security.SecureRandom;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 행사·질문 관리와 화면 상태 만들기. */
@Service
@Transactional
public class EventService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern CODE = Pattern.compile("\\d{6}");
    private static final int MAX_QUESTIONS = 50;

    private final PollEventRepository events;
    private final QuestionRepository questions;
    private final ResponseRepository responses;
    private final LiveRegistry live;
    private final FileStorage files;

    public EventService(PollEventRepository events, QuestionRepository questions, ResponseRepository responses,
                        LiveRegistry live, FileStorage files) {
        this.events = events;
        this.questions = questions;
        this.responses = responses;
        this.live = live;
        this.files = files;
    }

    // ---------------------------------------------------------------- 행사

    @Transactional(readOnly = true)
    public List<EventSummary> list() {
        return events.findAllByOrderByCreatedAtDesc().stream()
                .map(e -> new EventSummary(e.getId(), e.getCode(), e.getTitle(), FileStorage.url(e.getBackgroundImage()),
                        questions.countByEventId(e.getId()), e.getCreatedAt()))
                .toList();
    }

    public EventDetail create(String title) {
        PollEvent event = events.save(new PollEvent(newCode(), title.strip()));
        return detail(event.getId());
    }

    @Transactional(readOnly = true)
    public EventDetail detail(long eventId) {
        PollEvent e = event(eventId);
        List<QuestionView> qs = questions.findByEventIdOrderBySortOrderAsc(eventId).stream().map(QuestionView::of).toList();
        return new EventDetail(e.getId(), e.getCode(), e.getTitle(), FileStorage.url(e.getBackgroundImage()),
                e.getCurrentQuestionId(), e.isResultsHidden(), qs, Music.of(e));
    }

    public EventDetail rename(long eventId, String title) {
        event(eventId).setTitle(title.strip());
        live.bump(eventId);
        return detail(eventId);
    }

    public void delete(long eventId) {
        PollEvent e = event(eventId);
        String background = e.getBackgroundImage();
        List<String> music = java.util.Arrays.stream(MusicScene.values()).map(e::getMusic).toList();
        List<Long> ids = questions.findByEventIdOrderBySortOrderAsc(eventId).stream().map(Question::getId).toList();
        if (!ids.isEmpty()) {
            responses.deleteByQuestionIds(ids);
        }
        questions.deleteAll(questions.findByEventIdOrderBySortOrderAsc(eventId));
        events.delete(e);
        live.forget(e.getCode(), eventId);
        files.delete(background);
        music.forEach(files::delete);
    }

    /** 장면별 배경 음악 파일 올리기 (기본 곡 대신 재생). */
    public EventDetail setMusic(long eventId, MusicScene scene, MultipartFile file) {
        PollEvent e = event(eventId);
        String old = e.getMusic(scene);
        e.setMusic(scene, files.saveAudio(file));
        files.delete(old);
        return detail(eventId);
    }

    public EventDetail clearMusic(long eventId, MusicScene scene) {
        PollEvent e = event(eventId);
        files.delete(e.getMusic(scene));
        e.setMusic(scene, null);
        return detail(eventId);
    }

    public EventDetail setBackground(long eventId, MultipartFile file) {
        PollEvent e = event(eventId);
        String old = e.getBackgroundImage();
        e.setBackgroundImage(files.saveImage(file));
        files.delete(old);
        live.bump(eventId);
        return detail(eventId);
    }

    public EventDetail clearBackground(long eventId) {
        PollEvent e = event(eventId);
        files.delete(e.getBackgroundImage());
        e.setBackgroundImage(null);
        live.bump(eventId);
        return detail(eventId);
    }

    // ---------------------------------------------------------------- 질문

    public QuestionView addQuestion(long eventId, QuestionRequest req) {
        event(eventId);
        int count = questions.countByEventId(eventId);
        if (count >= MAX_QUESTIONS) {
            throw ApiException.badRequest("질문은 " + MAX_QUESTIONS + "개까지 만들 수 있어요.");
        }
        Question q = new Question(eventId, count);
        apply(q, req);
        return QuestionView.of(questions.save(q));
    }

    public QuestionView updateQuestion(long questionId, QuestionRequest req) {
        Question q = question(questionId);
        if (q.getType() != req.type() && !responses.findByQuestionIdOrderByCreatedAtDescIdDesc(questionId).isEmpty()) {
            throw ApiException.badRequest("답변이 있는 질문은 유형을 바꿀 수 없어요. 결과를 초기화한 뒤 바꿔 주세요.");
        }
        apply(q, req);
        live.bump(q.getEventId());
        return QuestionView.of(q);
    }

    public EventDetail deleteQuestion(long questionId) {
        Question q = question(questionId);
        long eventId = q.getEventId();
        PollEvent e = event(eventId);
        if (q.getId().equals(e.getCurrentQuestionId())) {
            e.setCurrentQuestionId(null);
        }
        responses.deleteByQuestionIds(List.of(questionId));
        questions.delete(q);
        questions.flush();
        List<Question> rest = questions.findByEventIdOrderBySortOrderAsc(eventId);
        for (int i = 0; i < rest.size(); i++) {
            rest.get(i).setSortOrder(i);
        }
        live.bump(eventId);
        return detail(eventId);
    }

    public EventDetail reorder(long eventId, List<Long> questionIds) {
        List<Question> current = questions.findByEventIdOrderBySortOrderAsc(eventId);
        Map<Long, Question> byId = current.stream().collect(Collectors.toMap(Question::getId, Function.identity()));
        if (questionIds.size() != current.size() || !byId.keySet().equals(new HashSet<>(questionIds))) {
            throw ApiException.badRequest("질문 목록이 바뀌었어요. 새로고침 후 다시 시도해 주세요.");
        }
        for (int i = 0; i < questionIds.size(); i++) {
            byId.get(questionIds.get(i)).setSortOrder(i);
        }
        live.bump(eventId);
        return detail(eventId);
    }

    /** 질문 유형에 맞게 값을 검사하고 채운다. */
    private static void apply(Question q, QuestionRequest req) {
        q.setType(req.type());
        q.setTitle(req.title().strip());
        q.setHideResultsInitially(Boolean.TRUE.equals(req.hideResultsInitially()));
        int maxEntries = req.maxEntries() == null ? 1 : req.maxEntries();
        List<String> options = List.of();
        int scaleMin = 1;
        int scaleMax = 10;
        switch (req.type()) {
            case WORD_CLOUD -> {
                if (maxEntries < 1 || maxEntries > 3) {
                    throw ApiException.badRequest("워드클라우드는 한 사람이 1~3개 단어를 낼 수 있어요.");
                }
            }
            case OPEN_ENDED -> maxEntries = 1;
            case MULTIPLE_CHOICE -> {
                options = req.options() == null ? List.of()
                        : req.options().stream().map(o -> o == null ? "" : o.strip()).filter(o -> !o.isEmpty()).toList();
                if (options.size() < 2 || options.size() > 8) {
                    throw ApiException.badRequest("객관식 보기는 2~8개로 만들어 주세요.");
                }
                if (options.stream().anyMatch(o -> o.length() > 100)) {
                    throw ApiException.badRequest("보기는 100자 이내로 적어 주세요.");
                }
                if (maxEntries < 1 || maxEntries > options.size()) {
                    throw ApiException.badRequest("고를 수 있는 개수는 1~" + options.size() + "개여야 해요.");
                }
            }
            case SCALE -> {
                maxEntries = 1;
                scaleMin = req.scaleMin() == null ? 1 : req.scaleMin();
                scaleMax = req.scaleMax() == null ? 10 : req.scaleMax();
                if (scaleMin < 0 || scaleMin >= scaleMax || scaleMax > 10) {
                    throw ApiException.badRequest("척도는 0~10 사이에서 최소값이 최대값보다 작아야 해요.");
                }
            }
        }
        q.setMaxEntries(maxEntries);
        q.setOptions(options);
        q.setScaleMin(scaleMin);
        q.setScaleMax(scaleMax);
    }

    // ---------------------------------------------------------------- 진행

    public EventDetail goTo(long eventId, Long questionId) {
        PollEvent e = event(eventId);
        if (questionId == null) {
            e.setCurrentQuestionId(null);
            e.setResultsHidden(false);
        } else {
            Question q = question(questionId);
            if (!q.getEventId().equals(eventId)) {
                throw ApiException.notFound("질문");
            }
            e.setCurrentQuestionId(questionId);
            e.setResultsHidden(q.isHideResultsInitially());
        }
        live.bump(eventId);
        return detail(eventId);
    }

    public EventDetail setResultsHidden(long eventId, boolean hidden) {
        event(eventId).setResultsHidden(hidden);
        return detail(eventId);
    }

    public void resetResponses(long eventId) {
        event(eventId);
        List<Long> ids = questions.findByEventIdOrderBySortOrderAsc(eventId).stream().map(Question::getId).toList();
        if (!ids.isEmpty()) {
            responses.deleteByQuestionIds(ids);
        }
        live.bump(eventId); // 휴대폰의 "이미 제출함" 상태도 풀리도록
    }

    // ---------------------------------------------------------------- 화면 상태

    /** 참가 코드 → 행사 id. 폴링마다 DB 를 읽지 않도록 메모리에 기억해 둔다. */
    @Transactional(readOnly = true)
    public long eventIdForCode(String code) {
        if (code == null || !CODE.matcher(code).matches()) {
            throw ApiException.notFound("행사");
        }
        return live.cachedEventId(code).orElseGet(() -> {
            long id = events.findByCode(code).orElseThrow(() -> ApiException.notFound("행사")).getId();
            live.cacheEventId(code, id);
            return id;
        });
    }

    @Transactional(readOnly = true)
    public ParticipantState participantState(long eventId, String participantId, long version) {
        PollEvent e = event(eventId);
        Question q = e.getCurrentQuestionId() == null ? null : questions.findById(e.getCurrentQuestionId()).orElse(null);
        boolean submitted = q != null && participantId != null
                && responses.existsByQuestionIdAndParticipantId(q.getId(), participantId);
        return new ParticipantState(version, e.getTitle(), FileStorage.url(e.getBackgroundImage()),
                q == null ? null : QuestionView.of(q), submitted);
    }

    @Transactional(readOnly = true)
    public ScreenState screen(long eventId) {
        PollEvent e = event(eventId);
        List<Question> all = questions.findByEventIdOrderBySortOrderAsc(eventId);
        Question q = current(e, all);
        int index = q == null ? -1 : all.indexOf(q);
        if (q == null) {
            return new ScreenState(live.version(eventId), e.getCode(), e.getTitle(), FileStorage.url(e.getBackgroundImage()),
                    null, index, all.size(), e.isResultsHidden(), live.participantCount(eventId), 0, null, Music.of(e));
        }
        List<Response> rs = responses.findByQuestionIdOrderByCreatedAtDescIdDesc(q.getId());
        return new ScreenState(live.version(eventId), e.getCode(), e.getTitle(), FileStorage.url(e.getBackgroundImage()),
                QuestionView.of(q), index, all.size(), e.isResultsHidden(), live.participantCount(eventId),
                countParticipants(rs), e.isResultsHidden() ? null : Answers.summarize(q, rs, false), Music.of(e));
    }

    @Transactional(readOnly = true)
    public AdminLive adminLive(long eventId) {
        PollEvent e = event(eventId);
        Question q = current(e, questions.findByEventIdOrderBySortOrderAsc(eventId));
        if (q == null) {
            return new AdminLive(live.version(eventId), null, e.isResultsHidden(), null,
                    live.participantCount(eventId), 0, null);
        }
        List<Response> rs = responses.findByQuestionIdOrderByCreatedAtDescIdDesc(q.getId());
        return new AdminLive(live.version(eventId), q.getId(), e.isResultsHidden(), QuestionView.of(q),
                live.participantCount(eventId), countParticipants(rs), Answers.summarize(q, rs, true));
    }

    // ---------------------------------------------------------------- 내부

    private static Question current(PollEvent e, List<Question> all) {
        return all.stream().filter(q -> q.getId().equals(e.getCurrentQuestionId())).findFirst().orElse(null);
    }

    private static long countParticipants(List<Response> rs) {
        return rs.stream().map(Response::getParticipantId).distinct().count();
    }

    PollEvent event(long eventId) {
        return events.findById(eventId).orElseThrow(() -> ApiException.notFound("행사"));
    }

    Question question(long questionId) {
        return questions.findById(questionId).orElseThrow(() -> ApiException.notFound("질문"));
    }

    private String newCode() {
        for (int i = 0; i < 50; i++) {
            String code = String.format("%06d", RANDOM.nextInt(1_000_000));
            if (!events.existsByCode(code)) {
                return code;
            }
        }
        throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "참가 코드를 만들지 못했어요. 다시 시도해 주세요.");
    }
}
