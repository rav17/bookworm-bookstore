package com.bookworm.platform.web;

import com.bookworm.contract.model.ErrorCode;
import com.bookworm.platform.error.PayloadTooLargeException;
import com.bookworm.platform.error.ProblemWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import org.springframework.http.MediaType;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Bounds JSON request bodies before the application parses them. Declared oversize requests are
 * rejected without opening the stream; requests with no length are counted as the message
 * converter reads them.
 */
public final class BoundedBodyFilter extends OncePerRequestFilter {

    private final long maxBodyBytes;
    private final ProblemWriter problems;

    public BoundedBodyFilter(long maxBodyBytes, ProblemWriter problems) {
        this.maxBodyBytes = maxBodyBytes;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!isJson(request.getContentType())) {
            chain.doFilter(request, response);
            return;
        }

        if (request.getContentLengthLong() > maxBodyBytes) {
            problems.write(ErrorCode.PAYLOAD_TOO_LARGE, request, response);
            return;
        }

        chain.doFilter(new BoundedRequest(request, maxBodyBytes), response);
    }

    private static boolean isJson(String contentType) {
        if (contentType == null) {
            return false;
        }
        try {
            String subtype = MediaType.parseMediaType(contentType).getSubtype();
            return "json".equalsIgnoreCase(subtype) || subtype.toLowerCase(java.util.Locale.ROOT).endsWith("+json");
        } catch (InvalidMediaTypeException invalidMediaType) {
            return false;
        }
    }

    private static final class BoundedRequest extends HttpServletRequestWrapper {

        private final long limit;
        private ServletInputStream inputStream;
        private BufferedReader reader;

        private BoundedRequest(HttpServletRequest request, long limit) {
            super(request);
            this.limit = limit;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (inputStream == null) {
                inputStream = new CountingServletInputStream(super.getInputStream(), limit);
            }
            return inputStream;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            if (reader == null) {
                String encoding = getCharacterEncoding();
                reader = encoding == null
                        ? new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8))
                        : new BufferedReader(new InputStreamReader(getInputStream(), encoding));
            }
            return reader;
        }
    }

    private static final class CountingServletInputStream extends ServletInputStream {

        private final ServletInputStream delegate;
        private final long limit;
        private long bytesRead;

        private CountingServletInputStream(ServletInputStream delegate, long limit) {
            this.delegate = delegate;
            this.limit = limit;
        }

        @Override
        public int read() throws IOException {
            int value = delegate.read();
            if (value != -1) {
                recordRead(1);
            }
            return value;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            if (length == 0) {
                return 0;
            }
            long remaining = limit - bytesRead;
            int boundedLength = remaining < length ? (int) remaining + 1 : length;
            int count = delegate.read(bytes, offset, boundedLength);
            if (count > 0) {
                recordRead(count);
            }
            return count;
        }

        @Override
        public boolean isFinished() {
            return delegate.isFinished();
        }

        @Override
        public boolean isReady() {
            return delegate.isReady();
        }

        @Override
        public void setReadListener(ReadListener listener) {
            delegate.setReadListener(listener);
        }

        private void recordRead(int count) throws PayloadTooLargeException {
            bytesRead += count;
            if (bytesRead > limit) {
                throw new PayloadTooLargeException(limit);
            }
        }
    }
}
