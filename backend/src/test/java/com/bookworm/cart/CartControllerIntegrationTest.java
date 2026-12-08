package com.bookworm.cart;

import static com.bookworm.support.ProblemAssertions.problem;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bookworm.BookWormApplication;
import com.bookworm.catalog.book.CartOfferReadService;
import com.bookworm.contract.model.ErrorCode;
import com.bookworm.support.CsrfCookie;
import com.bookworm.support.DatabaseBackedTest;
import java.util.UUID;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

@SpringBootTest(
        classes = BookWormApplication.class,
        properties = {
            "BOOKWORM_DB_URL=jdbc:postgresql://127.0.0.1:1/unused?connectTimeout=3",
            "BOOKWORM_DB_USER=bookworm_app",
            "BOOKWORM_DB_PASSWORD=test-password"
        })
@AutoConfigureMockMvc
class CartControllerIntegrationTest extends DatabaseBackedTest {

    private static final String PASSWORD = "Cart-Password-12345";
    private static final UUID EBOOK = UUID.fromString("60000000-0000-0000-0000-000000000001");
    private static final UUID PAPERBACK = UUID.fromString("60000000-0000-0000-0000-000000000002");
    private static final UUID BOOK = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private static final AtomicInteger PEER_ADDRESSES = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoSpyBean
    private CartOfferReadService catalogOffers;

    private final AtomicReference<ReadBarrier> readBarrier = new AtomicReference<>();

    @Test
    @DisplayName("a guest can read, set, and remove lines without reserving stock")
    void guestCanEditAndReadItsCart() throws Exception {
        MockHttpSession guest = new MockHttpSession();
        int stockBefore = stock();

        mockMvc.perform(get("/api/v1/cart").session(guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.itemCount").value(0))
                .andExpect(jsonPath("$.totals.payable.amount").value(0));

        mockMvc.perform(put(itemPath(EBOOK))
                        .session(guest)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.itemCount").value(2));

        mockMvc.perform(put(itemPath(EBOOK))
                        .session(guest)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.itemCount").value(3));

        mockMvc.perform(delete(itemPath(EBOOK)).session(guest).with(CsrfCookie.valid()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.itemCount").value(0))
                .andExpect(jsonPath("$.totals.payable.amount").value(0));

        assertThat(stock()).isEqualTo(stockBefore);
    }

    @Test
    @DisplayName("guest baskets are isolated and an invalidated session does not regain its old basket")
    void guestSessionsAreIsolatedAndExpiryClearsState() throws Exception {
        MockHttpSession firstGuest = new MockHttpSession();
        MockHttpSession secondGuest = new MockHttpSession();
        mockMvc.perform(put(itemPath(EBOOK))
                        .session(firstGuest)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/cart").session(secondGuest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());

        firstGuest.invalidate();
        mockMvc.perform(get("/api/v1/cart").session(new MockHttpSession()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.itemCount").value(0));
    }

    @Test
    @DisplayName("cart mutations require the SPA CSRF cookie/header pair and rejected writes are unchanged")
    void mutationsRequireCsrf() throws Exception {
        MockHttpSession guest = new MockHttpSession();

        mockMvc.perform(put(itemPath(EBOOK))
                        .session(guest)
                        .with(CsrfCookie.cookieOnly())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(problem(ErrorCode.AUTHENTICATION_REQUIRED));

        mockMvc.perform(get("/api/v1/cart").session(guest))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    @DisplayName("a signed-in member recovers its private cart after sign-out and sign-in")
    void memberCartPersistsAcrossAuthenticationSessions() throws Exception {
        MemberSession member = registerAndSignIn();
        mockMvc.perform(put(itemPath(PAPERBACK))
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(2));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .session(member.session())
                        .with(CsrfCookie.valid()))
                .andExpect(status().isNoContent());

        MemberSession nextSignIn = signIn(member.username());
        mockMvc.perform(get("/api/v1/cart").session(nextSignIn.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].bookFormatId").value(PAPERBACK.toString()))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.itemCount").value(2));
    }

    @Test
    @DisplayName("simultaneous member updates report one safe conflict and preserve the committed line")
    void concurrentMemberUpdatesReturnConflictWithoutLosingCommittedState() throws Exception {
        MemberSession member = registerAndSignIn();
        mockMvc.perform(put(itemPath(EBOOK))
                        .session(member.session())
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":1}"))
                .andExpect(status().isOk());

        ReadBarrier barrier = new ReadBarrier();
        readBarrier.set(barrier);
        doAnswer(invocation -> {
                    ReadBarrier active = readBarrier.get();
                    if (active != null && active.claim()) {
                        active.ready().countDown();
                        if (!active.start().await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Concurrent cart updates did not reach the read barrier");
                        }
                    }
                    return invocation.callRealMethod();
                })
                .when(catalogOffers)
                .findByFormatIds(anyCollection());

        CountDownLatch ready = barrier.ready();
        CountDownLatch start = barrier.start();
        CountDownLatch requestsReady = new CountDownLatch(2);
        CountDownLatch requestsStart = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> first =
                    executor.submit(() -> updateCart(member.session(), EBOOK, 2, requestsReady, requestsStart));
            Future<Integer> second =
                    executor.submit(() -> updateCart(member.session(), PAPERBACK, 1, requestsReady, requestsStart));
            assertThat(requestsReady.await(5, TimeUnit.SECONDS)).isTrue();
            requestsStart.countDown();
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            int firstStatus = first.get(10, TimeUnit.SECONDS);
            int secondStatus = second.get(10, TimeUnit.SECONDS);
            assertThat(List.of(firstStatus, secondStatus)).containsExactlyInAnyOrder(200, 409);
            if (firstStatus == 200) {
                mockMvc.perform(get("/api/v1/cart").session(member.session()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.items.length()").value(1))
                        .andExpect(jsonPath("$.items[0].bookFormatId").value(EBOOK.toString()))
                        .andExpect(jsonPath("$.items[0].quantity").value(2));
            } else {
                mockMvc.perform(get("/api/v1/cart").session(member.session()))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.items.length()").value(2))
                        .andExpect(jsonPath("$.itemCount").value(2));
            }
        } finally {
            readBarrier.set(null);
            executor.shutdownNow();
        }
    }

    private int updateCart(
            MockHttpSession session,
            UUID formatId,
            int quantity,
            CountDownLatch ready,
            CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent cart update did not start");
        }
        return mockMvc.perform(put(itemPath(formatId))
                        .session(session)
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":" + quantity + "}"))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private MemberSession registerAndSignIn() throws Exception {
        String username = "cart" + suffix();
        mockMvc.perform(post("/api/v1/members")
                        .with(CsrfCookie.valid())
                        .with(request -> {
                            request.setRemoteAddr("203.0.113." + PEER_ADDRESSES.incrementAndGet());
                            return request;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isCreated());

        return signIn(username);
    }

    private MemberSession signIn(String username) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v1/auth/session")
                        .with(CsrfCookie.valid())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return new MemberSession(username, (MockHttpSession) login.getRequest().getSession(false));
    }

    private int stock() {
        return jdbc.queryForObject("SELECT available_quantity FROM book_stock WHERE book_id = ?", Integer.class, BOOK);
    }

    private static String itemPath(UUID formatId) {
        return "/api/v1/cart/items/" + formatId;
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    private record MemberSession(String username, MockHttpSession session) {}

    private static final class ReadBarrier {

        private final CountDownLatch ready = new CountDownLatch(2);
        private final CountDownLatch start = new CountDownLatch(1);
        private final AtomicInteger remaining = new AtomicInteger(2);

        private CountDownLatch ready() {
            return ready;
        }

        private CountDownLatch start() {
            return start;
        }

        private boolean claim() {
            return remaining.getAndUpdate(value -> value > 0 ? value - 1 : 0) > 0;
        }
    }
}
