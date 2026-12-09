package com.meridian.modules.system.dictionary.web;

import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.dictionary.dto.DictItemOptionResponse;
import com.meridian.modules.system.dictionary.dto.DictTypeCreateRequest;
import com.meridian.modules.system.dictionary.dto.DictTypePageRequest;
import com.meridian.modules.system.dictionary.dto.DictTypeResponse;
import com.meridian.modules.system.dictionary.dto.DictTypeUpdateRequest;
import com.meridian.modules.system.dictionary.service.SystemDictTypeService;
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

import java.util.List;

@RestController
@RequestMapping("/api/system")
public class DictTypeController {
    private final SystemDictTypeService dictTypeService;

    public DictTypeController(SystemDictTypeService dictTypeService) {
        this.dictTypeService = dictTypeService;
    }

    @GetMapping("/dicts")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict:list')")
    public Result<PageResult<DictTypeResponse>> page(DictTypePageRequest request) {
        return Result.success(dictTypeService.pageDictTypes(request));
    }

    @GetMapping("/dicts/by-code/{code}/items")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict:list')")
    public Result<List<DictItemOptionResponse>> options(@PathVariable String code) {
        return Result.success(dictTypeService.loadOptionsByCode(code));
    }

    @PostMapping("/dicts")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict:create')")
    @OperationLog(module = "字典管理", action = "创建字典")
    public Result<DictTypeResponse> create(@Valid @RequestBody DictTypeCreateRequest request) {
        return Result.success(dictTypeService.createDictType(request));
    }

    @PutMapping("/dicts/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict:update')")
    @OperationLog(module = "字典管理", action = "更新字典")
    public Result<DictTypeResponse> update(
            @PathVariable String id,
            @Valid @RequestBody DictTypeUpdateRequest request
    ) {
        return Result.success(dictTypeService.updateDictType(parseId(id), request));
    }

    @DeleteMapping("/dicts/{id}")
    @PreAuthorize("hasAuthority('PERMISSION_system:dict:delete')")
    @OperationLog(module = "字典管理", action = "删除字典")
    public Result<Void> delete(@PathVariable String id) {
        dictTypeService.deleteDictType(parseId(id));
        return Result.success();
    }

    private Long parseId(String id) {
        try {
            return Long.valueOf(id);
        } catch (NumberFormatException exception) {
            throw new BusinessException(
                    StandardErrorCode.COMMON_VALIDATION_ERROR,
                    "Dictionary type ID must be a valid numeric string: " + id
            );
        }
    }
}
