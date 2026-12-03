package com.bookworm.platform.security;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.error.ProblemFactory;
import com.bookworm.platform.error.ProblemWriter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.security.web.firewall.RequestRejectedHandler;

public final class ProblemRequestRejectedHandler implements RequestRejectedHandler {

    private final ProblemWriter problemWriter;

    public ProblemRequestRejectedHandler(ProblemWriter problemWriter) {
        this.problemWriter = problemWriter;
    }

    @Override
    public void handle(
            HttpServletRequest request, HttpServletResponse response, RequestRejectedException requestRejected)
            throws IOException, ServletException {
        // The firewall rejected this URI as unsafe, so it is not echoed back as the problem instance.
        problemWriter.write(ProblemFactory.create(ErrorCode.MALFORMED_REQUEST, request, null), request, response);
    }
}
