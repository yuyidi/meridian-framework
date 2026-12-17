package com.meridian.modules.auth.service;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

@Service
public class ClientIpResolver {
    private static final Pattern IP_LITERAL = Pattern.compile("^[0-9A-Fa-f:.]+$");

    private final LoginThrottleProperties properties;

    public ClientIpResolver(LoginThrottleProperties properties) {
        this.properties = properties;
    }

    public String resolve(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        String realIp = request.getHeader("X-Real-IP");
        if (realIp == null || realIp.isBlank() || !isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }
        String candidate = realIp.trim();
        if (!IP_LITERAL.matcher(candidate).matches()) {
            return remoteAddr;
        }
        try {
            return InetAddress.getByName(candidate).getHostAddress();
        } catch (UnknownHostException exception) {
            return remoteAddr;
        }
    }

    private boolean isTrustedProxy(String remoteAddr) {
        return properties.trustedProxies().stream()
                .anyMatch(trustedProxy -> matchesTrustedProxy(remoteAddr, trustedProxy));
    }

    private boolean matchesTrustedProxy(String remoteAddr, String trustedProxy) {
        if (trustedProxy.equals(remoteAddr)) {
            return true;
        }
        if (!trustedProxy.contains("/")) {
            return false;
        }
        String[] parts = trustedProxy.split("/", 2);
        if (parts.length != 2) {
            return false;
        }
        try {
            int prefixLength = Integer.parseInt(parts[1]);
            byte[] remoteBytes = InetAddress.getByName(remoteAddr).getAddress();
            byte[] trustedBytes = InetAddress.getByName(parts[0]).getAddress();
            if (remoteBytes.length != trustedBytes.length || prefixLength < 0 || prefixLength > remoteBytes.length * 8) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            int remainingBits = prefixLength % 8;
            for (int index = 0; index < fullBytes; index++) {
                if (remoteBytes[index] != trustedBytes[index]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = 0xFF << (8 - remainingBits);
                if ((remoteBytes[fullBytes] & mask) != (trustedBytes[fullBytes] & mask)) {
                    return false;
                }
            }
            return true;
        } catch (UnknownHostException | NumberFormatException exception) {
            return false;
        }
    }
}
