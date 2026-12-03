package bookwormfixture.violation.modules.alpha;

import bookwormfixture.violation.modules.beta.internal.BetaInternals;

/** Violation: reaches into the internal sub-package of module {@code beta}. */
public class AlphaService {

    public String describe() {
        return new BetaInternals().secret();
    }
}
