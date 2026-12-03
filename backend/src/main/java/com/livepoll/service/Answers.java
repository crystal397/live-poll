package com.livepoll.service;

import com.livepoll.domain.Question;
import com.livepoll.domain.Response;
import com.livepoll.web.ApiException;
import com.livepoll.web.Dto.AnswerItem;
import com.livepoll.web.Dto.Results;
import com.livepoll.web.Dto.WordCount;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** 답변 검사(제출할 때)와 집계(화면에 보여줄 때). DB 를 쓰지 않는 순수 함수라 테스트하기 쉽다. */
public final class Answers {

    static final int MAX_WORD_LENGTH = 25;
    static final int MAX_TEXT_LENGTH = 300;
    private static final int MAX_WORDS_SHOWN = 100;
    private static final int MAX_ANSWERS_SHOWN = 300;

    private Answers() {
    }

    /** 제출된 답을 검사하고 DB 에 넣을 문자열 목록으로 바꾼다. 문제가 있으면 ApiException. */
    public static List<String> normalize(Question q, List<String> raw) {
        List<String> answers = raw.stream().map(a -> a == null ? "" : clean(a)).filter(a -> !a.isEmpty()).toList();
        if (answers.isEmpty()) {
            throw ApiException.badRequest("답을 입력해 주세요.");
        }
        return switch (q.getType()) {
            case WORD_CLOUD -> {
                Set<String> keys = new LinkedHashSet<>();
                List<String> words = new ArrayList<>();
                for (String w : answers) {
                    if (w.codePointCount(0, w.length()) > MAX_WORD_LENGTH) {
                        throw ApiException.badRequest("단어는 " + MAX_WORD_LENGTH + "자 이내로 적어 주세요.");
                    }
                    if (keys.add(key(w))) {
                        words.add(w);
                    }
                }
                if (words.size() > q.getMaxEntries()) {
                    throw ApiException.badRequest("단어는 " + q.getMaxEntries() + "개까지 낼 수 있어요.");
                }
                yield words;
            }
            case OPEN_ENDED -> {
                if (answers.size() != 1) {
                    throw ApiException.badRequest("답은 하나만 낼 수 있어요.");
                }
                String text = answers.get(0);
                if (text.codePointCount(0, text.length()) > MAX_TEXT_LENGTH) {
                    throw ApiException.badRequest("답은 " + MAX_TEXT_LENGTH + "자 이내로 적어 주세요.");
                }
                yield answers;
            }
            case MULTIPLE_CHOICE -> {
                Set<Integer> picked = new LinkedHashSet<>();
                for (String a : answers) {
                    int index = parseInt(a);
                    if (index < 0 || index >= q.getOptions().size()) {
                        throw ApiException.badRequest("없는 보기예요.");
                    }
                    picked.add(index);
                }
                if (picked.size() > q.getMaxEntries()) {
                    throw ApiException.badRequest("보기는 " + q.getMaxEntries() + "개까지 고를 수 있어요.");
                }
                yield picked.stream().map(String::valueOf).toList();
            }
            case SCALE -> {
                if (answers.size() != 1) {
                    throw ApiException.badRequest("점수는 하나만 고를 수 있어요.");
                }
                int value = parseInt(answers.get(0));
                if (value < q.getScaleMin() || value > q.getScaleMax()) {
                    throw ApiException.badRequest(q.getScaleMin() + "~" + q.getScaleMax() + " 사이로 골라 주세요.");
                }
                yield List.of(String.valueOf(value));
            }
        };
    }

    /**
     * 결과 집계. responses 는 최신순.
     *
     * @param forAdmin true 면 숨긴 답변까지 answers 에 넣는다(관리자가 다시 보이게 할 수 있도록).
     */
    public static Results summarize(Question q, List<Response> responses, boolean forAdmin) {
        List<Response> visible = responses.stream().filter(r -> !r.isHidden()).toList();
        return switch (q.getType()) {
            case WORD_CLOUD -> new Results(countWords(visible), forAdmin ? items(responses) : null, null, null);
            case OPEN_ENDED -> new Results(null, items(forAdmin ? responses : visible), null, null);
            case MULTIPLE_CHOICE -> {
                long[] counts = new long[q.getOptions().size()];
                for (Response r : visible) {
                    int i = parseIntOr(r.getAnswer(), -1);
                    if (i >= 0 && i < counts.length) {
                        counts[i]++;
                    }
                }
                yield new Results(null, null, toList(counts), null);
            }
            case SCALE -> {
                long[] counts = new long[q.getScaleMax() - q.getScaleMin() + 1];
                long sum = 0;
                long n = 0;
                for (Response r : visible) {
                    int v = parseIntOr(r.getAnswer(), Integer.MIN_VALUE);
                    if (v >= q.getScaleMin() && v <= q.getScaleMax()) {
                        counts[v - q.getScaleMin()]++;
                        sum += v;
                        n++;
                    }
                }
                Double average = n == 0 ? null : Math.round(sum * 10.0 / n) / 10.0;
                yield new Results(null, null, toList(counts), average);
            }
        };
    }

    /** 같은 단어(대소문자·띄어쓰기 차이 무시)를 묶어서 센다. 표시는 가장 먼저 들어온 모양으로. */
    static List<WordCount> countWords(List<Response> visible) {
        Map<String, String> display = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (int i = visible.size() - 1; i >= 0; i--) { // 오래된 것부터
            String word = visible.get(i).getAnswer();
            String k = key(word);
            display.putIfAbsent(k, word);
            counts.merge(k, 1L, Long::sum);
        }
        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder()))
                .limit(MAX_WORDS_SHOWN)
                .map(e -> new WordCount(display.get(e.getKey()), e.getValue()))
                .toList();
    }

    private static List<AnswerItem> items(List<Response> responses) {
        return responses.stream().limit(MAX_ANSWERS_SHOWN)
                .map(r -> new AnswerItem(r.getId(), r.getAnswer(), r.isHidden(), r.getCreatedAt()))
                .toList();
    }

    static String clean(String s) {
        return s.strip().replaceAll("\\s+", " ");
    }

    static String key(String word) {
        return word.replace(" ", "").toLowerCase(Locale.ROOT);
    }

    private static int parseInt(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            throw ApiException.badRequest("숫자로 골라 주세요.");
        }
    }

    private static int parseIntOr(String s, int fallback) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static List<Long> toList(long[] values) {
        List<Long> list = new ArrayList<>(values.length);
        for (long v : values) {
            list.add(v);
        }
        return list;
    }
}
