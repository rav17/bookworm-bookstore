package bookwormfixture.violation.rules.repository;

/** A plain interface in a repository package; deliberately not a Spring Data repository, so nothing scans it. */
public interface BookRepository {

    long count();
}
