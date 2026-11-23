package com.meridian.modules.auth.service;

import com.meridian.modules.auth.entity.LoginLogEntity;
import com.meridian.modules.auth.mapper.LoginLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
public class LoginLogWriter {
    private static final String DEGRADATION_MESSAGE =
            "Login audit log persistence failed (loginResult={}, failureReason={})";

    private final LoginLogMapper loginLogMapper;
    private final Clock clock;
    private final Logger logger;

    @Autowired
    public LoginLogWriter(LoginLogMapper loginLogMapper, Clock clock) {
        this(loginLogMapper, clock, LoggerFactory.getLogger(LoginLogWriter.class));
    }

    LoginLogWriter(LoginLogMapper loginLogMapper, Clock clock, Logger logger) {
        this.loginLogMapper = loginLogMapper;
        this.clock = clock;
        this.logger = logger;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccess(String username, Long userId, String ip, String userAgent) {
        writeLog(username, userId, "SUCCESS", null, ip, userAgent);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(String username, String failureReason, String ip, String userAgent) {
        writeLog(username, null, "FAILED", failureReason, ip, userAgent);
    }

    private void writeLog(
            String username,
            Long userId,
            String loginResult,
            String failureReason,
            String ip,
            String userAgent
    ) {
        try {
            LoginLogEntity log = new LoginLogEntity();
            log.setUsername(username);
            log.setUserId(userId);
            log.setLoginResult(loginResult);
            log.setFailureReason(failureReason);
            log.setIp(ip);
            log.setUserAgent(userAgent);
            log.setLoginAt(LocalDateTime.now(clock));
            loginLogMapper.insert(log);
        } catch (RuntimeException exception) {
            logger.error(DEGRADATION_MESSAGE, loginResult, failureReason, exception);
        }
    }
}
