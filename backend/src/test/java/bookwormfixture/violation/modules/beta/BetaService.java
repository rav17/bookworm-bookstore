package bookwormfixture.violation.modules.beta;

import bookwormfixture.violation.modules.alpha.AlphaService;

/** Violation: depends back on module {@code alpha}, closing the cycle alpha -> beta -> alpha. */
public class BetaService {

    private final AlphaService alpha = new AlphaService();

    public String describe() {
        return alpha.describe();
    }
}
