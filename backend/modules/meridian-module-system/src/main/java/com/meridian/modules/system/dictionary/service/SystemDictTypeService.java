package com.meridian.modules.system.dictionary.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.dictionary.dto.DictItemOptionResponse;
import com.meridian.modules.system.dictionary.dto.DictTypeCreateRequest;
import com.meridian.modules.system.dictionary.dto.DictTypePageRequest;
import com.meridian.modules.system.dictionary.dto.DictTypeResponse;
import com.meridian.modules.system.dictionary.dto.DictTypeUpdateRequest;
import com.meridian.modules.system.dictionary.entity.SysDictItemEntity;
import com.meridian.modules.system.dictionary.entity.SysDictTypeEntity;
import com.meridian.modules.system.dictionary.mapper.SysDictItemMapper;
import com.meridian.modules.system.dictionary.mapper.SysDictTypeMapper;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class SystemDictTypeService {
    private final SysDictTypeMapper dictTypeMapper;
    private final SysDictItemMapper dictItemMapper;
    private final TransactionTemplate transactionTemplate;

    public SystemDictTypeService(
            SysDictTypeMapper dictTypeMapper,
            SysDictItemMapper dictItemMapper,
            TransactionTemplate transactionTemplate
    ) {
        this.dictTypeMapper = dictTypeMapper;
        this.dictItemMapper = dictItemMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public PageResult<DictTypeResponse> pageDictTypes(DictTypePageRequest request) {
        requireValidStatus(request.status());
        Page<SysDictTypeEntity> page = new Page<>(
                request.normalizedPage(),
                request.normalizedSize()
        );
        IPage<SysDictTypeEntity> result = dictTypeMapper.selectDictTypes(
                page,
                normalizeKeyword(request.keyword()),
                request.status()
        );
        List<DictTypeResponse> responses = result.getRecords().stream()
                .map(this::toResponse)
                .toList();
        return PageResult.of(
                responses,
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    public List<DictItemOptionResponse> loadOptionsByCode(String code) {
        SysDictTypeEntity dictType = dictTypeMapper.selectActiveByCode(code);
        if (dictType == null || !Objects.equals(dictType.getStatus(), 1)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Dictionary type does not exist or is disabled: " + code
            );
        }
        return dictItemMapper.selectEnabledOptions(dictType.getId()).stream()
                .map(this::toOptionResponse)
                .toList();
    }

    public DictTypeResponse createDictType(DictTypeCreateRequest request) {
        if (dictTypeMapper.countDuplicateCode(request.code(), null) > 0) {
            throw duplicateCode(request.code());
        }
        Long currentUserId = currentUserId();

        LocalDateTime now = LocalDateTime.now();
        SysDictTypeEntity dictType = new SysDictTypeEntity();
        dictType.setCode(request.code());
        dictType.setName(request.name());
        dictType.setStatus(request.status());
        dictType.setRemark(request.remark());
        dictType.setCreatedBy(currentUserId);
        dictType.setCreatedAt(now);
        dictType.setUpdatedBy(currentUserId);
        dictType.setUpdatedAt(now);
        dictType.setDeleted(0);
        dictType.setDeleteToken(0L);

        try {
            transactionTemplate.executeWithoutResult(status -> dictTypeMapper.insert(dictType));
        } catch (DuplicateKeyException exception) {
            throw duplicateCode(request.code());
        }
        return toResponse(dictType);
    }

    public DictTypeResponse updateDictType(Long id, DictTypeUpdateRequest request) {
        Long currentUserId = currentUserId();
        SysDictTypeEntity dictType = requireExistingDictType(id);
        if (dictTypeMapper.countDuplicateCode(request.code(), id) > 0) {
            throw duplicateCode(request.code());
        }

        dictType.setCode(request.code());
        dictType.setName(request.name());
        dictType.setStatus(request.status());
        dictType.setRemark(request.remark());
        dictType.setUpdatedBy(currentUserId);
        dictType.setUpdatedAt(LocalDateTime.now());
        int updatedTypes;
        try {
            updatedTypes = dictTypeMapper.updateById(dictType);
        } catch (DuplicateKeyException exception) {
            throw duplicateCode(request.code());
        }
        if (updatedTypes == 0) {
            throw notFound(id);
        }
        return toResponse(dictType);
    }

    public void deleteDictType(Long id) {
        Long currentUserId = currentUserId();
        LocalDateTime deletedAt = LocalDateTime.now();
        transactionTemplate.executeWithoutResult(status -> {
            SysDictTypeEntity dictType = dictTypeMapper.selectByIdForUpdate(id);
            if (dictType == null) {
                throw notFound(id);
            }
            dictTypeMapper.logicalDeleteItemsByTypeId(id, currentUserId, deletedAt);
            int deletedTypes = dictTypeMapper.logicalDeleteById(id, currentUserId, deletedAt);
            if (deletedTypes == 0) {
                throw notFound(id);
            }
        });
    }

    private DictItemOptionResponse toOptionResponse(SysDictItemEntity dictItem) {
        return new DictItemOptionResponse(
                String.valueOf(dictItem.getId()),
                dictItem.getLabel(),
                dictItem.getValue(),
                dictItem.getSort()
        );
    }

    private DictTypeResponse toResponse(SysDictTypeEntity dictType) {
        return new DictTypeResponse(
                String.valueOf(dictType.getId()),
                dictType.getCode(),
                dictType.getName(),
                dictType.getStatus(),
                dictType.getRemark(),
                dictType.getItemCount() == null ? 0L : dictType.getItemCount(),
                dictType.getCreatedAt()
        );
    }

    private SysDictTypeEntity requireExistingDictType(Long id) {
        SysDictTypeEntity dictType = dictTypeMapper.selectById(id);
        if (dictType == null || !Objects.equals(dictType.getDeleted(), 0)) {
            throw notFound(id);
        }
        return dictType;
    }

    private void requireValidStatus(Integer status) {
        if (status != null && (status < 0 || status > 1)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Dictionary type status must be 0 or 1"
            );
        }
    }

    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        return keyword.trim();
    }

    private Long currentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof MeridianAuthenticationToken token)
                || !authentication.isAuthenticated()) {
            throw new BusinessException(
                    StandardErrorCode.AUTH_UNAUTHORIZED,
                    "Authentication required",
                    401
            );
        }
        return token.getPrincipal().userId();
    }

    private BusinessException duplicateCode(String code) {
        return new BusinessException(
                StandardErrorCode.COMMON_VALIDATION_ERROR,
                "Dictionary code already exists: " + code
        );
    }

    private BusinessException notFound(Long id) {
        return new BusinessException(
                StandardErrorCode.COMMON_NOT_FOUND,
                "Dictionary type does not exist: " + id,
                404
        );
    }
}
