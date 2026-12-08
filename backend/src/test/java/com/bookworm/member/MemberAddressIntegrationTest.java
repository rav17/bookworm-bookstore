package com.bookworm.member;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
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
class MemberAddressIntegrationTest extends DatabaseBackedTest {

    private static final String PASSWORD = "  Address-Password-12345  ";
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("a member manages five addresses and deleting the selected default leaves none")
    void managesAddressesAndDefaultSelection() throws Exception {
        MemberSession member = registerAndSignIn();
        List<String> addressIds = new java.util.ArrayList<>();

        for (int index = 0; index < 5; index++) {
            MvcResult created = mockMvc.perform(post("/api/v1/members/me/addresses")
                            .session(member.session())
                            .with(CsrfCookie.valid())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(addressPayload(index == 0 ? "  Recipient One  " : "Recipient " + index)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.memberId").doesNotExist())
                    .andExpect(jsonPath("$.recipientName").value(index == 0 ? "Recipient One" : "Recipient " + index))
                    .andExpect(jsonPath("$.isDefault").value(false))
                    .andReturn();
            addressIds.add(addressId(created));
        }

        MvcResult listed = mockMvc.perform(get("/api/v1/members/me/addresses").session(member.session()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat((List<?>) JsonPath.read(listed.getResponse().getContentAsString(), "$")).hasSize(5);

        mockMvc.perform(patch(addressPath(addressIds.get(2)))
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"locality\":\"Updated City\",\"label\":\"Work\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locality").value("Updated City"))
                .andExpect(jsonPath("$.label").value("Work"));
        mockMvc.perform(delete(addressPath(addressIds.get(4)))
                        .session(member.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());

        setDefault(member.session(), addressIds.get(0)).andExpect(status().isOk());
        setDefault(member.session(), addressIds.get(1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(true));

        mockMvc.perform(delete(addressPath(addressIds.get(1)))
                        .session(member.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());

        MvcResult afterDelete = mockMvc.perform(get("/api/v1/members/me/addresses").session(member.session()))
                .andExpect(status().isOk())
                .andReturn();
        List<?> defaults = JsonPath.read(afterDelete.getResponse().getContentAsString(), "$[?(@.isDefault == true)]");
        assertThat(defaults).isEmpty();
        assertThat((List<?>) JsonPath.read(afterDelete.getResponse().getContentAsString(), "$")).hasSize(3);
    }

    @Test
    @DisplayName("foreign-owned and absent address identifiers have identical 404 responses")
    void hidesForeignAddressOwnership() throws Exception {
        MemberSession owner = registerAndSignIn();
        MemberSession other = registerAndSignIn();
        String ownedAddress = addressId(mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(owner.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("Owner Recipient")))
                .andExpect(status().isCreated())
                .andReturn());
        String absentAddress = UUID.randomUUID().toString();

        String foreignRead = mockMvc.perform(get(addressPath(ownedAddress)).session(other.session()))
                .andExpect(problem(ErrorCode.NOT_FOUND))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String absentRead = mockMvc.perform(get(addressPath(absentAddress)).session(other.session()))
                .andExpect(problem(ErrorCode.NOT_FOUND))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(normalizeProblem(foreignRead)).isEqualTo(normalizeProblem(absentRead));

        String patch = "{\"locality\":\"Changed City\"}";
        String foreignUpdate = mockMvc.perform(patch(addressPath(ownedAddress))
                        .session(other.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(patch))
                .andExpect(problem(ErrorCode.NOT_FOUND))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String absentUpdate = mockMvc.perform(patch(addressPath(absentAddress))
                        .session(other.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(patch))
                .andExpect(problem(ErrorCode.NOT_FOUND))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(normalizeProblem(foreignUpdate)).isEqualTo(normalizeProblem(absentUpdate));

        String foreignDelete = mockMvc.perform(delete(addressPath(ownedAddress))
                        .session(other.session())
                        .with(CsrfCookie.valid()))
                .andExpect(problem(ErrorCode.NOT_FOUND))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String absentDelete = mockMvc.perform(delete(addressPath(absentAddress))
                        .session(other.session())
                        .with(CsrfCookie.valid()))
                .andExpect(problem(ErrorCode.NOT_FOUND))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(normalizeProblem(foreignDelete)).isEqualTo(normalizeProblem(absentDelete));

        mockMvc.perform(get(addressPath(ownedAddress)).session(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.locality").value("Example City"))
                .andExpect(jsonPath("$.recipientName").value("Owner Recipient"));
    }

    @Test
    @DisplayName("address validation accepts omitted optional fields and rejects client-owned properties")
    void validatesAddressInputAndRejectsClientFields() throws Exception {
        MemberSession member = registerAndSignIn();

        mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recipientName\":\"Recipient\"}"))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));

        mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("Recipient").replace("\"countryCode\": \"US\"", "\"countryCode\": \"us\"")))
                .andExpect(problem(ErrorCode.VALIDATION_FAILED));

        mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("   ")))
                .andExpect(status().isBadRequest());

        String forbidden = """
                {
                  "recipientName": "Recipient",
                  "contactPhone": "+1-555-0100",
                  "addressLine1": "1 Main Street",
                  "locality": "Example City",
                  "region": "Example Region",
                  "postalCode": "A1B 2C3",
                  "countryCode": "US",
                  "id": "%s",
                  "memberId": "%s",
                  "isDefault": true,
                  "createdAt": "2026-01-01T00:00:00Z"
                }
                """.formatted(UUID.randomUUID(), UUID.randomUUID());
        mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(forbidden))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));

        MvcResult created = mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("Recipient")))
                .andExpect(status().isCreated())
                .andReturn();
        String id = addressId(created);
        mockMvc.perform(patch(addressPath(id))
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(patch(addressPath(id))
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"isDefault\":true,\"memberId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));
    }

    @Test
    @DisplayName("address writes accept assigned country codes and reject unassigned codes")
    void validatesAssignedCountryCodesOnCreateAndUpdate() throws Exception {
        MemberSession member = registerAndSignIn();

        mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("Recipient")))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("Unassigned").replace("\"countryCode\": \"US\"", "\"countryCode\": \"ZZ\"")))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));

        String id = addressId(mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("Persisted")))
                .andExpect(status().isCreated())
                .andReturn());
        mockMvc.perform(patch(addressPath(id))
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"countryCode\":\"ZZ\"}"))
                .andExpect(problem(ErrorCode.MALFORMED_REQUEST));

        mockMvc.perform(get(addressPath(id)).session(member.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.countryCode").value("US"));
    }

    @Test
    @DisplayName("concurrent default changes preserve the one-default-per-member database invariant")
    void concurrentDefaultChangesLeaveExactlyOneDefault() throws Exception {
        MemberSession member = registerAndSignIn();
        String first = addressId(mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("First Recipient")))
                .andExpect(status().isCreated())
                .andReturn());
        String second = addressId(mockMvc.perform(post("/api/v1/members/me/addresses")
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(addressPayload("Second Recipient")))
                .andExpect(status().isCreated())
                .andReturn());

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> firstStatus = executor.submit(() -> setDefaultConcurrently(member.session(), first, ready, start));
            Future<Integer> secondStatus =
                    executor.submit(() -> setDefaultConcurrently(member.session(), second, ready, start));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(firstStatus.get(10, TimeUnit.SECONDS)).isEqualTo(200);
            assertThat(secondStatus.get(10, TimeUnit.SECONDS)).isEqualTo(200);
        } finally {
            executor.shutdownNow();
        }

        MvcResult listed = mockMvc.perform(get("/api/v1/members/me/addresses").session(member.session()))
                .andExpect(status().isOk())
                .andReturn();
        List<?> defaults = JsonPath.read(listed.getResponse().getContentAsString(), "$[?(@.isDefault == true)]");
        assertThat(defaults).hasSize(1);
    }

    private org.springframework.test.web.servlet.ResultActions setDefault(MockHttpSession session, String id)
            throws Exception {
        return mockMvc.perform(put(addressPath(id) + "/default")
                .session(session)
                .with(CsrfCookie.valid()));
    }

    private int setDefaultConcurrently(
            MockHttpSession session, String id, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent address update did not start");
        }
        return setDefault(session, id).andReturn().getResponse().getStatus();
    }

    private MemberSession registerAndSignIn() throws Exception {
        String username = "address" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113." + PEER_ADDRESSES.incrementAndGet());
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isCreated());

        MvcResult login = mockMvc.perform(post("/api/v1/auth/session")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return new MemberSession((MockHttpSession) login.getRequest().getSession(false));
    }

    private static String addressPayload(String recipientName) {
        return """
                {
                  "recipientName": "%s",
                  "contactPhone": "+1-555-0100",
                  "addressLine1": "1 Main Street",
                  "locality": "Example City",
                  "region": "Example Region",
                  "postalCode": "A1B 2C3",
                  "countryCode": "US"
                }
                """.formatted(recipientName);
    }

    private static String addressId(MvcResult result) throws Exception {
        return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
    }

    private static String addressPath(String id) {
        return "/api/v1/members/me/addresses/" + id;
    }

    private static String normalizeProblem(String problem) {
        return problem.replaceAll("\"instance\":\"[^\"]*\"", "\"instance\":\"/normalized\"")
                .replaceAll("\"correlationId\":\"[^\"]*\"", "\"correlationId\":\"normalized\"");
    }

    private record MemberSession(MockHttpSession session) {}
}
