package com.meridian.modules.auth.service;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {
    @Test
    void trustsExplicitLoopbackProxyAndUsesRealIp() {
        ClientIpResolver resolver = resolver(List.of("127.0.0.1", "::1"));
        MockHttpServletRequest request = request("127.0.0.1", "198.51.100.10");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.10");
    }

    @Test
    void ignoresRealIpFromUntrustedDirectClient() {
        ClientIpResolver resolver = resolver(List.of("127.0.0.1"));
        MockHttpServletRequest request = request("203.0.113.20", "198.51.100.10");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.20");
    }

    @Test
    void supportsExplicitTrustedProxyCidr() {
        ClientIpResolver resolver = resolver(List.of("172.16.0.0/12"));
        MockHttpServletRequest request = request("172.18.0.5", "198.51.100.10");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.10");
    }

    @Test
    void ignoresInvalidRealIpHeader() {
        ClientIpResolver resolver = resolver(List.of("127.0.0.1"));
        MockHttpServletRequest request = request("127.0.0.1", "not-an-ip");

        assertThat(resolver.resolve(request)).isEqualTo("127.0.0.1");
    }

    private ClientIpResolver resolver(List<String> trustedProxies) {
        return new ClientIpResolver(new LoginThrottleProperties(
                5,
                20,
                Duration.ofMinutes(15),
                10,
                trustedProxies
        ));
    }

    private MockHttpServletRequest request(String remoteAddr, String realIp) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        request.addHeader("X-Real-IP", realIp);
        return request;
    }
}
