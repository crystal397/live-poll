package com.livepoll.web;

import com.livepoll.config.AdminAuth;
import com.livepoll.domain.MusicScene;
import com.livepoll.service.EventService;
import com.livepoll.service.ResponseService;
import com.livepoll.web.Dto.AdminLive;
import com.livepoll.web.Dto.EventDetail;
import com.livepoll.web.Dto.EventRequest;
import com.livepoll.web.Dto.EventSummary;
import com.livepoll.web.Dto.GotoRequest;
import com.livepoll.web.Dto.HiddenRequest;
import com.livepoll.web.Dto.LoginRequest;
import com.livepoll.web.Dto.LoginResponse;
import com.livepoll.web.Dto.OrderRequest;
import com.livepoll.web.Dto.QuestionRequest;
import com.livepoll.web.Dto.QuestionView;
import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** 관리자 API. /api/admin/login 을 뺀 나머지는 WebConfig 의 토큰 검사를 통과해야 한다. */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminAuth auth;
    private final EventService events;
    private final ResponseService responses;

    public AdminController(AdminAuth auth, EventService events, ResponseService responses) {
        this.auth = auth;
        this.events = events;
        this.responses = responses;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest req) throws InterruptedException {
        if (!auth.checkPassword(req.password())) {
            Thread.sleep(1000); // 비밀번호를 빠르게 대입해 보는 공격을 늦춘다
            throw new ApiException(HttpStatus.UNAUTHORIZED, "비밀번호가 맞지 않아요.");
        }
        return new LoginResponse(auth.token());
    }

    // ---------- 행사

    @GetMapping("/events")
    public List<EventSummary> list() {
        return events.list();
    }

    @PostMapping("/events")
    public EventDetail create(@Valid @RequestBody EventRequest req) {
        return events.create(req.title());
    }

    @GetMapping("/events/{id}")
    public EventDetail detail(@PathVariable long id) {
        return events.detail(id);
    }

    @PutMapping("/events/{id}")
    public EventDetail rename(@PathVariable long id, @Valid @RequestBody EventRequest req) {
        return events.rename(id, req.title());
    }

    @DeleteMapping("/events/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        events.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping(path = "/events/{id}/background", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EventDetail background(@PathVariable long id, @RequestParam("file") MultipartFile file) {
        return events.setBackground(id, file);
    }

    @DeleteMapping("/events/{id}/background")
    public EventDetail clearBackground(@PathVariable long id) {
        return events.clearBackground(id);
    }

    @PostMapping(path = "/events/{id}/music/{scene}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public EventDetail music(@PathVariable long id, @PathVariable String scene, @RequestParam("file") MultipartFile file) {
        return events.setMusic(id, scene(scene), file);
    }

    @DeleteMapping("/events/{id}/music/{scene}")
    public EventDetail clearMusic(@PathVariable long id, @PathVariable String scene) {
        return events.clearMusic(id, scene(scene));
    }

    private static MusicScene scene(String value) {
        try {
            return MusicScene.valueOf(value.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw ApiException.notFound("음악 장면");
        }
    }

    // ---------- 질문

    @PostMapping("/events/{id}/questions")
    public QuestionView addQuestion(@PathVariable long id, @Valid @RequestBody QuestionRequest req) {
        return events.addQuestion(id, req);
    }

    @PutMapping("/questions/{questionId}")
    public QuestionView updateQuestion(@PathVariable long questionId, @Valid @RequestBody QuestionRequest req) {
        return events.updateQuestion(questionId, req);
    }

    @DeleteMapping("/questions/{questionId}")
    public EventDetail deleteQuestion(@PathVariable long questionId) {
        return events.deleteQuestion(questionId);
    }

    @PutMapping("/events/{id}/question-order")
    public EventDetail reorder(@PathVariable long id, @Valid @RequestBody OrderRequest req) {
        return events.reorder(id, req.questionIds());
    }

    // ---------- 진행

    /** 화면에 띄울 질문을 바꾼다. questionId 가 null 이면 대기 화면. */
    @PostMapping("/events/{id}/goto")
    public EventDetail goTo(@PathVariable long id, @RequestBody GotoRequest req) {
        return events.goTo(id, req.questionId());
    }

    @PostMapping("/events/{id}/results-hidden")
    public EventDetail resultsHidden(@PathVariable long id, @RequestBody HiddenRequest req) {
        return events.setResultsHidden(id, req.hidden());
    }

    /** 운영자 화면: 현재 질문의 답변 전체(숨긴 것 포함). */
    @GetMapping("/events/{id}/live")
    public AdminLive live(@PathVariable long id) {
        return events.adminLive(id);
    }

    @PostMapping("/responses/{responseId}/hidden")
    public ResponseEntity<Void> hideResponse(@PathVariable long responseId, @RequestBody HiddenRequest req) {
        responses.setHidden(responseId, req.hidden());
        return ResponseEntity.noContent().build();
    }

    /** 리허설 후 본 행사 전에 답변을 모두 지운다. */
    @DeleteMapping("/events/{id}/responses")
    public ResponseEntity<Void> reset(@PathVariable long id) {
        events.resetResponses(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/events/{id}/export.csv")
    public ResponseEntity<byte[]> export(@PathVariable long id) {
        byte[] body = responses.exportCsv(id).getBytes(StandardCharsets.UTF_8);
        String filename = "live-poll-" + events.detail(id).code() + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build().toString())
                .body(body);
    }
}
