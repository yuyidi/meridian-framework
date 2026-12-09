package com.meridian.modules.system.operationlog.aspect;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.operationlog.dto.OperationLogRecord;
import com.meridian.modules.system.operationlog.service.OperationLogRecorder;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.validation.BindingResult;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Aspect
@Component
public class OperationLogAspect {
    private static final String MASK = "******";
    private static final String UNKNOWN = "UNKNOWN";
    private static final String EMPTY_PARAMETERS = "{}";
    private static final String SERIALIZATION_FAILURE = "{\"serializationError\":true}";
    private static final int MAX_REQUEST_PARAMS_BYTES = 60_000;
    private static final int MAX_ERROR_MESSAGE = 1_000;
    private static final int MAX_TRACE_ID = 64;
    private static final int MAX_PATH = 512;
    private static final int MAX_IP = 64;
    private static final int MAX_USER_AGENT = 512;
    private static final Set<String> SENSITIVE_FIELDS = Set.of(
            "password",
            "currentpassword",
            "newpassword",
            "token",
            "accesstoken",
            "refreshtoken",
            "authorization",
            "cookie",
            "set-cookie"
    );

    private final OperationLogRecorder operationLogRecorder;
    private final ObjectMapper objectMapper;
    private final Logger logger;

    @Autowired
    public OperationLogAspect(OperationLogRecorder operationLogRecorder, ObjectMapper objectMapper) {
        this(operationLogRecorder, objectMapper, LoggerFactory.getLogger(OperationLogAspect.class));
    }

    OperationLogAspect(
            OperationLogRecorder operationLogRecorder,
            ObjectMapper objectMapper,
            Logger logger
    ) {
        this.operationLogRecorder = operationLogRecorder;
        this.objectMapper = objectMapper;
        this.logger = logger;
    }

    @Around("@annotation(operationLog)")
    public Object aroundAnnotatedOperation(
            ProceedingJoinPoint joinPoint,
            OperationLog operationLog
    ) throws Throwable {
        long startNanos = System.nanoTime();
        String responseCode = "0";
        String errorMessage = null;
        try {
            Object result = joinPoint.proceed();
            record(joinPoint, operationLog, responseCode, errorMessage, elapsedMillis(startNanos));
            return result;
        } catch (BusinessException exception) {
            responseCode = exception.getErrorCode().getCode();
            errorMessage = exception.getMessage();
            record(joinPoint, operationLog, responseCode, errorMessage, elapsedMillis(startNanos));
            throw exception;
        } catch (Throwable throwable) {
            responseCode = StandardErrorCode.COMMON_SYSTEM_ERROR.getCode();
            errorMessage = throwable.getMessage() == null
                    ? throwable.getClass().getSimpleName()
                    : throwable.getMessage();
            record(joinPoint, operationLog, responseCode, errorMessage, elapsedMillis(startNanos));
            throw throwable;
        }
    }

    private void record(
            ProceedingJoinPoint joinPoint,
            OperationLog operationLog,
            String responseCode,
            String errorMessage,
            long costMs
    ) {
        try {
            CurrentOperationContext context = currentOperationContext();
            operationLogRecorder.record(new OperationLogRecord(
                    truncate(context.traceId(), MAX_TRACE_ID),
                    context.userId(),
                    context.username(),
                    operationLog.module(),
                    operationLog.action(),
                    context.method(),
                    truncate(context.path(), MAX_PATH),
                    truncateUtf8(sanitizeRequestParameters(joinPoint), MAX_REQUEST_PARAMS_BYTES),
                    responseCode,
                    truncate(errorMessage, MAX_ERROR_MESSAGE),
                    costMs,
                    truncate(context.ip(), MAX_IP),
                    truncate(context.userAgent(), MAX_USER_AGENT)
            ));
        } catch (RuntimeException exception) {
            logger.error(
                    "Operation log recording failed (module={}, action={})",
                    operationLog.module(),
                    operationLog.action(),
                    exception
            );
        }
    }

    private CurrentOperationContext currentOperationContext() {
        ServletRequestAttributes attributes =
                RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes servletAttributes
                        ? servletAttributes
                        : null;
        jakarta.servlet.http.HttpServletRequest request = attributes == null
                ? null
                : attributes.getRequest();
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        MeridianAuthenticationToken meridianToken =
                authentication instanceof MeridianAuthenticationToken token
                        ? token
                        : null;
        return new CurrentOperationContext(
                request == null ? null : stringAttribute(request.getAttribute("traceId")),
                meridianToken == null ? null : meridianToken.getPrincipal().userId(),
                meridianToken == null ? null : meridianToken.getPrincipal().username(),
                request == null ? UNKNOWN : request.getMethod(),
                request == null ? UNKNOWN : request.getRequestURI(),
                request == null ? null : request.getRemoteAddr(),
                request == null ? null : request.getHeader("User-Agent")
        );
    }

    private String stringAttribute(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String sanitizeRequestParameters(ProceedingJoinPoint joinPoint) {
        Object[] arguments = joinPoint.getArgs();
        Object payload;
        if (arguments.length == 0) {
            payload = Map.of();
        } else if (arguments.length == 1) {
            payload = isSerializableArgument(arguments[0]) ? arguments[0] : Map.of();
        } else {
            Map<String, Object> values = new LinkedHashMap<>();
            for (int index = 0; index < arguments.length; index++) {
                if (isSerializableArgument(arguments[index])) {
                    values.put("arg" + index, arguments[index]);
                }
            }
            payload = values;
        }

        try {
            JsonNode parameters = objectMapper.valueToTree(payload);
            sanitize(parameters);
            String serialized = objectMapper.writeValueAsString(parameters);
            return serialized == null || serialized.isBlank() ? EMPTY_PARAMETERS : serialized;
        } catch (RuntimeException exception) {
            return SERIALIZATION_FAILURE;
        }
    }

    private boolean isSerializableArgument(Object argument) {
        return !(argument instanceof ServletRequest)
                && !(argument instanceof ServletResponse)
                && !(argument instanceof BindingResult)
                && !(argument instanceof MultipartFile)
                && !(argument instanceof Principal);
    }

    private void sanitize(JsonNode node) {
        if (node instanceof ObjectNode objectNode) {
            objectNode.propertyNames().forEach(name -> {
                if (isSensitive(name)) {
                    objectNode.put(name, MASK);
                } else {
                    sanitize(objectNode.get(name));
                }
            });
        } else if (node instanceof ArrayNode arrayNode) {
            for (JsonNode item : arrayNode) {
                sanitize(item);
            }
        }
    }

    private boolean isSensitive(String name) {
        return SENSITIVE_FIELDS.contains(name.toLowerCase(Locale.ROOT));
    }

    private long elapsedMillis(long startNanos) {
        return Math.max(0L, (System.nanoTime() - startNanos) / 1_000_000L);
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }

    private String truncateUtf8(String value, int maxBytes) {
        if (value == null || value.getBytes(StandardCharsets.UTF_8).length <= maxBytes) {
            return value;
        }
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        int limit = maxBytes;
        while (limit > 0 && (bytes[limit] & 0xC0) == 0x80) {
            limit--;
        }
        return new String(bytes, 0, limit, StandardCharsets.UTF_8);
    }

    private record CurrentOperationContext(
            String traceId,
            Long userId,
            String username,
            String method,
            String path,
            String ip,
            String userAgent
    ) {
    }
}
