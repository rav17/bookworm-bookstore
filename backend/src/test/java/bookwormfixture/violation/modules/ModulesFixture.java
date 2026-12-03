package bookwormfixture.violation.modules;

import org.springframework.modulith.Modulithic;

/**
 * Root of a deliberately broken two-module arrangement ({@code alpha}, {@code beta}) used only by
 * {@code GuardMetaTest}. It lives outside {@code com.bookworm}, so no application scan reaches it.
 */
@Modulithic
public final class ModulesFixture {

    private ModulesFixture() {
    }
}
