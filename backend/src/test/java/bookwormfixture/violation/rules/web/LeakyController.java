package bookwormfixture.violation.rules.web;

import bookwormfixture.violation.rules.repository.BookRepository;
import jakarta.persistence.EntityManager;

/** Violation: a web-package class that uses a repository, the entity manager and an entity. */
public class LeakyController {

    private final BookRepository repository;
    private final EntityManager entityManager;

    LeakyController(BookRepository repository, EntityManager entityManager) {
        this.repository = repository;
        this.entityManager = entityManager;
    }

    BookEntity find(long id) {
        return repository.count() > 0 ? entityManager.find(BookEntity.class, id) : null;
    }
}
