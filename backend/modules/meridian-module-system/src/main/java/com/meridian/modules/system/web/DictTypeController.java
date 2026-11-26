package com.meridian.modules.system.web;

import com.meridian.modules.system.annotation.OperationLog;
import com.meridian.modules.system.dto.DictTypeCreateRequest;
import com.meridian.modules.system.dto.DictTypePageRequest;
import com.meridian.modules.system.dto.DictTypeResponse;
import com.meridian.modules.system.dto.DictTypeUpdateRequest;
import com.meridian.modules.system.service.SystemDictTypeService;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import com.meridian.platform.security.permission.RequirePermission;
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
public class DictTypeController {
    private final SystemDictTypeService dictTypeService;

    public DictTypeController(SystemDictTypeService dictTypeService) {
        this.dictTypeService = dictTypeService;
    }

    @GetMapping("/dicts")
    @RequirePermission("system:dict:list")
    public Result<PageResult<DictTypeResponse>> page(DictTypePageRequest request) {
        return Result.success(dictTypeService.pageDictTypes(request));
    }

    @PostMapping("/dicts")
    @RequirePermission("system:dict:create")
    @OperationLog(module = "字典管理", action = "创建字典")
    public Result<DictTypeResponse> create(@Valid @RequestBody DictTypeCreateRequest request) {
        return Result.success(dictTypeService.createDictType(request));
    }

    @PutMapping("/dicts/{id}")
    @RequirePermission("system:dict:update")
    @OperationLog(module = "字典管理", action = "更新字典")
    public Result<DictTypeResponse> update(
            @PathVariable Long id,
            @Valid @RequestBody DictTypeUpdateRequest request
    ) {
        return Result.success(dictTypeService.updateDictType(id, request));
    }

    @DeleteMapping("/dicts/{id}")
    @RequirePermission("system:dict:delete")
    @OperationLog(module = "字典管理", action = "删除字典")
    public Result<Void> delete(@PathVariable Long id) {
        dictTypeService.deleteDictType(id);
        return Result.success();
    }
}
