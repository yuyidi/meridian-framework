package com.meridian.modules.system.operationlog.service;
import com.meridian.modules.system.datascope.service.DataScopeResolver;

import com.meridian.modules.system.operationlog.dto.OperationLogPageRequest;
import com.meridian.modules.system.operationlog.dto.OperationLogResponse;
import com.meridian.modules.system.operationlog.entity.SysOperationLogEntity;
import com.meridian.modules.system.operationlog.mapper.SysOperationLogMapper;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class SystemOperationLogService {
    private final SysOperationLogMapper operationLogMapper;
    private final DataScopeResolver dataScopeResolver;

    public SystemOperationLogService(
            SysOperationLogMapper operationLogMapper,
            DataScopeResolver dataScopeResolver
    ) {
        this.operationLogMapper = operationLogMapper;
        this.dataScopeResolver = dataScopeResolver;
    }

    public PageResult<OperationLogResponse> pageOperationLogs(OperationLogPageRequest request) {
        OperationLogPageRequest effectiveRequest = request == null
                ? new OperationLogPageRequest(null, null, null, null, null, null, null, null)
                : request;
        String keyword = normalizeKeyword(effectiveRequest.keyword());
        String module = normalizeKeyword(effectiveRequest.module());
        String action = normalizeKeyword(effectiveRequest.action());
        String traceId = normalizeKeyword(effectiveRequest.traceId());
        requireValidDateRange(effectiveRequest.startTime(), effectiveRequest.endTime());

        long page = Math.min(effectiveRequest.normalizedPage(), Integer.MAX_VALUE);
        long size = effectiveRequest.normalizedSize();
        long offset = (page - 1) * size;
        DataScopeContext scope = currentDataScope();
        long total = operationLogMapper.countOperationLogs(
                keyword,
                module,
                action,
                traceId,
                effectiveRequest.startTime(),
                effectiveRequest.endTime(),
                scope
        );
        List<SysOperationLogEntity> logs = operationLogMapper.selectOperationLogs(
                keyword,
                module,
                action,
                traceId,
                effectiveRequest.startTime(),
                effectiveRequest.endTime(),
                scope,
                size,
                offset
        );
        List<OperationLogResponse> responses = logs.stream()
                .map(this::toOperationLogResponse)
                .toList();
        return PageResult.of(responses, total, (int) page, (int) size);
    }

    private String normalizeKeyword(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private void requireValidDateRange(LocalDateTime startTime, LocalDateTime endTime) {
        if (startTime != null && endTime != null && startTime.isAfter(endTime)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "startTime must not be later than endTime"
            );
        }
    }

    private OperationLogResponse toOperationLogResponse(SysOperationLogEntity operationLog) {
        return new OperationLogResponse(
                stringValue(operationLog.getId()),
                operationLog.getTraceId(),
                stringValue(operationLog.getUserId()),
                operationLog.getUsername(),
                operationLog.getModule(),
                operationLog.getAction(),
                operationLog.getMethod(),
                operationLog.getPath(),
                operationLog.getRequestParams(),
                operationLog.getResponseCode(),
                operationLog.getErrorMessage(),
                operationLog.getCostMs(),
                operationLog.getIp(),
                operationLog.getUserAgent(),
                operationLog.getOperationAt() == null
                        ? null
                        : operationLog.getOperationAt().toString()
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
