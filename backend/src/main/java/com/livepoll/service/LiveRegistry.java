package com.livepoll.service;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/**
 * DB 에 둘 필요가 없는 "지금 이 순간" 정보를 메모리에 둔다.
 *
 * <p>참가자 휴대폰은 1.5초마다 상태를 물어본다(폴링). 85명이면 초당 60번 가까이 되는데,
 * 매번 DB 를 읽는 대신 "버전 번호"만 비교한다. 질문이 바뀌면 버전이 올라가고,
 * 휴대폰이 가진 버전과 같으면 서버는 내용 없이 204 만 돌려준다.
 */
@Component
public class LiveRegistry {

    /** 이 시간 안에 폴링한 휴대폰을 "접속 중"으로 센다. */
    static final long PRESENCE_WINDOW_MS = 20_000;
    private static final int MAX_TRACKED_PER_EVENT = 10_000;

    /** 서버를 재시작해도 휴대폰이 가진 옛 버전과 겹치지 않도록 시작 시각에서 출발한다. */
    private final long base = System.currentTimeMillis();
    private final Map<Long, AtomicLong> versions = new ConcurrentHashMap<>();
    private final Map<Long, Map<String, Long>> presence = new ConcurrentHashMap<>();
    private final Map<String, Long> codeToId = new ConcurrentHashMap<>();

    public long version(long eventId) {
        return versions.computeIfAbsent(eventId, k -> new AtomicLong(base)).get();
    }

    /** 질문 이동, 제목·배경 변경처럼 참가자 화면이 바뀌어야 할 때 부른다. */
    public void bump(long eventId) {
        versions.computeIfAbsent(eventId, k -> new AtomicLong(base)).incrementAndGet();
    }

    public void touch(long eventId, String participantId) {
        Map<String, Long> seen = presence.computeIfAbsent(eventId, k -> new ConcurrentHashMap<>());
        long now = System.currentTimeMillis();
        if (seen.size() >= MAX_TRACKED_PER_EVENT && !seen.containsKey(participantId)) {
            prune(seen, now);
            if (seen.size() >= MAX_TRACKED_PER_EVENT) {
                return;
            }
        }
        seen.put(participantId, now);
    }

    public int participantCount(long eventId) {
        Map<String, Long> seen = presence.get(eventId);
        if (seen == null) {
            return 0;
        }
        prune(seen, System.currentTimeMillis());
        return seen.size();
    }

    public Optional<Long> cachedEventId(String code) {
        return Optional.ofNullable(codeToId.get(code));
    }

    public void cacheEventId(String code, long eventId) {
        codeToId.put(code, eventId);
    }

    public void forget(String code, long eventId) {
        codeToId.remove(code);
        versions.remove(eventId);
        presence.remove(eventId);
    }

    private static void prune(Map<String, Long> seen, long now) {
        seen.values().removeIf(t -> now - t > PRESENCE_WINDOW_MS);
    }
}
