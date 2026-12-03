package com.livepoll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** 관리자가 행사를 만들고 → 질문을 띄우고 → 참가자가 답하고 → 화면에 결과가 나오는 전체 흐름. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("local")
class ApiFlowTest {

    private static final String PID = "test-participant-0001";
    private static final String PID2 = "test-participant-0002";

    @Autowired
    MockMvc mvc;

    private String token() throws Exception {
        String body = mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"admin\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private MockHttpServletRequestBuilder admin(MockHttpServletRequestBuilder req, String token) {
        return req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private static String json(String singleQuoted) {
        return singleQuoted.replace('\'', '"');
    }

    @Test
    void 관리자_API는_로그인이_필요하다() throws Exception {
        mvc.perform(get("/api/admin/events")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/events").header("Authorization", "Bearer wrong")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/admin/login").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("비밀번호가 맞지 않아요."));
    }

    @Test
    void 행사_전체_흐름() throws Exception {
        String token = token();

        // 1. 행사와 질문 만들기
        String event = mvc.perform(admin(post("/api/admin/events"), token).content(json("{'title':'2026 연말 토크콘서트'}")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int eventId = JsonPath.read(event, "$.id");
        String code = JsonPath.read(event, "$.code");
        assertThat(code).matches("\\d{6}");

        String wc = mvc.perform(admin(post("/api/admin/events/" + eventId + "/questions"), token)
                        .content(json("{'type':'WORD_CLOUD','title':'올해를 한 단어로?','maxEntries':3}")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int wcId = JsonPath.read(wc, "$.id");
        mvc.perform(admin(post("/api/admin/events/" + eventId + "/questions"), token)
                        .content(json("{'type':'MULTIPLE_CHOICE','title':'올해의 명장면은?','options':['A',' ']}")))
                .andExpect(status().isBadRequest()); // 빈 보기를 빼면 1개뿐 → 거절

        // 2. 아직 질문을 띄우지 않았으면 대기 화면
        String state = mvc.perform(get("/api/p/" + code + "/state").param("pid", PID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("2026 연말 토크콘서트"))
                .andExpect(jsonPath("$.question").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        long version = ((Number) JsonPath.read(state, "$.version")).longValue();
        // 바뀐 게 없으면 204
        mvc.perform(get("/api/p/" + code + "/state").param("v", String.valueOf(version)).param("pid", PID))
                .andExpect(status().isNoContent());

        // 3. 질문 띄우기 → 버전이 바뀌어 새 상태를 받는다
        mvc.perform(admin(post("/api/admin/events/" + eventId + "/goto"), token).content(json("{'questionId':" + wcId + "}")))
                .andExpect(status().isOk());
        mvc.perform(get("/api/p/" + code + "/state").param("v", String.valueOf(version)).param("pid", PID))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question.title").value("올해를 한 단어로?"))
                .andExpect(jsonPath("$.submitted").value(false));

        // 4. 답하기. 같은 사람이 또 내면 409
        String submit = "{'questionId':" + wcId + ",'participantId':'%s','answers':%s}";
        mvc.perform(post("/api/p/" + code + "/responses").contentType(MediaType.APPLICATION_JSON)
                        .content(json(submit.formatted(PID, "['성장','도전']"))))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/p/" + code + "/responses").contentType(MediaType.APPLICATION_JSON)
                        .content(json(submit.formatted(PID, "['또']"))))
                .andExpect(status().isConflict());
        mvc.perform(post("/api/p/" + code + "/responses").contentType(MediaType.APPLICATION_JSON)
                        .content(json(submit.formatted(PID2, "['성장']"))))
                .andExpect(status().isCreated());
        mvc.perform(get("/api/p/" + code + "/state").param("pid", PID))
                .andExpect(jsonPath("$.submitted").value(true));

        // 5. 진행자 화면에 결과
        mvc.perform(get("/api/p/" + code + "/screen"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.responseCount").value(2))
                .andExpect(jsonPath("$.participantCount").value(1))
                .andExpect(jsonPath("$.results.words[0].text").value("성장"))
                .andExpect(jsonPath("$.results.words[0].count").value(2));

        // 6. 결과 가리기 → 진행자 화면에 결과가 오지 않는다
        mvc.perform(admin(post("/api/admin/events/" + eventId + "/results-hidden"), token).content("{\"hidden\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/p/" + code + "/screen"))
                .andExpect(jsonPath("$.resultsHidden").value(true))
                .andExpect(jsonPath("$.results").doesNotExist());
        mvc.perform(admin(post("/api/admin/events/" + eventId + "/results-hidden"), token).content("{\"hidden\":false}"));

        // 7. 운영자가 답 하나를 숨기면 집계에서 빠진다
        String live = mvc.perform(admin(get("/api/admin/events/" + eventId + "/live"), token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int firstAnswerId = JsonPath.read(live, "$.results.answers[0].id");
        mvc.perform(admin(post("/api/admin/responses/" + firstAnswerId + "/hidden"), token).content("{\"hidden\":true}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/p/" + code + "/screen"))
                .andExpect(jsonPath("$.results.words[0].count").value(1));

        // 8. CSV 내보내기
        mvc.perform(admin(get("/api/admin/events/" + eventId + "/export.csv"), token))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("올해를 한 단어로?")))
                .andExpect(content().string(containsString("숨김")));

        // 9. 결과 초기화 → 다시 답할 수 있다
        mvc.perform(admin(delete("/api/admin/events/" + eventId + "/responses"), token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/p/" + code + "/state").param("pid", PID))
                .andExpect(jsonPath("$.submitted").value(false));
    }

    @Test
    void 지나간_질문에는_답할_수_없다() throws Exception {
        String token = token();
        String event = mvc.perform(admin(post("/api/admin/events"), token).content(json("{'title':'t'}")))
                .andReturn().getResponse().getContentAsString();
        int eventId = JsonPath.read(event, "$.id");
        String code = JsonPath.read(event, "$.code");
        String q = mvc.perform(admin(post("/api/admin/events/" + eventId + "/questions"), token)
                        .content(json("{'type':'SCALE','title':'점수는?'}")))
                .andReturn().getResponse().getContentAsString();
        int qId = JsonPath.read(q, "$.id");

        mvc.perform(post("/api/p/" + code + "/responses").contentType(MediaType.APPLICATION_JSON)
                        .content(json("{'questionId':" + qId + ",'participantId':'" + PID + "','answers':['5']}")))
                .andExpect(status().isConflict());
    }

    @Test
    void 이미지가_아닌_파일은_배경으로_올릴_수_없다() throws Exception {
        String token = token();
        String event = mvc.perform(admin(post("/api/admin/events"), token).content(json("{'title':'t'}")))
                .andReturn().getResponse().getContentAsString();
        int eventId = JsonPath.read(event, "$.id");

        MockMultipartFile fake = new MockMultipartFile("file", "a.png", "image/png", "<svg></svg>".getBytes());
        mvc.perform(multipart("/api/admin/events/" + eventId + "/background").file(fake)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());

        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        String detail = mvc.perform(multipart("/api/admin/events/" + eventId + "/background")
                        .file(new MockMultipartFile("file", "bg.png", "image/png", png))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(detail, "$.backgroundUrl");
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        mvc.perform(get("/api/files/..%2F..%2Fsecret.png")).andExpect(status().isNotFound());
    }

    @Test
    void 장면별_음악을_올리고_지울_수_있다() throws Exception {
        String token = token();
        String event = mvc.perform(admin(post("/api/admin/events"), token).content(json("{'title':'t'}")))
                .andReturn().getResponse().getContentAsString();
        int eventId = JsonPath.read(event, "$.id");
        String code = JsonPath.read(event, "$.code");

        // 음악이 아닌 파일은 거절
        mvc.perform(multipart("/api/admin/events/" + eventId + "/music/lobby")
                        .file(new MockMultipartFile("file", "a.mp3", "audio/mpeg", "hello".getBytes()))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
        // 없는 장면
        mvc.perform(multipart("/api/admin/events/" + eventId + "/music/podium")
                        .file(new MockMultipartFile("file", "a.mp3", "audio/mpeg", new byte[]{'I', 'D', '3', 4, 0, 0}))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound());

        byte[] mp3 = {'I', 'D', '3', 4, 0, 0, 0, 0, 0, 0, 0, 0};
        String detail = mvc.perform(multipart("/api/admin/events/" + eventId + "/music/lobby")
                        .file(new MockMultipartFile("file", "song.mp3", "audio/mpeg", mp3))
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(detail, "$.music.lobby");
        assertThat(url).endsWith(".mp3");
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(content().contentType("audio/mpeg"));
        mvc.perform(get("/api/p/" + code + "/screen"))
                .andExpect(jsonPath("$.music.lobby").value(url))
                .andExpect(jsonPath("$.music.question").doesNotExist());

        mvc.perform(admin(delete("/api/admin/events/" + eventId + "/music/lobby"), token))
                .andExpect(jsonPath("$.music.lobby").doesNotExist());
        mvc.perform(get(url)).andExpect(status().isNotFound()); // 파일도 지워진다
    }
}
