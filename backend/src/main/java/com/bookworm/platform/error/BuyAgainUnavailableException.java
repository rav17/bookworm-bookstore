package com.bookworm.platform.error;

import com.bookworm.contract.model.FieldError;
import java.util.List;

public final class BuyAgainUnavailableException extends RuntimeException {

    private final List<FieldError> errors;

    public BuyAgainUnavailableException(List<FieldError> errors) {
        this.errors = List.copyOf(errors);
        if (this.errors.isEmpty()) {
            throw new IllegalArgumentException("Buy Again errors must identify at least one unavailable format");
        }
    }

    public List<FieldError> errors() {
        return errors;
    }
}
