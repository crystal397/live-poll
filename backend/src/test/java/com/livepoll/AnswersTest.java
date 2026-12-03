package com.livepoll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.livepoll.domain.Question;
import com.livepoll.domain.QuestionType;
import com.livepoll.domain.Response;
import com.livepoll.service.Answers;
import com.livepoll.web.ApiException;
import com.livepoll.web.Dto.Results;
import com.livepoll.web.Dto.WordCount;
import java.util.List;
import org.junit.jupiter.api.Test;

class AnswersTest {

    private static Question question(QuestionType type, int maxEntries, List<String> options) {
        Question q = new Question(1L, 0);
        q.setType(type);
        q.setTitle("질문");
        q.setMaxEntries(maxEntries);
        q.setOptions(options);
        return q;
    }

    @Test
    void 워드클라우드는_공백을_정리하고_같은_단어는_한번만_받는다() {
        Question q = question(QuestionType.WORD_CLOUD, 3, List.of());
        assertThat(Answers.normalize(q, List.of("  성장  ", "도전", "성장", "", "Hello   World")))
                .containsExactly("성장", "도전", "Hello World");
    }

    @Test
    void 워드클라우드_개수와_길이_제한() {
        Question q = question(QuestionType.WORD_CLOUD, 2, List.of());
        assertThatThrownBy(() -> Answers.normalize(q, List.of("a", "b", "c"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Answers.normalize(q, List.of("가".repeat(26)))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Answers.normalize(q, List.of("   "))).isInstanceOf(ApiException.class);
    }

    @Test
    void 객관식은_있는_보기만_받는다() {
        Question q = question(QuestionType.MULTIPLE_CHOICE, 1, List.of("A", "B", "C"));
        assertThat(Answers.normalize(q, List.of("2"))).containsExactly("2");
        assertThatThrownBy(() -> Answers.normalize(q, List.of("3"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Answers.normalize(q, List.of("x"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Answers.normalize(q, List.of("0", "1"))).isInstanceOf(ApiException.class);
    }

    @Test
    void 척도는_범위_안의_숫자_하나() {
        Question q = question(QuestionType.SCALE, 1, List.of());
        assertThat(Answers.normalize(q, List.of("10"))).containsExactly("10");
        assertThatThrownBy(() -> Answers.normalize(q, List.of("0"))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> Answers.normalize(q, List.of("11"))).isInstanceOf(ApiException.class);
    }

    @Test
    void 워드클라우드_집계는_대소문자와_띄어쓰기를_무시하고_숨긴_답은_뺀다() {
        Question q = question(QuestionType.WORD_CLOUD, 3, List.of());
        Response hidden = new Response(1L, "p4", "성장");
        hidden.setHidden(true);
        // 최신순으로 들어온다고 가정
        List<Response> rs = List.of(hidden, new Response(1L, "p3", "Hello World"),
                new Response(1L, "p2", "성장"), new Response(1L, "p1", "hello world"), new Response(1L, "p1", "성장"));

        Results results = Answers.summarize(q, rs, false);

        assertThat(results.words()).containsExactlyInAnyOrder(new WordCount("hello world", 2), new WordCount("성장", 2));
        assertThat(results.answers()).isNull();
        assertThat(Answers.summarize(q, rs, true).answers()).hasSize(5); // 관리자는 숨긴 답도 본다
    }

    @Test
    void 척도_집계는_칸별_개수와_평균() {
        Question q = question(QuestionType.SCALE, 1, List.of());
        List<Response> rs = List.of(new Response(1L, "a", "10"), new Response(1L, "b", "7"), new Response(1L, "c", "7"));

        Results results = Answers.summarize(q, rs, false);

        assertThat(results.counts()).hasSize(10);
        assertThat(results.counts().get(6)).isEqualTo(2L); // 7점
        assertThat(results.counts().get(9)).isEqualTo(1L); // 10점
        assertThat(results.average()).isEqualTo(8.0);
    }
}
