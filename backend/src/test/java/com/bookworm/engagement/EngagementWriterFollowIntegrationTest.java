package com.bookworm.engagement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
@AutoConfigureMockMvc
class EngagementWriterFollowIntegrationTest extends DatabaseBackedTest {

    private static final UUID WRITER_ONE = writerId(1);
    private static final UUID WRITER_TWO = writerId(2);
    private static final UUID WRITER_THREE = writerId(3);
    private static final String PASSWORD = "Writer-Follow-Integration-Password-12345";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void resetFollowFixtures() {
        jdbc.update("DELETE FROM followed_writer");
    }

    @Test
    @DisplayName("writer follows are idempotent and isolated, and unknown writers do not disrupt saved lists")
    void followsAreMemberScopedAndIdempotent() throws Exception {
        Member owner = registerAndSignIn();
        Member other = registerAndSignIn();

        follow(owner.session(), WRITER_ONE);
        follow(owner.session(), WRITER_ONE);
        follow(owner.session(), WRITER_TWO);
        follow(other.session(), WRITER_THREE);
        mockMvc.perform(put("/api/v1/members/me/writers/{writerId}", UUID.randomUUID())
                        .session(owner.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/members/me/writers/{writerId}", WRITER_ONE)
                        .session(other.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());

        MvcResult ownerList = mockMvc.perform(
                        get("/api/v1/members/me/writers").session(owner.session()).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(2))
                .andReturn();
        assertThat(writerIds(ownerList)).containsExactly(WRITER_ONE.toString(), WRITER_TWO.toString());
        mockMvc.perform(get("/api/v1/members/me/writers").session(other.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItems").value(1))
                .andExpect(jsonPath("$.items[0].id").value(WRITER_THREE.toString()));

        mockMvc.perform(delete("/api/v1/members/me/writers/{writerId}", WRITER_ONE)
                        .session(owner.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());
        mockMvc.perform(delete("/api/v1/members/me/writers/{writerId}", WRITER_ONE)
                        .session(owner.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());
        assertThat(followCount(owner.id())).isEqualTo(1);
    }

    @Test
    @DisplayName("followed-writer pages default to 20, cap at 100, and keep a stable follow-time/UUID order")
    void writerPagingIsBoundedAndStable() throws Exception {
        Member owner = registerAndSignIn();
        List<UUID> writers = createWriters(22);
        for (UUID writer : writers) {
            follow(owner.session(), writer);
        }

        MvcResult defaultPage = mockMvc.perform(get("/api/v1/members/me/writers").session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalItems").value(22))
                .andExpect(jsonPath("$.hasNext").value(true))
                .andReturn();
        assertThat(writerIds(defaultPage)).hasSize(20);

        MvcResult maximumPage = mockMvc.perform(
                        get("/api/v1/members/me/writers").session(owner.session()).param("size", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andReturn();
        assertThat(writerIds(maximumPage))
                .containsExactlyElementsOf(savedWriterIds(owner.id()).stream().map(UUID::toString).toList());

        mockMvc.perform(get("/api/v1/members/me/writers").session(owner.session()).param("size", "101"))
                .andExpect(status().isBadRequest());
    }

    private List<UUID> createWriters(int count) {
        List<UUID> writers = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            UUID id = UUID.nameUUIDFromBytes(("follow-writer-" + index).getBytes(StandardCharsets.UTF_8));
            jdbc.update(
                    "INSERT INTO author (id, name, biography) VALUES (?, ?, 'Writer follow test fixture')",
                    id,
                    "Follow Writer " + index);
            writers.add(id);
        }
        return List.copyOf(writers);
    }

    private void follow(MockHttpSession session, UUID writerId) throws Exception {
        mockMvc.perform(put("/api/v1/members/me/writers/{writerId}", writerId)
                        .session(session)
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());
    }

    private List<UUID> savedWriterIds(UUID memberId) {
        return jdbc.query(
                "SELECT author_id FROM followed_writer WHERE member_id = ? ORDER BY created_at, author_id",
                (result, rowNumber) -> result.getObject("author_id", UUID.class),
                memberId);
    }

    private long followCount(UUID memberId) {
        return jdbc.queryForObject("SELECT count(*) FROM followed_writer WHERE member_id = ?", Long.class, memberId);
    }

    private Member registerAndSignIn() throws Exception {
        String username = "writer" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String body = "{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}";
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("198.51.100." + PEER_ADDRESSES.incrementAndGet());
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated());
        MvcResult login = mockMvc.perform(post("/api/v1/auth/session")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        UUID memberId = jdbc.queryForObject(
                "SELECT id FROM member_account WHERE username = ?", UUID.class, username);
        return new Member(memberId, (MockHttpSession) login.getRequest().getSession(false));
    }

    private static List<String> writerIds(MvcResult result) throws Exception {
        List<?> ids = JsonPath.read(result.getResponse().getContentAsString(), "$.items[*].id");
        return ids.stream().map(String.class::cast).toList();
    }

    private static UUID writerId(int number) {
        return UUID.fromString("30000000-0000-0000-0000-%012d".formatted(number));
    }

    private record Member(UUID id, MockHttpSession session) {}
}
