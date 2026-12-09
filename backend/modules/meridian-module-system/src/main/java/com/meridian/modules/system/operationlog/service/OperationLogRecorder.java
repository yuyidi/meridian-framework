package com.meridian.modules.system.operationlog.service;

import com.meridian.modules.system.operationlog.dto.OperationLogRecord;
import com.meridian.modules.system.operationlog.entity.SysOperationLogEntity;
import com.meridian.modules.system.operationlog.mapper.SysOperationLogMapper;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OperationLogRecorder {
    private static final String DEGRADATION_MESSAGE =
            "Operation log persistence failed (module={}, action={}, traceId={})";

    private final SysOperationLogMapper operationLogMapper;
    private final Logger logger;

    @Autowired
    public OperationLogRecorder(SysOperationLogMapper operationLogMapper) {
        this(operationLogMapper, LoggerFactory.getLogger(OperationLogRecorder.class));
    }

    OperationLogRecorder(SysOperationLogMapper operationLogMapper, Logger logger) {
        this.operationLogMapper = operationLogMapper;
        this.logger = logger;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void record(OperationLogRecord record) {
        try {
            SysOperationLogEntity entity = new SysOperationLogEntity();
            entity.setTraceId(record.traceId());
            entity.setUserId(record.userId());
            entity.setUsername(record.username());
            entity.setModule(record.module());
            entity.setAction(record.action());
            entity.setMethod(record.method());
            entity.setPath(record.path());
            entity.setRequestParams(record.requestParams());
            entity.setResponseCode(record.responseCode());
            entity.setErrorMessage(record.errorMessage());
            entity.setCostMs(record.costMs());
            entity.setIp(record.ip());
            entity.setUserAgent(record.userAgent());
            entity.setOperationAt(LocalDateTime.now());
            operationLogMapper.insert(entity);
        } catch (RuntimeException exception) {
            logger.error(
                    DEGRADATION_MESSAGE,
                    record.module(),
                    record.action(),
                    record.traceId(),
                    exception
            );
        }
    }
}
