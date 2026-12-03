package com.livepoll.web;

import com.livepoll.service.EventService;
import com.livepoll.service.FileStorage;
import com.livepoll.service.LiveRegistry;
import com.livepoll.service.ResponseService;
import com.livepoll.web.Dto.ParticipantState;
import com.livepoll.web.Dto.ScreenState;
import com.livepoll.web.Dto.SubmitRequest;
import jakarta.validation.Valid;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 로그인 없이 쓰는 API: 참가자 휴대폰, 진행자 화면(프로젝터), 배경 이미지. */
@RestController
public class PublicController {

    private final EventService events;
    private final ResponseService responses;
    private final LiveRegistry live;
    private final FileStorage files;
    /** 같은 사람이 버튼을 두 번 눌러 동시에 들어온 제출을 하나만 받기 위한 표시. */
    private final Set<String> submitting = ConcurrentHashMap.newKeySet();

    public PublicController(EventService events, ResponseService responses, LiveRegistry live, FileStorage files) {
        this.events = events;
        this.responses = responses;
        this.live = live;
        this.files = files;
    }

    /**
     * 참가자 휴대폰이 1.5초마다 부른다. v 가 지금 버전과 같으면 바뀐 게 없으니 204(내용 없음)만 돌려준다.
     */
    @GetMapping("/api/p/{code}/state")
    public ResponseEntity<ParticipantState> state(@PathVariable String code,
                                                  @RequestParam(defaultValue = "-1") long v,
                                                  @RequestParam(required = false) String pid) {
        long eventId = events.eventIdForCode(code);
        boolean validPid = pid != null && ResponseService.PARTICIPANT_ID.matcher(pid).matches();
        if (validPid) {
            live.touch(eventId, pid);
        }
        long version = live.version(eventId);
        if (v == version) {
            return ResponseEntity.noContent().build();
        }
        return ResponseEntity.ok(events.participantState(eventId, validPid ? pid : null, version));
    }

    @PostMapping("/api/p/{code}/responses")
    public ResponseEntity<Void> submit(@PathVariable String code, @Valid @RequestBody SubmitRequest req) {
        long eventId = events.eventIdForCode(code);
        String key = req.questionId() + ":" + req.participantId();
        if (!submitting.add(key)) {
            throw new ApiException(HttpStatus.CONFLICT, "제출 중이에요. 잠시만 기다려 주세요.");
        }
        try {
            responses.submit(eventId, req); // 트랜잭션이 끝난(커밋된) 뒤에 표시를 지운다
        } finally {
            submitting.remove(key);
        }
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    /** 진행자 화면(프로젝터). 화면에 이미 보이는 내용뿐이라 로그인 없이 읽을 수 있다. 가린 결과는 보내지 않는다. */
    @GetMapping("/api/p/{code}/screen")
    public ScreenState screen(@PathVariable String code) {
        return events.screen(events.eventIdForCode(code));
    }

    @GetMapping("/api/files/{name}")
    public ResponseEntity<Resource> file(@PathVariable String name) {
        Path path = files.find(name).orElseThrow(() -> ApiException.notFound("이미지"));
        // 파일 이름이 랜덤이라 내용이 바뀌지 않으므로 오래 캐시해도 된다.
        return ResponseEntity.ok()
                .contentType(FileStorage.mediaType(name))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(path));
    }
}
