package com.portfolio.baia;

import com.portfolio.baia.common.RequestIdFilter;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** Teste unitário do filtro de correlação: sem Spring, sem Docker. */
class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    private record Result(String header, String mdcDuringRequest) {
    }

    private Result call(String incomingId) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/me");
        if (incomingId != null) {
            request.addHeader(RequestIdFilter.HEADER, incomingId);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> seen.set(MDC.get(RequestIdFilter.MDC_KEY));
        filter.doFilter(request, response, chain);
        return new Result(response.getHeader(RequestIdFilter.HEADER), seen.get());
    }

    @Test
    void reusesASafeIncomingId() throws Exception {
        Result result = call("req-123.abc_XYZ");
        assertThat(result.header()).isEqualTo("req-123.abc_XYZ");
        assertThat(result.mdcDuringRequest()).isEqualTo("req-123.abc_XYZ");
    }

    @Test
    void generatesAnIdWhenMissing() throws Exception {
        Result result = call(null);
        assertThat(result.header()).isNotBlank();
        assertThat(result.mdcDuringRequest()).isEqualTo(result.header());
    }

    @Test
    void replacesUnsafeIncomingIds() throws Exception {
        String unsafe = "abc def\nX-Injected: 1";
        Result result = call(unsafe);
        assertThat(result.header()).isNotEqualTo(unsafe).doesNotContain("\n").doesNotContain(" ");
        assertThat(call("x".repeat(65)).header()).hasSize(36); // UUID gerado
    }

    @Test
    void clearsTheMdcAfterTheRequest() throws Exception {
        call("req-1");
        assertThat(MDC.get(RequestIdFilter.MDC_KEY)).isNull();
    }
}
