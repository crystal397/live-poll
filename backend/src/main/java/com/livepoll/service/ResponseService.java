package com.livepoll.service;

import com.livepoll.domain.PollEvent;
import com.livepoll.domain.Question;
import com.livepoll.domain.QuestionRepository;
import com.livepoll.domain.QuestionType;
import com.livepoll.domain.Response;
import com.livepoll.domain.ResponseRepository;
import com.livepoll.web.ApiException;
import com.livepoll.web.Dto.SubmitRequest;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 답변 제출, 숨기기, CSV 내보내기. */
@Service
@Transactional
public class ResponseService {

    public static final Pattern PARTICIPANT_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.of("Asia/Seoul"));
    private static final Map<QuestionType, String> TYPE_LABEL = Map.of(
            QuestionType.WORD_CLOUD, "워드클라우드",
            QuestionType.OPEN_ENDED, "주관식",
            QuestionType.MULTIPLE_CHOICE, "객관식",
            QuestionType.SCALE, "척도");

    private final EventService eventService;
    private final QuestionRepository questions;
    private final ResponseRepository responses;

    public ResponseService(EventService eventService, QuestionRepository questions, ResponseRepository responses) {
        this.eventService = eventService;
        this.questions = questions;
        this.responses = responses;
    }

    public void submit(long eventId, SubmitRequest req) {
        if (!PARTICIPANT_ID.matcher(req.participantId()).matches()) {
            throw ApiException.badRequest("잘못된 요청이에요. 페이지를 새로고침해 주세요.");
        }
        PollEvent e = eventService.event(eventId);
        if (!req.questionId().equals(e.getCurrentQuestionId())) {
            throw new ApiException(HttpStatus.CONFLICT, "이미 다음 질문으로 넘어갔어요.");
        }
        Question q = eventService.question(req.questionId());
        if (responses.existsByQuestionIdAndParticipantId(q.getId(), req.participantId())) {
            throw new ApiException(HttpStatus.CONFLICT, "이미 답을 냈어요.");
        }
        for (String answer : Answers.normalize(q, req.answers())) {
            responses.save(new Response(q.getId(), req.participantId(), answer));
        }
    }

    public void setHidden(long responseId, boolean hidden) {
        Response r = responses.findById(responseId).orElseThrow(() -> ApiException.notFound("답변"));
        r.setHidden(hidden);
    }

    /** 엑셀에서 바로 열리도록 UTF-8 BOM 을 붙인 CSV. 참가자 식별값은 넣지 않는다. */
    @Transactional(readOnly = true)
    public String exportCsv(long eventId) {
        eventService.event(eventId);
        List<Question> qs = questions.findByEventIdOrderBySortOrderAsc(eventId);
        Map<Long, Question> byId = qs.stream().collect(Collectors.toMap(Question::getId, Function.identity()));
        StringBuilder sb = new StringBuilder("﻿순서,질문,유형,답변,숨김,제출시각\r\n");
        if (qs.isEmpty()) {
            return sb.toString();
        }
        List<Response> all = responses.findByQuestionIdInOrderByCreatedAtAscIdAsc(byId.keySet());
        for (Question q : qs) {
            for (Response r : all) {
                if (!r.getQuestionId().equals(q.getId())) {
                    continue;
                }
                String answer = r.getAnswer();
                if (q.getType() == QuestionType.MULTIPLE_CHOICE) {
                    int i = Integer.parseInt(answer);
                    answer = i < q.getOptions().size() ? q.getOptions().get(i) : answer;
                }
                sb.append(q.getSortOrder() + 1).append(',')
                        .append(csv(q.getTitle())).append(',')
                        .append(TYPE_LABEL.get(q.getType())).append(',')
                        .append(csv(answer)).append(',')
                        .append(r.isHidden() ? "숨김" : "").append(',')
                        .append(TIME.format(r.getCreatedAt())).append("\r\n");
            }
        }
        return sb.toString();
    }

    /** 쉼표·따옴표를 감싸고, 엑셀이 수식으로 실행하지 않도록 =,+,-,@ 로 시작하면 ' 를 붙인다. */
    static String csv(String value) {
        String v = value;
        if (!v.isEmpty() && "=+-@".indexOf(v.charAt(0)) >= 0) {
            v = "'" + v;
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }
}
