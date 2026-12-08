package com.bookworm.cart;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.cart.service.CartTransferService;
import com.bookworm.cart.session.GuestBasket;
import com.bookworm.cart.session.GuestCartSessionStore;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.error.ResourceConflictException;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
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
class CartSessionMergeIntegrationTest extends DatabaseBackedTest {

    private static final String PASSWORD = "Cart-Password-12345";
    private static final UUID EBOOK = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID OTHER_EBOOK = UUID.fromString("60000000-0000-0000-0000-000000000003");
    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final UUID OTHER_BOOK = UUID.fromString("40000000-0000-0000-0000-000000000002");
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private GuestCartSessionStore guestCarts;

    @Autowired
    private CartTransferService transfers;

    @Test
    @DisplayName("sign-in merges equal formats once and retains a merged overstock line")
    void successfulSignInMergesOnceAndFlagsOverstock() throws Exception {
        jdbc.update("UPDATE book_stock SET available_quantity = 3 WHERE book_id = ?", BOOK);
        jdbc.update("UPDATE book_stock SET available_quantity = 5 WHERE book_id = ?", OTHER_BOOK);
        MemberCredentials member = registerMember();
        MockHttpSession memberSession = signIn(member, null);
        mockMvc.perform(put(itemPath(EBOOK))
                        .session(memberSession)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());

        MockHttpSession guestSession = new MockHttpSession();
        mockMvc.perform(put(itemPath(EBOOK))
                        .session(guestSession)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());
        mockMvc.perform(put(itemPath(OTHER_EBOOK))
                        .session(guestSession)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(status().isOk());

        GuestBasket transferredBasket = guestCarts.get(guestSession).orElseThrow();
        String oldSessionId = guestSession.getId();
        MockHttpSession authenticated = signIn(member, guestSession);
        assertThat(authenticated.getId()).isNotEqualTo(oldSessionId);
        assertThat(guestCarts.get(authenticated)).isEmpty();

        MvcResult merged = mockMvc.perform(get("/api/v1/cart").session(authenticated))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.itemCount").value(5))
                .andReturn();
        assertThat(line(merged, EBOOK).get("quantity")).isEqualTo(4);
        assertThat(line(merged, EBOOK).get("available")).isEqualTo(false);

        MockHttpSession sameOwnerRetry = new MockHttpSession();
        guestCarts.save(sameOwnerRetry, transferredBasket);
        transfers.transferGuestBasket(sameOwnerRetry, member.id());
        MvcResult afterRetry = mockMvc.perform(get("/api/v1/cart").session(authenticated))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(5))
                .andReturn();
        assertThat(line(afterRetry, EBOOK).get("quantity")).isEqualTo(4);

        MemberCredentials otherMember = registerMember();
        MockHttpSession replay = new MockHttpSession();
        guestCarts.save(replay, transferredBasket);
        assertThatThrownBy(() -> transfers.transferGuestBasket(replay, otherMember.id()))
                .isInstanceOf(ResourceConflictException.class);
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM cart WHERE member_id = ?",
                        Integer.class,
                        otherMember.id()))
                .isZero();
    }

    @Test
    @DisplayName("failed authentication leaves guest selections in place and transfers nothing")
    void failedAuthenticationDoesNotTransferGuestSelections() throws Exception {
        MemberCredentials member = registerMember();
        MockHttpSession guest = new MockHttpSession();
        mockMvc.perform(put(itemPath(EBOOK))
                        .session(guest)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/session")
                        .session(guest)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + member.username() + "\",\"password\":\"wrong-password-123\"}"))
                .andExpect(problem(ErrorCode.INVALID_CREDENTIALS));

        mockMvc.perform(get("/api/v1/cart").session(guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2));
        assertThat(jdbc.queryForObject(
                        "SELECT count(*) FROM guest_cart_transfer",
                        Integer.class))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM cart WHERE member_id = ?", Integer.class, member.id()))
                .isZero();
    }

    @Test
    @DisplayName("sign-out does not expose the persistent member cart as a guest basket")
    void signOutDoesNotExposeMemberCartToGuest() throws Exception {
        MemberCredentials member = registerMember();
        MockHttpSession authenticated = signIn(member, null);
        mockMvc.perform(put(itemPath(EBOOK))
                        .session(authenticated)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/auth/logout")
                        .session(authenticated)
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/cart").session(new MockHttpSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.itemCount").value(0));
    }

    private MemberCredentials registerMember() throws Exception {
        String username = "merge" + suffix();
        MvcResult result = mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113." + PEER_ADDRESSES.incrementAndGet());
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        UUID id = UUID.fromString(JsonPath.read(result.getResponse().getContentAsString(), "$.id"));
        return new MemberCredentials(id, username);
    }

    private MockHttpSession signIn(MemberCredentials member, MockHttpSession existingSession) throws Exception {
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request =
                post("/api/v1/auth/session")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + member.username() + "\",\"password\":\"" + PASSWORD + "\"}");
        if (existingSession != null) {
            request.session(existingSession).with(mockRequest -> {
                mockRequest.setRequestedSessionIdValid(true);
                return mockRequest;
            });
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private static String itemPath(UUID formatId) {
        return "/api/v1/cart/items/" + formatId;
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private static java.util.Map<String, Object> line(MvcResult result, UUID formatId) throws Exception {
        return JsonPath.<java.util.List<java.util.Map<String, Object>>>read(
                        result.getResponse().getContentAsString(), "$.items")
                .stream()
                .filter(item -> formatId.toString().equals(item.get("bookFormatId")))
                .findFirst()
                .orElseThrow();
    }

    private record MemberCredentials(UUID id, String username) {}
}
