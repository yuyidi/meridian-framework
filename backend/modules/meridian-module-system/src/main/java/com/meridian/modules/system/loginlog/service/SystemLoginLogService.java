package com.meridian.modules.system.loginlog.service;
import com.meridian.modules.system.datascope.service.DataScopeResolver;

import com.meridian.modules.system.loginlog.dto.LoginLogPageRequest;
import com.meridian.modules.system.loginlog.dto.LoginLogResponse;
import com.meridian.modules.system.loginlog.entity.SysLoginLogEntity;
import com.meridian.modules.system.loginlog.mapper.SysLoginLogMapper;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SystemLoginLogService {
    private static final Set<String> ALLOWED_LOGIN_RESULTS = Set.of("SUCCESS", "FAILED");

    private final SysLoginLogMapper loginLogMapper;
    private final DataScopeResolver dataScopeResolver;

    public SystemLoginLogService(
            SysLoginLogMapper loginLogMapper,
            DataScopeResolver dataScopeResolver
    ) {
        this.loginLogMapper = loginLogMapper;
        this.dataScopeResolver = dataScopeResolver;
    }

    public PageResult<LoginLogResponse> pageLoginLogs(LoginLogPageRequest request) {
        LoginLogPageRequest effectiveRequest = request == null
                ? new LoginLogPageRequest(null, null, null, null, null, null)
                : request;
        String keyword = normalizeKeyword(effectiveRequest.keyword());
        String loginResult = effectiveRequest.result();
        requireValidResult(loginResult);
        requireValidDateRange(effectiveRequest.startTime(), effectiveRequest.endTime());

        long page = Math.min(effectiveRequest.normalizedPage(), Integer.MAX_VALUE);
        long size = effectiveRequest.normalizedSize();
        long offset = (page - 1) * size;
        DataScopeContext scope = currentDataScope();
        long total = loginLogMapper.countLoginLogs(
                keyword,
                loginResult,
                effectiveRequest.startTime(),
                effectiveRequest.endTime(),
                scope
        );
        List<SysLoginLogEntity> logs = loginLogMapper.selectLoginLogs(
                keyword,
                loginResult,
                effectiveRequest.startTime(),
                effectiveRequest.endTime(),
                scope,
                size,
                offset
        );
        List<LoginLogResponse> responses = logs.stream()
                .map(this::toLoginLogResponse)
                .toList();
        return PageResult.of(responses, total, (int) page, (int) size);
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return keyword.trim();
    }

    private void requireValidResult(String loginResult) {
        if (loginResult != null && !ALLOWED_LOGIN_RESULTS.contains(loginResult)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "result must be SUCCESS or FAILED"
            );
        }
    }

    private void requireValidDateRange(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime != null && endTime != null && startTime.isAfter(endTime)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "startTime must not be later than endTime"
            );
        }
    }

    private LoginLogResponse toLoginLogResponse(SysLoginLogEntity loginLog) {
        return new LoginLogResponse(
                stringValue(loginLog.getId()),
                loginLog.getUsername(),
                stringValue(loginLog.getUserId()),
                loginLog.getLoginResult(),
                loginLog.getFailureReason(),
                loginLog.getIp(),
                loginLog.getUserAgent(),
                loginLog.getLoginAt() == null ? null : loginLog.getLoginAt().toString()
        );
    }

    private String stringValue(Long value) {
        return value == null ? null : value.toString();
    }

    private DataScopeContext currentDataScope() {
        return dataScopeResolver.resolve(currentUserId());
    }

    private Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof MeridianAuthenticationToken token) || !authentication.isAuthenticated()) {
            throw new BusinessException(
                    StandardErrorCode.AUTH_UNAUTHORIZED,
                    "Authentication required",
                    401
            );
        }
        return token.getPrincipal().userId();
    }
}
