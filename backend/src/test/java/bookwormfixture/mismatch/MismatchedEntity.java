package bookwormfixture.mismatch;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "t075_mismatched_entity")
public class MismatchedEntity {

    @Id
    private Long id;

    protected MismatchedEntity() {}
}
