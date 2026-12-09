package com.meridian.modules.system.dictionary.web;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.dictionary.dto.DictItemCreateRequest;
import com.meridian.modules.system.dictionary.dto.DictItemPageRequest;
import com.meridian.modules.system.dictionary.dto.DictItemResponse;
import com.meridian.modules.system.dictionary.dto.DictItemUpdateRequest;
import com.meridian.modules.system.dictionary.service.SystemDictItemService;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/system")
public class DictItemController {
    private final SystemDictItemService dictItemService;

    public DictItemController(SystemDictItemService dictItemService) {
        this.dictItemService = dictItemService;
    }

    @GetMapping("/dicts/{typeId}/items")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict-item:list')")
    public Result<PageResult<DictItemResponse>> page(
            @PathVariable String typeId,
            DictItemPageRequest request
    ) {
        return Result.success(dictItemService.pageDictItems(parseTypeId(typeId), request));
    }

    @PostMapping("/dicts/{typeId}/items")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict-item:create')")
    @OperationLog(module = "字典管理", action = "创建字典项")
    public Result<DictItemResponse> create(
            @PathVariable String typeId,
            @Valid @RequestBody DictItemCreateRequest request
    ) {
        return Result.success(dictItemService.createDictItem(parseTypeId(typeId), request));
    }

    @PutMapping("/dicts/{typeId}/items/{itemId}")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict-item:update')")
    @OperationLog(module = "字典管理", action = "更新字典项")
    public Result<DictItemResponse> update(
            @PathVariable String typeId,
            @PathVariable String itemId,
            @Valid @RequestBody DictItemUpdateRequest request
    ) {
        return Result.success(dictItemService.updateDictItem(
                parseTypeId(typeId),
                parseItemId(itemId),
                request
        ));
    }

    @DeleteMapping("/dicts/{typeId}/items/{itemId}")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict-item:delete')")
    @OperationLog(module = "字典管理", action = "删除字典项")
    public Result<Void> delete(
            @PathVariable String typeId,
            @PathVariable String itemId
    ) {
        dictItemService.deleteDictItem(parseTypeId(typeId), parseItemId(itemId));
        return Result.success();
    }

    private Long parseTypeId(String typeId) {
        try {
            return Long.valueOf(typeId);
        } catch (NumberFormatException exception) {
            throw invalidTypeId(typeId);
        }
    }

    private Long parseItemId(String itemId) {
        try {
            return Long.valueOf(itemId);
        } catch (NumberFormatException exception) {
            throw invalidItemId(itemId);
        }
    }

    private BusinessException invalidTypeId(String typeId) {
        return new BusinessException(
                StandardErrorCode.COMMON_VALIDATION_ERROR,
                "Dictionary type ID must be a valid numeric string: " + typeId
        );
    }

    private BusinessException invalidItemId(String itemId) {
        return new BusinessException(
                StandardErrorCode.COMMON_VALIDATION_ERROR,
                "Dictionary item ID must be a valid numeric string: " + itemId
        );
    }
}
