package com.meridian.modules.system.dictionary.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.dictionary.dto.DictItemCreateRequest;
import com.meridian.modules.system.dictionary.dto.DictItemPageRequest;
import com.meridian.modules.system.dictionary.dto.DictItemResponse;
import com.meridian.modules.system.dictionary.dto.DictItemUpdateRequest;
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
public class SystemDictItemService {
    private final SysDictTypeMapper dictTypeMapper;
    private final SysDictItemMapper dictItemMapper;
    private final TransactionTemplate transactionTemplate;

    public SystemDictItemService(
            SysDictTypeMapper dictTypeMapper,
            SysDictItemMapper dictItemMapper,
            TransactionTemplate transactionTemplate
    ) {
        this.dictTypeMapper = dictTypeMapper;
        this.dictItemMapper = dictItemMapper;
        this.transactionTemplate = transactionTemplate;
    }

    public PageResult<DictItemResponse> pageDictItems(
            Long typeId,
            DictItemPageRequest request
    ) {
        requireExistingDictType(typeId);
        requireValidStatus(request.status());
        Page<SysDictItemEntity> page = new Page<>(
                request.normalizedPage(),
                request.normalizedSize()
        );
        IPage<SysDictItemEntity> result = dictItemMapper.selectDictItems(
                page,
                typeId,
                normalizeKeyword(request.keyword()),
                request.status()
        );
        List<DictItemResponse> responses = result.getRecords().stream()
                .map(this::toResponse)
                .toList();
        return PageResult.of(
                responses,
                result.getTotal(),
                (int) result.getCurrent(),
                (int) result.getSize()
        );
    }

    public DictItemResponse createDictItem(Long typeId, DictItemCreateRequest request) {
        Long currentUserId = currentUserId();

        return transactionTemplate.execute(status -> {
            requireActiveDictType(typeId);
            if (dictItemMapper.countDuplicateValue(typeId, request.value(), null) > 0) {
                throw duplicateValue(request.value());
            }

            LocalDateTime now = LocalDateTime.now();
            SysDictItemEntity dictItem = new SysDictItemEntity();
            dictItem.setTypeId(typeId);
            dictItem.setLabel(request.label());
            dictItem.setValue(request.value());
            dictItem.setSort(request.sort());
            dictItem.setStatus(request.status());
            dictItem.setRemark(request.remark());
            dictItem.setCreatedBy(currentUserId);
            dictItem.setCreatedAt(now);
            dictItem.setUpdatedBy(currentUserId);
            dictItem.setUpdatedAt(now);
            dictItem.setDeleted(0);
            dictItem.setDeleteToken(0L);

            try {
                dictItemMapper.insert(dictItem);
            } catch (DuplicateKeyException exception) {
                throw duplicateValue(request.value());
            }
            return toResponse(dictItem);
        });
    }

    public DictItemResponse updateDictItem(
            Long typeId,
            Long itemId,
            DictItemUpdateRequest request
    ) {
        Long currentUserId = currentUserId();

        return transactionTemplate.execute(status -> {
            requireActiveDictType(typeId);
            SysDictItemEntity dictItem = requireExistingDictItem(typeId, itemId);
            if (dictItemMapper.countDuplicateValue(typeId, request.value(), itemId) > 0) {
                throw duplicateValue(request.value());
            }

            dictItem.setLabel(request.label());
            dictItem.setValue(request.value());
            dictItem.setSort(request.sort());
            dictItem.setStatus(request.status());
            dictItem.setRemark(request.remark());
            dictItem.setUpdatedBy(currentUserId);
            dictItem.setUpdatedAt(LocalDateTime.now());
            int updatedItems;
            try {
                updatedItems = dictItemMapper.updateById(dictItem);
            } catch (DuplicateKeyException exception) {
                throw duplicateValue(request.value());
            }
            if (updatedItems == 0) {
                throw itemNotFound(itemId);
            }
            return toResponse(dictItem);
        });
    }

    public void deleteDictItem(Long typeId, Long itemId) {
        requireExistingDictType(typeId);
        requireExistingDictItem(typeId, itemId);
        Long currentUserId = currentUserId();
        int deletedItems = dictItemMapper.logicalDeleteById(
                itemId,
                typeId,
                currentUserId,
                LocalDateTime.now()
        );
        if (deletedItems == 0) {
            throw itemNotFound(itemId);
        }
    }


    private DictItemResponse toResponse(SysDictItemEntity dictItem) {
        return new DictItemResponse(
                String.valueOf(dictItem.getId()),
                String.valueOf(dictItem.getTypeId()),
                dictItem.getLabel(),
                dictItem.getValue(),
                dictItem.getSort(),
                dictItem.getStatus(),
                dictItem.getRemark()
        );
    }

    private SysDictTypeEntity requireExistingDictType(Long typeId) {
        SysDictTypeEntity dictType = dictTypeMapper.selectById(typeId);
        if (dictType == null || !Objects.equals(dictType.getDeleted(), 0)) {
            throw typeNotFound(typeId);
        }
        return dictType;
    }

    private SysDictTypeEntity requireActiveDictType(Long typeId) {
        SysDictTypeEntity dictType = dictTypeMapper.selectByIdForUpdate(typeId);
        if (dictType == null) {
            throw typeNotFound(typeId);
        }
        if (!Objects.equals(dictType.getStatus(), 1)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Dictionary type is disabled: " + typeId
            );
        }
        return dictType;
    }

    private SysDictItemEntity requireExistingDictItem(Long typeId, Long itemId) {
        SysDictItemEntity dictItem = dictItemMapper.selectById(itemId);
        if (dictItem == null
                || !Objects.equals(dictItem.getDeleted(), 0)
                || !Objects.equals(dictItem.getTypeId(), typeId)) {
            throw itemNotFound(itemId);
        }
        return dictItem;
    }

    private void requireValidStatus(Integer status) {
        if (status != null && (status < 0 || status > 1)) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Dictionary item status must be 0 or 1"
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

    private BusinessException duplicateValue(String value) {
        return new BusinessException(
                StandardErrorCode.COMMON_VALIDATION_ERROR,
                "Dictionary item value already exists: " + value
        );
    }

    private BusinessException typeNotFound(Long typeId) {
        return new BusinessException(
                StandardErrorCode.COMMON_NOT_FOUND,
                "Dictionary type does not exist: " + typeId,
                404
        );
    }

    private BusinessException itemNotFound(Long itemId) {
        return new BusinessException(
                StandardErrorCode.COMMON_NOT_FOUND,
                "Dictionary item does not exist: " + itemId,
                404
        );
    }
}
