package com.meridian.modules.system.configuration.service;

import com.meridian.modules.system.configuration.dto.ConfigResponse;
import com.meridian.modules.system.configuration.dto.ConfigUpdateItemRequest;
import com.meridian.modules.system.configuration.dto.ConfigUpdateRequest;
import com.meridian.modules.system.configuration.entity.SysConfigEntity;
import com.meridian.modules.system.configuration.mapper.SysConfigMapper;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemConfigService {
    private static final Set<String> ALLOWED_CONFIG_KEYS = Set.of(
            "site.name",
            "system.default-home"
    );
    private static final Set<String> SECURITY_CRITICAL_CONFIG_KEYS = Set.of(
            "token.access-token-ttl-seconds",
            "token.refresh-token-ttl-seconds",
            "security.password.min-length",
            "security.password.require-digit",
            "security.password.require-letter"
    );

    private final SysConfigMapper configMapper;
    private final TransactionTemplate transactionTemplate;

    public SystemConfigService(SysConfigMapper configMapper, TransactionTemplate transactionTemplate) {
        this.configMapper = configMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public List<ConfigResponse> listConfigs() {
        return configMapper.selectAll().stream()
                .map(this::toConfigResponse)
                .toList();
    }

    public void updateConfigs(ConfigUpdateRequest request) {
        List<ConfigUpdateItemRequest> items = requireItems(request);
        Long currentUserId = currentUserId();
        LinkedHashSet<String> requestedKeys = requireUniqueSupportedKeys(items);
        Map<String, SysConfigEntity> existingConfigs = requireExistingConfigs(requestedKeys);

        transactionTemplate.executeWithoutResult(status -> {
            for (ConfigUpdateItemRequest item : items) {
                SysConfigEntity config = existingConfigs.get(item.configKey());
                config.setConfigValue(item.configValue());
                config.setUpdatedBy(currentUserId);
                config.setUpdatedAt(LocalDateTime.now());
                if (configMapper.updateById(config) != 1) {
                    throw new BusinessException(
                            StandardErrorCode.COMMON_SYSTEM_ERROR,
                            "System configuration was not updated: " + item.configKey()
                    );
                }
            }
        });
    }

    private List<ConfigUpdateItemRequest> requireItems(ConfigUpdateRequest request) {
        if (request == null || request.configs() == null || request.configs().isEmpty()) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "At least one configuration item is required"
            );
        }
        return request.configs();
    }

    private LinkedHashSet<String> requireUniqueSupportedKeys(List<ConfigUpdateItemRequest> items) {
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        for (ConfigUpdateItemRequest item : items) {
            String configKey = item.configKey();
            if (!keys.add(configKey)) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "Duplicate system configuration key: " + configKey
                );
            }
            if (SECURITY_CRITICAL_CONFIG_KEYS.contains(configKey)) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "security-critical system configuration key is not editable: " + configKey
                );
            }
            if (!ALLOWED_CONFIG_KEYS.contains(configKey)) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "Unsupported system configuration key: " + configKey
                );
            }
        }
        return keys;
    }

    private Map<String, SysConfigEntity> requireExistingConfigs(LinkedHashSet<String> requestedKeys) {
        List<SysConfigEntity> configs = configMapper.selectByConfigKeys(List.copyOf(requestedKeys));
        Map<String, SysConfigEntity> configsByKey = new LinkedHashMap<>();
        configs.forEach(config -> configsByKey.put(config.getConfigKey(), config));

        for (String configKey : requestedKeys) {
            if (!configsByKey.containsKey(configKey)) {
                throw new BusinessException(
                        StandardErrorCode.COMMON_VALIDATION_ERROR,
                        "System configuration does not exist: " + configKey
                );
            }
        }
        return configsByKey;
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

    private ConfigResponse toConfigResponse(SysConfigEntity config) {
        return new ConfigResponse(
                config.getId() == null ? null : config.getId().toString(),
                config.getConfigKey(),
                config.getConfigName(),
                config.getConfigValue(),
                config.getValueType(),
                config.getDescription()
        );
    }
}
