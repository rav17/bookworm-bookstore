package com.bookworm.platform.error;

import java.io.IOException;

/**
 * A request body went past {@code app.http.max-body-bytes} while it was being read. It is an
 * {@link IOException} so that it surfaces from any reader of the request stream; the error advice
 * turns it into a {@code PAYLOAD_TOO_LARGE} problem however the reader wrapped it. Lives next to the
 * advice, not with the filter that throws it, so the filter may depend on the error package and not
 * the other way round.
 */
public class PayloadTooLargeException extends IOException {

    public PayloadTooLargeException(long limitBytes) {
        super("Request body exceeds " + limitBytes + " bytes");
    }
}
