package bookwormfixture.violation.rules.web;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** Violation: an entity in a web package. Outside {@code com.bookworm}, so JPA entity scanning never finds it. */
@Entity
public class BookEntity {

    @Id
    private Long id;

    public Long getId() {
        return id;
    }
}
