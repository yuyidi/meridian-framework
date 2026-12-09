package com.meridian.modules.system.dictionary.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.dictionary.dto.DictTypeCreateRequest;
import com.meridian.modules.system.dictionary.dto.DictTypePageRequest;
import com.meridian.modules.system.dictionary.dto.DictTypeResponse;
import com.meridian.modules.system.dictionary.dto.DictItemOptionResponse;
import com.meridian.modules.system.dictionary.dto.DictTypeUpdateRequest;
import com.meridian.modules.system.dictionary.entity.SysDictItemEntity;
import com.meridian.modules.system.dictionary.entity.SysDictTypeEntity;
import com.meridian.modules.system.dictionary.mapper.SysDictItemMapper;
import com.meridian.modules.system.dictionary.mapper.SysDictTypeMapper;
import com.meridian.modules.system.dictionary.web.DictTypeController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Param;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNotNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SystemDictTypeServiceTest {
    private static final Long CURRENT_USER_ID = 50L;
    private static final Long TYPE_ID = 60L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 25, 10, 0);

    private SysDictTypeMapper dictTypeMapper;
    private SysDictItemMapper dictItemMapper;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private SystemDictTypeService service;

    @BeforeEach
    void setUp() {
        dictTypeMapper = Mockito.mock(SysDictTypeMapper.class);
        dictItemMapper = Mockito.mock(SysDictItemMapper.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        service = new SystemDictTypeService(dictTypeMapper, dictItemMapper, transactionTemplate);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void pageMapsIdsDatesAndItemCount() {
        SysDictTypeEntity entity = dictType(TYPE_ID, "gender", "Gender", 1);
        entity.setRemark("Global gender dictionary");
        entity.setItemCount(3L);
        Page<SysDictTypeEntity> mapperPage = page(List.of(entity), 11L, 3L, 2L);
        when(dictTypeMapper.selectDictTypes(any(), eq("gender"), eq(1))).thenReturn(mapperPage);

        PageResult<DictTypeResponse> result = service.pageDictTypes(
                new DictTypePageRequest("gender", 1, 3L, 2L));

        assertThat(result.getPage()).isEqualTo(3);
        assertThat(result.getSize()).isEqualTo(2);
        assertThat(result.getTotal()).isEqualTo(11);
        assertThat(result.getRecords()).singleElement().isEqualTo(new DictTypeResponse(
                "60",
                "gender",
                "Gender",
                1,
                "Global gender dictionary",
                3L,
                CREATED_AT
        ));
    }

    @Test
    void pageFiltersKeywordAgainstCodeOrNameAndOrdersByIdDescending() throws Exception {
        Page<SysDictTypeEntity> mapperPage = page(List.of(), 0L, 1L, 20L);
        when(dictTypeMapper.selectDictTypes(any(), eq("gender"), eq(null))).thenReturn(mapperPage);

        service.pageDictTypes(new DictTypePageRequest("  gender  ", null, 1L, 20L));

        verify(dictTypeMapper).selectDictTypes(
                argThat(page -> page.getCurrent() == 1 && page.getSize() == 20),
                eq("gender"),
                eq(null)
        );
        String sql = String.join(
                "\n",
                SysDictTypeMapper.class
                        .getMethod("selectDictTypes", Page.class, String.class, Integer.class)
                        .getAnnotation(org.apache.ibatis.annotations.Select.class)
                        .value()
        );
        assertThat(sql)
                .contains("t.deleted = 0")
                .contains("t.code LIKE")
                .contains("t.name LIKE")
                .contains("ORDER BY t.id DESC");
    }

    @Test
    void loadOptionsByCodeReturnsEnabledItemsFromEnabledDictionary() {
        when(dictTypeMapper.selectActiveByCode("gender")).thenReturn(
                dictType(TYPE_ID, "gender", "Gender", 1));
        when(dictItemMapper.selectEnabledOptions(TYPE_ID)).thenReturn(List.of(
                dictItem(1L, "男", "MALE", 1),
                dictItem(2L, "女", "FEMALE", 2)
        ));

        assertThat(service.loadOptionsByCode("gender")).containsExactly(
                new DictItemOptionResponse("1", "男", "MALE", 1),
                new DictItemOptionResponse("2", "女", "FEMALE", 2)
        );
        verify(dictTypeMapper).selectActiveByCode("gender");
        verify(dictItemMapper).selectEnabledOptions(TYPE_ID);
    }

    @Test
    void loadOptionsByCodeOrdersOptionsBySortThenId() throws Exception {
        when(dictTypeMapper.selectActiveByCode("gender")).thenReturn(
                dictType(TYPE_ID, "gender", "Gender", 1));
        when(dictItemMapper.selectEnabledOptions(TYPE_ID)).thenReturn(List.of(
                dictItem(1L, "First", "FIRST", 1),
                dictItem(2L, "Second", "SECOND", 1),
                dictItem(3L, "Later", "LATER", 2)
        ));

        assertThat(service.loadOptionsByCode("gender"))
                .extracting(DictItemOptionResponse::sort, DictItemOptionResponse::id)
                .containsExactly(
                        tuple(1, "1"),
                        tuple(1, "2"),
                        tuple(2, "3")
                );
    }

    @Test
    void loadOptionsByCodeExcludesDeletedAndDisabledItems() throws Exception {
        Method method = SysDictItemMapper.class.getMethod("selectEnabledOptions", Long.class);
        assertThat(method.getParameters()).hasSize(1);
        assertThat(method.getParameters()[0].getAnnotation(Param.class).value())
                .isEqualTo("typeId");
        String sql = String.join("\n", method.getAnnotation(
                org.apache.ibatis.annotations.Select.class).value());

        assertThat(sql)
                .contains("i.deleted = 0")
                .contains("i.type_id = #{typeId}")
                .contains("i.status = 1")
                .contains("ORDER BY i.sort ASC, i.id ASC");
    }

    @Test
    void loadOptionsByCodeRejectsUnknownDictionaryWithValidationError() {
        when(dictTypeMapper.selectActiveByCode("missing")).thenReturn(null);

        assertThatThrownBy(() -> service.loadOptionsByCode("missing"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode())
                            .isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                });

        verifyNoInteractions(dictItemMapper);
    }

    @Test
    void loadOptionsByCodeRejectsDisabledDictionaryWithValidationError() throws Exception {
        when(dictTypeMapper.selectActiveByCode("disabled")).thenReturn(null);

        assertThatThrownBy(() -> service.loadOptionsByCode("disabled"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002"));

        Method method = SysDictTypeMapper.class.getMethod("selectActiveByCode", String.class);
        assertThat(method.getParameters()[0].getAnnotation(Param.class).value())
                .isEqualTo("code");
        String sql = String.join("\n", method.getAnnotation(
                org.apache.ibatis.annotations.Select.class).value());
        assertThat(sql)
                .contains("deleted = 0")
                .contains("status = 1")
                .contains("code = #{code}");

        verifyNoInteractions(dictItemMapper);
    }

    @Test
    void controllerOptionsBindsByCodeRouteAndListPermission() throws Exception {
        when(dictTypeMapper.selectActiveByCode("gender")).thenReturn(
                dictType(TYPE_ID, "gender", "Gender", 1));
        when(dictItemMapper.selectEnabledOptions(TYPE_ID)).thenReturn(List.of(
                dictItem(1L, "男", "MALE", 1)
        ));
        DictTypeController controller = new DictTypeController(service);

        Result<List<DictItemOptionResponse>> result = controller.options("gender");

        assertThat(result.getCode()).isEqualTo(0);
        assertThat(result.getData()).containsExactly(
                new DictItemOptionResponse("1", "男", "MALE", 1));
        Method options = DictTypeController.class.getMethod("options", String.class);
        assertThat(options.getAnnotation(GetMapping.class).value())
                .containsExactly("/dicts/by-code/{code}/items");
        assertThat(options.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:dict:list')");
        assertThat(options.getAnnotation(OperationLog.class)).isNull();
        assertThat(options.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();
    }

    @Test
    void createStoresCodeNameStatusAndAuditFields() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.countDuplicateCode("gender", null)).thenReturn(0L);
        when(transactionManager.getTransaction(any())).thenReturn(Mockito.mock(TransactionStatus.class));
        doAnswer(invocation -> {
            SysDictTypeEntity saved = invocation.getArgument(0);
            saved.setId(99L);
            return 1;
        }).when(dictTypeMapper).insert(any(SysDictTypeEntity.class));

        DictTypeResponse response = service.createDictType(new DictTypeCreateRequest(
                "gender", "Gender", 1, "Global gender dictionary"));

        assertThat(response.id()).isEqualTo("99");
        assertThat(response.code()).isEqualTo("gender");
        assertThat(response.name()).isEqualTo("Gender");
        assertThat(response.status()).isEqualTo(1);
        assertThat(response.remark()).isEqualTo("Global gender dictionary");
        assertThat(response.itemCount()).isZero();
        assertThat(response.createdAt()).isNotNull();
        ArgumentCaptor<SysDictTypeEntity> captor = ArgumentCaptor.forClass(SysDictTypeEntity.class);
        verify(dictTypeMapper).insert(captor.capture());
        SysDictTypeEntity saved = captor.getValue();
        assertThat(saved.getCode()).isEqualTo("gender");
        assertThat(saved.getName()).isEqualTo("Gender");
        assertThat(saved.getStatus()).isEqualTo(1);
        assertThat(saved.getRemark()).isEqualTo("Global gender dictionary");
        assertThat(saved.getCreatedBy()).isEqualTo(CURRENT_USER_ID);
        assertThat(saved.getUpdatedBy()).isEqualTo(CURRENT_USER_ID);
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isNotNull();
        assertThat(saved.getDeleted()).isZero();
        assertThat(saved.getDeleteToken()).isZero();
    }

    @Test
    void updateChangesMutableFieldsAndAuditWithoutChangingIdentity() {
        currentUser(CURRENT_USER_ID);
        SysDictTypeEntity existing = dictType(TYPE_ID, "gender", "Gender", 1);
        existing.setCreatedBy(40L);
        existing.setCreatedAt(CREATED_AT);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(existing);
        when(dictTypeMapper.countDuplicateCode("locale", TYPE_ID)).thenReturn(0L);
        when(dictTypeMapper.updateById(any(SysDictTypeEntity.class))).thenReturn(1);

        DictTypeResponse response = service.updateDictType(TYPE_ID, new DictTypeUpdateRequest(
                "locale", "Locale", 0, "Updated dictionary"));

        assertThat(response).isEqualTo(new DictTypeResponse(
                "60",
                "locale",
                "Locale",
                0,
                "Updated dictionary",
                0L,
                CREATED_AT
        ));
        ArgumentCaptor<SysDictTypeEntity> captor = ArgumentCaptor.forClass(SysDictTypeEntity.class);
        verify(dictTypeMapper).updateById(captor.capture());
        SysDictTypeEntity updated = captor.getValue();
        assertThat(updated.getId()).isEqualTo(TYPE_ID);
        assertThat(updated.getCode()).isEqualTo("locale");
        assertThat(updated.getName()).isEqualTo("Locale");
        assertThat(updated.getStatus()).isZero();
        assertThat(updated.getRemark()).isEqualTo("Updated dictionary");
        assertThat(updated.getUpdatedBy()).isEqualTo(CURRENT_USER_ID);
        assertThat(updated.getUpdatedAt()).isNotNull();
        assertThat(updated.getDeleted()).isZero();
    }

    @Test
    void updateRejectsTypeDeletedAfterExistenceCheck() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(dictType(TYPE_ID, "gender", "Gender", 1));
        when(dictTypeMapper.countDuplicateCode("locale", TYPE_ID)).thenReturn(0L);
        when(dictTypeMapper.updateById(any(SysDictTypeEntity.class))).thenReturn(0);

        assertThatThrownBy(() -> service.updateDictType(TYPE_ID, new DictTypeUpdateRequest(
                "locale", "Locale", 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                });
    }

    @Test
    void deleteLocksParentBeforeCascadingLogicalDelete() {
        currentUser(CURRENT_USER_ID);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID))
                .thenReturn(dictType(TYPE_ID, "gender", "Gender", 1));
        when(dictTypeMapper.logicalDeleteItemsByTypeId(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull())).thenReturn(1);
        when(dictTypeMapper.logicalDeleteById(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull())).thenReturn(1);

        service.deleteDictType(TYPE_ID);

        InOrder order = inOrder(transactionManager, dictTypeMapper);
        order.verify(transactionManager).getTransaction(any());
        order.verify(dictTypeMapper).selectByIdForUpdate(TYPE_ID);
        order.verify(dictTypeMapper).logicalDeleteItemsByTypeId(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull());
        order.verify(dictTypeMapper).logicalDeleteById(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull());
        order.verify(transactionManager).commit(transaction);
    }

    @Test
    void createRejectsDuplicateLiveCode() {
        when(dictTypeMapper.countDuplicateCode("gender", null)).thenReturn(1L);

        assertThatThrownBy(() -> service.createDictType(
                new DictTypeCreateRequest("gender", "Gender", 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                });

        verify(dictTypeMapper, never()).insert(any(SysDictTypeEntity.class));
    }

    @Test
    void updateRejectsDuplicateLiveCode() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(dictType(TYPE_ID, "gender", "Gender", 1));
        when(dictTypeMapper.countDuplicateCode("locale", TYPE_ID)).thenReturn(1L);

        assertThatThrownBy(() -> service.updateDictType(TYPE_ID, new DictTypeUpdateRequest(
                "locale", "Locale", 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002"));

        verify(dictTypeMapper, never()).updateById(any(SysDictTypeEntity.class));
    }

    @Test
    void createMapsDuplicateKeyFailureToValidationError() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.countDuplicateCode("gender", null)).thenReturn(0L);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        doThrow(new DuplicateKeyException("Duplicate entry 'gender'"))
                .when(dictTypeMapper).insert(any(SysDictTypeEntity.class));

        assertThatThrownBy(() -> service.createDictType(new DictTypeCreateRequest(
                "gender", "Gender", 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage()).contains("gender");
                });

        verify(transactionManager).rollback(transaction);
        verify(transactionManager, never()).commit(transaction);
    }

    @Test
    void updateMapsDuplicateKeyFailureToValidationError() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(dictType(TYPE_ID, "gender", "Gender", 1));
        when(dictTypeMapper.countDuplicateCode("locale", TYPE_ID)).thenReturn(0L);
        doThrow(new DuplicateKeyException("Duplicate entry 'locale'"))
                .when(dictTypeMapper).updateById(any(SysDictTypeEntity.class));

        assertThatThrownBy(() -> service.updateDictType(TYPE_ID, new DictTypeUpdateRequest(
                "locale", "Locale", 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage()).contains("locale");
                });
    }

    @Test
    void updateRejectsMissingActiveType() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.updateDictType(404L, new DictTypeUpdateRequest(
                "gender", "Gender", 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                });

        verify(dictTypeMapper, never()).updateById(any(SysDictTypeEntity.class));
    }

    @Test
    void deleteLogicallyDeletesTypeAndCascadesToItemsInOneTransaction() throws Exception {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(dictType(TYPE_ID, "gender", "Gender", 1));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(dictTypeMapper.logicalDeleteItemsByTypeId(eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull()))
                .thenReturn(2);
        when(dictTypeMapper.logicalDeleteById(eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull()))
                .thenReturn(1);

        service.deleteDictType(TYPE_ID);

        InOrder ordered = inOrder(transactionManager, dictTypeMapper);
        ordered.verify(transactionManager).getTransaction(any());
        ordered.verify(dictTypeMapper).logicalDeleteItemsByTypeId(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull());
        ordered.verify(dictTypeMapper).logicalDeleteById(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull());
        ordered.verify(transactionManager).commit(transaction);

        String itemSql = String.join(
                "\n",
                SysDictTypeMapper.class
                        .getMethod(
                                "logicalDeleteItemsByTypeId",
                                Long.class,
                                Long.class,
                                LocalDateTime.class
                        )
                        .getAnnotation(org.apache.ibatis.annotations.Update.class)
                        .value()
        );
        String typeSql = String.join(
                "\n",
                SysDictTypeMapper.class
                        .getMethod(
                                "logicalDeleteById",
                                Long.class,
                                Long.class,
                                LocalDateTime.class
                        )
                        .getAnnotation(org.apache.ibatis.annotations.Update.class)
                        .value()
        );
        assertThat(itemSql)
                .contains("deleted = 1")
                .contains("delete_token = id")
                .contains("type_id = #{typeId}")
                .contains("deleted = 0");
        assertThat(typeSql)
                .contains("deleted = 1")
                .contains("delete_token = #{id}")
                .contains("id = #{id}")
                .contains("deleted = 0");
    }

    @Test
    void deleteRejectsMissingActiveTypeWithoutLogicalDeletes() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.deleteDictType(404L))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404"));

        verify(dictTypeMapper, never()).logicalDeleteById(anyLong(), anyLong(), any());
        verify(dictTypeMapper, never()).logicalDeleteItemsByTypeId(anyLong(), anyLong(), any());
    }

    @Test
    void pageSizeIsCappedAt200() {
        Page<SysDictTypeEntity> mapperPage = page(List.of(), 501L, 1L, 200L);
        when(dictTypeMapper.selectDictTypes(any(), eq(null), eq(null))).thenReturn(mapperPage);

        PageResult<DictTypeResponse> result = service.pageDictTypes(
                new DictTypePageRequest(null, null, 1L, 500L));

        assertThat(result.getSize()).isEqualTo(200);
        verify(dictTypeMapper).selectDictTypes(
                argThat(page -> page.getSize() == 200), eq(null), eq(null));
    }

    @Test
    void pageRejectsStatusOutsideZeroAndOne() {
        Integer invalidStatus = 2;

        assertThatThrownBy(() -> service.pageDictTypes(
                new DictTypePageRequest(null, invalidStatus, 1L, 20L)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage()).contains("status").contains("0 or 1");
                });

        verifyNoInteractions(dictTypeMapper);
    }

    @Test
    void pageRequestNormalizesInvalidPagination() {
        assertThat(new DictTypePageRequest(null, null, null, null).normalizedPage()).isEqualTo(1L);
        assertThat(new DictTypePageRequest(null, null, null, null).normalizedSize()).isEqualTo(20L);
        assertThat(new DictTypePageRequest("gender", 1, 0L, 0L).normalizedPage()).isEqualTo(1L);
        assertThat(new DictTypePageRequest("gender", 1, 0L, 0L).normalizedSize()).isEqualTo(20L);
        assertThat(new DictTypePageRequest("gender", 1, 999L, 999L).normalizedSize()).isEqualTo(200L);
    }

    @Test
    void requestsValidateCodeNameAndStatus() throws Exception {
        Field createCode = DictTypeCreateRequest.class.getDeclaredField("code");
        Pattern createCodePattern = createCode.getAnnotation(Pattern.class);
        assertThat(createCodePattern).isNotNull();
        assertThat(createCodePattern.regexp()).isEqualTo("^[a-z][a-z0-9-]{1,63}$");
        assertThat(createCode.getAnnotation(NotBlank.class)).isNotNull();
        assertThat(DictTypeCreateRequest.class.getDeclaredField("name")
                .getAnnotation(NotBlank.class)).isNotNull();
        Field createStatus = DictTypeCreateRequest.class.getDeclaredField("status");
        assertThat(createStatus.getAnnotation(NotNull.class)).isNotNull();
        assertThat(createStatus.getAnnotation(Min.class).value()).isZero();
        assertThat(createStatus.getAnnotation(Max.class).value()).isEqualTo(1);

        Field updateCode = DictTypeUpdateRequest.class.getDeclaredField("code");
        Pattern updateCodePattern = updateCode.getAnnotation(Pattern.class);
        assertThat(updateCodePattern.regexp()).isEqualTo("^[a-z][a-z0-9-]{1,63}$");
        assertThat(updateCode.getAnnotation(NotBlank.class)).isNotNull();
        assertThat(DictTypeUpdateRequest.class.getDeclaredField("name")
                .getAnnotation(NotBlank.class)).isNotNull();
        Field updateStatus = DictTypeUpdateRequest.class.getDeclaredField("status");
        assertThat(updateStatus.getAnnotation(NotNull.class)).isNotNull();
        assertThat(updateStatus.getAnnotation(Min.class).value()).isZero();
        assertThat(updateStatus.getAnnotation(Max.class).value()).isEqualTo(1);
    }

    @Test
    void controllerParsesValidStringPathIdsToLongServiceIds() {
        currentUser(CURRENT_USER_ID);
        DictTypeController controller = new DictTypeController(service);
        SysDictTypeEntity existing = dictType(TYPE_ID, "gender", "Gender", 1);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(existing);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(existing);
        when(dictTypeMapper.countDuplicateCode("locale", TYPE_ID)).thenReturn(0L);
        when(dictTypeMapper.updateById(any(SysDictTypeEntity.class))).thenReturn(1);

        controller.update("60", new DictTypeUpdateRequest(
                "locale", "Locale", 1, null));

        ArgumentCaptor<SysDictTypeEntity> updateCaptor =
                ArgumentCaptor.forClass(SysDictTypeEntity.class);
        verify(dictTypeMapper).updateById(updateCaptor.capture());
        assertThat(updateCaptor.getValue().getId()).isEqualTo(TYPE_ID);

        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(dictTypeMapper.logicalDeleteItemsByTypeId(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull())).thenReturn(2);
        when(dictTypeMapper.logicalDeleteById(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull())).thenReturn(1);

        controller.delete("60");

        verify(dictTypeMapper).logicalDeleteById(
                eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull());
    }

    @Test
    void controllerRejectsInvalidStringPathIdsWithValidationError() {
        DictTypeController controller = new DictTypeController(service);
        DictTypeUpdateRequest request = new DictTypeUpdateRequest(
                "gender", "Gender", 1, null);

        assertThatThrownBy(() -> controller.update("not-a-number", request))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage())
                            .contains("Dictionary type ID")
                            .contains("valid numeric string")
                            .contains("not-a-number");
                });
        assertThatThrownBy(() -> controller.delete("abc"))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage())
                            .contains("Dictionary type ID")
                            .contains("valid numeric string")
                            .contains("abc");
                });

        verifyNoInteractions(dictTypeMapper);
    }

    @Test
    void controllerExposesBoundRoutesPermissionsOperationLogsAndNumericSuccess() throws Exception {
        DictTypeController controller = new DictTypeController(service);
        Page<SysDictTypeEntity> mapperPage = page(List.of(), 0L, 1L, 20L);
        when(dictTypeMapper.selectDictTypes(any(), eq(null), eq(null))).thenReturn(mapperPage);

        Result<PageResult<DictTypeResponse>> result = controller.page(
                new DictTypePageRequest(null, null, 1L, 20L));

        assertThat(result.getCode()).isEqualTo(0);
        assertThat(result.getData().getTotal()).isZero();
        assertThat(controller.getClass().getAnnotation(RestController.class)).isNotNull();
        assertThat(controller.getClass().getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/system");

        Method page = DictTypeController.class.getMethod("page", DictTypePageRequest.class);
        assertThat(page.getAnnotation(GetMapping.class).value()).containsExactly("/dicts");
        assertThat(page.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:dict:list')");
        assertThat(page.getAnnotation(OperationLog.class)).isNull();

        Method create = DictTypeController.class.getMethod("create", DictTypeCreateRequest.class);
        assertThat(create.getAnnotation(PostMapping.class).value()).containsExactly("/dicts");
        assertThat(create.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:dict:create')");
        assertOperationLog(create, "创建字典");
        assertValidatedRequestBody(create);

        Method update = DictTypeController.class.getMethod(
                "update", String.class, DictTypeUpdateRequest.class);
        assertThat(update.getAnnotation(PutMapping.class).value()).containsExactly("/dicts/{id}");
        assertThat(update.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:dict:update')");
        assertOperationLog(update, "更新字典");
        assertThat(update.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();
        assertValidatedRequestBody(update);

        Method delete = DictTypeController.class.getMethod("delete", String.class);
        assertThat(delete.getAnnotation(DeleteMapping.class).value()).containsExactly("/dicts/{id}");
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:dict:delete')");
        assertOperationLog(delete, "删除字典");
        assertThat(delete.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();
    }

    private void assertOperationLog(Method method, String action) {
        OperationLog operationLog = method.getAnnotation(OperationLog.class);
        assertThat(operationLog).isNotNull();
        assertThat(operationLog.module()).isEqualTo("字典管理");
        assertThat(operationLog.action()).isEqualTo(action);
    }

    private void assertValidatedRequestBody(Method method) {
        jakarta.validation.Valid valid = method.getParameters()[method.getParameterCount() - 1]
                .getAnnotation(jakarta.validation.Valid.class);
        assertThat(valid).isNotNull();
        assertThat(method.getParameters()[method.getParameterCount() - 1]
                .getAnnotation(RequestBody.class)).isNotNull();
    }

    private Page<SysDictTypeEntity> page(
            List<SysDictTypeEntity> records,
            long total,
            long current,
            long size
    ) {
        Page<SysDictTypeEntity> page = new Page<>(current, size);
        page.setRecords(records);
        page.setTotal(total);
        return page;
    }

    private SysDictItemEntity dictItem(Long id, String label, String value, Integer sort) {
        SysDictItemEntity entity = new SysDictItemEntity();
        entity.setId(id);
        entity.setTypeId(TYPE_ID);
        entity.setLabel(label);
        entity.setValue(value);
        entity.setSort(sort);
        entity.setStatus(1);
        entity.setDeleted(0);
        return entity;
    }

    private SysDictTypeEntity dictType(Long id, String code, String name, Integer status) {
        SysDictTypeEntity entity = new SysDictTypeEntity();
        entity.setId(id);
        entity.setCode(code);
        entity.setName(name);
        entity.setStatus(status);
        entity.setDeleted(0);
        entity.setDeleteToken(0L);
        entity.setCreatedAt(CREATED_AT);
        return entity;
    }

    private void currentUser(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(userId, "admin"), List.of()));
    }
}
