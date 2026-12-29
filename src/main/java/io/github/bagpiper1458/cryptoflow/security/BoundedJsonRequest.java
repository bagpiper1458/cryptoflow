package io.github.bagpiper1458.cryptoflow.security;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

/** One synchronous cursor over the bytes owned by this request. Headers remain unchanged. */
final class BoundedJsonRequest extends HttpServletRequestWrapper {

    private final BodyStream stream;
    private boolean streamRequested;
    private BufferedReader reader;

    BoundedJsonRequest(HttpServletRequest request, byte[] body) {
        super(request);
        stream = new BodyStream(body);
    }

    @Override
    public ServletInputStream getInputStream() {
        if (reader != null) {
            throw new IllegalStateException("Reader already requested");
        }
        streamRequested = true;
        return stream;
    }

    @Override
    public BufferedReader getReader() throws UnsupportedEncodingException {
        if (streamRequested) {
            throw new IllegalStateException("Input stream already requested");
        }
        if (reader == null) {
            String encoding = getCharacterEncoding();
            reader = new BufferedReader(encoding == null
                ? new InputStreamReader(stream, StandardCharsets.ISO_8859_1)
                : new InputStreamReader(stream, encoding));
        }
        return reader;
    }

    private static final class BodyStream extends ServletInputStream {
        private final ByteArrayInputStream bytes;

        BodyStream(byte[] body) {
            bytes = new ByteArrayInputStream(body);
        }

        @Override
        public int read() {
            return bytes.read();
        }

        @Override
        public int read(byte[] buffer, int offset, int length) {
            return bytes.read(buffer, offset, length);
        }

        @Override
        public int available() {
            return bytes.available();
        }

        @Override
        public boolean isFinished() {
            return available() == 0;
        }

        @Override
        public boolean isReady() {
            return !isFinished();
        }

        @Override
        public void setReadListener(ReadListener listener) {
            throw new IllegalStateException("Only synchronous JSON reads are supported");
        }
    }
}
