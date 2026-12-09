package com.meridian.modules.system.dictionary.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.meridian.modules.system.operationlog.annotation.OperationLog;
import com.meridian.modules.system.dictionary.dto.DictItemCreateRequest;
import com.meridian.modules.system.dictionary.dto.DictItemPageRequest;
import com.meridian.modules.system.dictionary.dto.DictItemResponse;
import com.meridian.modules.system.dictionary.dto.DictItemUpdateRequest;
import com.meridian.modules.system.dictionary.entity.SysDictItemEntity;
import com.meridian.modules.system.dictionary.entity.SysDictTypeEntity;
import com.meridian.modules.system.dictionary.mapper.SysDictItemMapper;
import com.meridian.modules.system.dictionary.mapper.SysDictTypeMapper;
import com.meridian.modules.system.dictionary.web.DictItemController;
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
import jakarta.validation.constraints.Size;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.time.LocalDateTime;
import java.util.List;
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

class SystemDictItemServiceTest {
    private static final Long CURRENT_USER_ID = 50L;
    private static final Long TYPE_ID = 60L;
    private static final Long OTHER_TYPE_ID = 61L;
    private static final Long ITEM_ID = 70L;
    private static final Long OTHER_ITEM_ID = 71L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 11, 25, 10, 0);

    private SysDictTypeMapper dictTypeMapper;
    private SysDictItemMapper dictItemMapper;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private SystemDictItemService service;

    @BeforeEach
    void setUp() {
        dictTypeMapper = Mockito.mock(SysDictTypeMapper.class);
        dictItemMapper = Mockito.mock(SysDictItemMapper.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        service = new SystemDictItemService(dictTypeMapper, dictItemMapper, transactionTemplate);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void pageMapsIdsAndUsesSortThenIdOrdering() throws Exception {
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        SysDictItemEntity entity = dictItem(
                ITEM_ID, TYPE_ID, "男", "MALE", 1, 1, "Male gender");
        Page<SysDictItemEntity> mapperPage = page(List.of(entity), 11L, 3L, 2L);
        when(dictItemMapper.selectDictItems(any(), eq(TYPE_ID), eq("male"), eq(1)))
                .thenReturn(mapperPage);

        PageResult<DictItemResponse> result = service.pageDictItems(
                TYPE_ID, new DictItemPageRequest("male", 1, 3L, 2L));

        assertThat(result.getPage()).isEqualTo(3);
        assertThat(result.getSize()).isEqualTo(2);
        assertThat(result.getTotal()).isEqualTo(11);
        assertThat(result.getRecords()).singleElement().isEqualTo(new DictItemResponse(
                "70", "60", "男", "MALE", 1, 1, "Male gender"));
        String sql = String.join(
                "\n",
                SysDictItemMapper.class
                        .getMethod(
                                "selectDictItems",
                                Page.class,
                                Long.class,
                                String.class,
                                Integer.class
                        )
                        .getAnnotation(org.apache.ibatis.annotations.Select.class)
                        .value()
        );
        assertThat(sql)
                .contains("i.deleted = 0")
                .contains("i.type_id = #{typeId}")
                .contains("ORDER BY i.sort ASC, i.id ASC");
    }

    @Test
    void pageFiltersKeywordAgainstLabelOrValue() throws Exception {
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectDictItems(any(), eq(TYPE_ID), eq("MALE"), eq(null)))
                .thenReturn(page(List.of(), 0L, 1L, 20L));

        service.pageDictItems(
                TYPE_ID, new DictItemPageRequest("  MALE  ", null, 1L, 20L));

        verify(dictItemMapper).selectDictItems(
                argThat(page -> page.getCurrent() == 1 && page.getSize() == 20),
                eq(TYPE_ID),
                eq("MALE"),
                eq(null)
        );
        String sql = String.join(
                "\n",
                SysDictItemMapper.class
                        .getMethod(
                                "selectDictItems",
                                Page.class,
                                Long.class,
                                String.class,
                                Integer.class
                        )
                        .getAnnotation(org.apache.ibatis.annotations.Select.class)
                        .value()
        );
        assertThat(sql)
                .contains("i.label LIKE")
                .contains("i.value LIKE")
                .contains("OR");
    }

    @Test
    void createStoresLabelValueSortStatusAndAuditFields() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "MALE", null)).thenReturn(0L);
        when(transactionManager.getTransaction(any())).thenReturn(Mockito.mock(TransactionStatus.class));
        doAnswer(invocation -> {
            SysDictItemEntity saved = invocation.getArgument(0);
            saved.setId(99L);
            return 1;
        }).when(dictItemMapper).insert(any(SysDictItemEntity.class));

        DictItemResponse response = service.createDictItem(
                TYPE_ID, new DictItemCreateRequest("男", "MALE", 1, 1, "Male gender"));

        assertThat(response).isEqualTo(new DictItemResponse(
                "99", "60", "男", "MALE", 1, 1, "Male gender"));
        ArgumentCaptor<SysDictItemEntity> captor = ArgumentCaptor.forClass(SysDictItemEntity.class);
        verify(dictItemMapper).insert(captor.capture());
        SysDictItemEntity saved = captor.getValue();
        assertThat(saved.getTypeId()).isEqualTo(TYPE_ID);
        assertThat(saved.getLabel()).isEqualTo("男");
        assertThat(saved.getValue()).isEqualTo("MALE");
        assertThat(saved.getSort()).isEqualTo(1);
        assertThat(saved.getStatus()).isEqualTo(1);
        assertThat(saved.getRemark()).isEqualTo("Male gender");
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
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(ITEM_ID)).thenReturn(dictItem(
                ITEM_ID, TYPE_ID, "男", "MALE", 1, 1, "Male gender"));
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "FEMALE", ITEM_ID)).thenReturn(0L);
        when(dictItemMapper.updateById(any(SysDictItemEntity.class))).thenReturn(1);

        DictItemResponse response = service.updateDictItem(
                TYPE_ID,
                ITEM_ID,
                new DictItemUpdateRequest("女", "FEMALE", 2, 0, "Female gender"));

        assertThat(response).isEqualTo(new DictItemResponse(
                "70", "60", "女", "FEMALE", 2, 0, "Female gender"));
        ArgumentCaptor<SysDictItemEntity> captor = ArgumentCaptor.forClass(SysDictItemEntity.class);
        verify(dictItemMapper).updateById(captor.capture());
        SysDictItemEntity updated = captor.getValue();
        assertThat(updated.getId()).isEqualTo(ITEM_ID);
        assertThat(updated.getTypeId()).isEqualTo(TYPE_ID);
        assertThat(updated.getLabel()).isEqualTo("女");
        assertThat(updated.getValue()).isEqualTo("FEMALE");
        assertThat(updated.getSort()).isEqualTo(2);
        assertThat(updated.getStatus()).isZero();
        assertThat(updated.getRemark()).isEqualTo("Female gender");
        assertThat(updated.getCreatedBy()).isEqualTo(40L);
        assertThat(updated.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(updated.getUpdatedBy()).isEqualTo(CURRENT_USER_ID);
        assertThat(updated.getUpdatedAt()).isNotNull();
        assertThat(updated.getDeleted()).isZero();
    }

    @Test
    void updateRejectsItemDeletedAfterExistenceCheck() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(ITEM_ID)).thenReturn(dictItem(
                ITEM_ID, TYPE_ID, "男", "MALE", 1, 1, null));
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "FEMALE", ITEM_ID)).thenReturn(0L);
        when(dictItemMapper.updateById(any(SysDictItemEntity.class))).thenReturn(0);

        assertThatThrownBy(() -> service.updateDictItem(
                TYPE_ID,
                ITEM_ID,
                new DictItemUpdateRequest("女", "FEMALE", 2, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
            assertThat(exception.getStatus()).isEqualTo(404);
        });
    }

    @Test
    void createLocksAndValidatesParentWithinMutationTransaction() {
        currentUser(CURRENT_USER_ID);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "MALE", null)).thenReturn(0L);
        doAnswer(invocation -> {
            SysDictItemEntity saved = invocation.getArgument(0);
            saved.setId(99L);
            return 1;
        }).when(dictItemMapper).insert(any(SysDictItemEntity.class));

        service.createDictItem(
                TYPE_ID, new DictItemCreateRequest("男", "MALE", 1, 1, "Male gender"));

        InOrder order = inOrder(transactionManager, dictTypeMapper, dictItemMapper);
        order.verify(transactionManager).getTransaction(any());
        order.verify(dictTypeMapper).selectByIdForUpdate(TYPE_ID);
        order.verify(dictItemMapper).countDuplicateValue(TYPE_ID, "MALE", null);
        order.verify(dictItemMapper).insert(any(SysDictItemEntity.class));
        order.verify(transactionManager).commit(transaction);
    }

    @Test
    void updateLocksAndValidatesParentWithinMutationTransaction() {
        currentUser(CURRENT_USER_ID);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(ITEM_ID)).thenReturn(dictItem(
                ITEM_ID, TYPE_ID, "男", "MALE", 1, 1, null));
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "FEMALE", ITEM_ID)).thenReturn(0L);
        when(dictItemMapper.updateById(any(SysDictItemEntity.class))).thenReturn(1);

        service.updateDictItem(
                TYPE_ID,
                ITEM_ID,
                new DictItemUpdateRequest("女", "FEMALE", 2, 1, null));

        InOrder order = inOrder(transactionManager, dictTypeMapper, dictItemMapper);
        order.verify(transactionManager).getTransaction(any());
        order.verify(dictTypeMapper).selectByIdForUpdate(TYPE_ID);
        order.verify(dictItemMapper).selectById(ITEM_ID);
        order.verify(dictItemMapper).countDuplicateValue(TYPE_ID, "FEMALE", ITEM_ID);
        order.verify(dictItemMapper).updateById(any(SysDictItemEntity.class));
        order.verify(transactionManager).commit(transaction);
    }

    @Test
    void parentLockMapperFiltersDeletedRowsAndUsesForUpdate() throws Exception {
        String sql = String.join(
                "\n",
                SysDictTypeMapper.class
                        .getMethod("selectByIdForUpdate", Long.class)
                        .getAnnotation(org.apache.ibatis.annotations.Select.class)
                        .value()
        );

        assertThat(sql)
                .contains("WHERE id = #{id} AND deleted = 0")
                .contains("FOR UPDATE");
    }

    @Test
    void createRejectsDuplicateLiveValueInsideSameDictionary() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "MALE", null)).thenReturn(1L);

        assertThatThrownBy(() -> service.createDictItem(
                TYPE_ID,
                new DictItemCreateRequest("男", "MALE", 1, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
            assertThat(exception.getMessage()).contains("MALE");
        });

        verify(dictItemMapper, never()).insert(any(SysDictItemEntity.class));
    }

    @Test
    void updateRejectsDuplicateLiveValueInsideSameDictionary() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(ITEM_ID)).thenReturn(dictItem(
                ITEM_ID, TYPE_ID, "男", "MALE", 1, 1, null));
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "FEMALE", ITEM_ID)).thenReturn(1L);

        assertThatThrownBy(() -> service.updateDictItem(
                TYPE_ID,
                ITEM_ID,
                new DictItemUpdateRequest("女", "FEMALE", 2, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
            assertThat(exception.getMessage()).contains("FEMALE");
        });

        verify(dictItemMapper, never()).updateById(any(SysDictItemEntity.class));
    }

    @Test
    void pageRejectsMissingParentType() {
        when(dictTypeMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.pageDictItems(
                404L, new DictItemPageRequest(null, null, 1L, 20L)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                });

        verifyNoInteractions(dictItemMapper);
    }

    @Test
    void createRejectsMissingParentType() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.createDictItem(
                404L,
                new DictItemCreateRequest("男", "MALE", 1, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
            assertThat(exception.getStatus()).isEqualTo(404);
        });

        verifyNoInteractions(dictItemMapper);
    }

    @Test
    void updateRejectsMissingParentType() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.updateDictItem(
                404L,
                ITEM_ID,
                new DictItemUpdateRequest("女", "FEMALE", 2, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception ->
                assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404"));

        verifyNoInteractions(dictItemMapper);
    }

    @Test
    void updateRejectsMissingItem() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.updateDictItem(
                TYPE_ID,
                404L,
                new DictItemUpdateRequest("女", "FEMALE", 2, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
            assertThat(exception.getStatus()).isEqualTo(404);
        });

        verify(dictItemMapper, never()).updateById(any(SysDictItemEntity.class));
    }

    @Test
    void deleteRejectsMissingParentType() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(404L)).thenReturn(null);
        when(dictItemMapper.selectById(ITEM_ID)).thenReturn(dictItem(
                ITEM_ID, 404L, "男", "MALE", 1, 1, null));

        assertThatThrownBy(() -> service.deleteDictItem(404L, ITEM_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                });

        verify(dictItemMapper, never()).logicalDeleteById(anyLong(), anyLong(), anyLong(), any());
    }

    @Test
    void deleteRejectsMissingItem() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.deleteDictItem(TYPE_ID, 404L))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404"));

        verify(dictItemMapper, never()).logicalDeleteById(anyLong(), anyLong(), anyLong(), any());
    }

    @Test
    void createRejectsDisabledParentType() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(disabledType());

        assertThatThrownBy(() -> service.createDictItem(
                TYPE_ID,
                new DictItemCreateRequest("男", "MALE", 1, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
            assertThat(exception.getMessage()).contains("disabled");
        });

        verifyNoInteractions(dictItemMapper);
    }

    @Test
    void updateRejectsDisabledParentType() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(disabledType());

        assertThatThrownBy(() -> service.updateDictItem(
                TYPE_ID,
                ITEM_ID,
                new DictItemUpdateRequest("女", "FEMALE", 2, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
            assertThat(exception.getMessage()).contains("disabled");
        });

        verifyNoInteractions(dictItemMapper);
    }

    @Test
    void updateRejectsItemThatBelongsToAnotherDictionary() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(OTHER_ITEM_ID)).thenReturn(dictItem(
                OTHER_ITEM_ID, OTHER_TYPE_ID, "其他", "OTHER", 1, 1, null));

        assertThatThrownBy(() -> service.updateDictItem(
                TYPE_ID,
                OTHER_ITEM_ID,
                new DictItemUpdateRequest("女", "FEMALE", 2, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception ->
                assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404"));

        verify(dictItemMapper, never()).updateById(any(SysDictItemEntity.class));
    }

    @Test
    void deleteRejectsItemThatBelongsToAnotherDictionary() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(OTHER_ITEM_ID)).thenReturn(dictItem(
                OTHER_ITEM_ID, OTHER_TYPE_ID, "其他", "OTHER", 1, 1, null));

        assertThatThrownBy(() -> service.deleteDictItem(TYPE_ID, OTHER_ITEM_ID))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404"));

        verify(dictItemMapper, never()).logicalDeleteById(anyLong(), anyLong(), anyLong(), any());
    }

    @Test
    void pageSizeIsCappedAt200() {
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectDictItems(any(), eq(TYPE_ID), eq(null), eq(null)))
                .thenReturn(page(List.of(), 501L, 1L, 200L));

        PageResult<DictItemResponse> result = service.pageDictItems(
                TYPE_ID, new DictItemPageRequest(null, null, 1L, 500L));

        assertThat(result.getSize()).isEqualTo(200);
        verify(dictItemMapper).selectDictItems(
                argThat(page -> page.getSize() == 200),
                eq(TYPE_ID),
                eq(null),
                eq(null)
        );
    }

    @Test
    void pageRequestNormalizesInvalidPagination() {
        assertThat(new DictItemPageRequest(null, null, null, null).normalizedPage()).isEqualTo(1L);
        assertThat(new DictItemPageRequest(null, null, null, null).normalizedSize()).isEqualTo(20L);
        assertThat(new DictItemPageRequest("male", 1, 0L, 0L).normalizedPage()).isEqualTo(1L);
        assertThat(new DictItemPageRequest("male", 1, 0L, 0L).normalizedSize()).isEqualTo(20L);
        assertThat(new DictItemPageRequest("male", 1, 999L, 999L).normalizedSize()).isEqualTo(200L);
    }

    @Test
    void pageRejectsStatusOutsideZeroAndOne() {
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        Integer invalidStatus = 2;

        assertThatThrownBy(() -> service.pageDictItems(
                TYPE_ID, new DictItemPageRequest(null, invalidStatus, 1L, 20L)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage()).contains("status").contains("0 or 1");
                });

        verifyNoInteractions(dictItemMapper);
    }

    @Test
    void logicalDeleteMapperContractBindsIdTypeOperatorAndTimestamp() {
        Method logicalDelete = java.util.Arrays.stream(SysDictItemMapper.class.getDeclaredMethods())
                .filter(method -> method.getName().equals("logicalDeleteById"))
                .findFirst()
                .orElse(null);
        assertThat(logicalDelete).isNotNull();
        assertThat(logicalDelete.getParameterTypes()).containsExactly(
                Long.class,
                Long.class,
                Long.class,
                LocalDateTime.class
        );
        org.apache.ibatis.annotations.Param id =
                logicalDelete.getParameters()[0].getAnnotation(org.apache.ibatis.annotations.Param.class);
        org.apache.ibatis.annotations.Param typeId =
                logicalDelete.getParameters()[1].getAnnotation(org.apache.ibatis.annotations.Param.class);
        org.apache.ibatis.annotations.Param operatorId =
                logicalDelete.getParameters()[2].getAnnotation(org.apache.ibatis.annotations.Param.class);
        org.apache.ibatis.annotations.Param updatedAt =
                logicalDelete.getParameters()[3].getAnnotation(org.apache.ibatis.annotations.Param.class);
        assertThat(id).isNotNull();
        assertThat(id.value()).isEqualTo("id");
        assertThat(typeId).isNotNull();
        assertThat(typeId.value()).isEqualTo("typeId");
        assertThat(operatorId).isNotNull();
        assertThat(operatorId.value()).isEqualTo("operatorId");
        assertThat(updatedAt).isNotNull();
        assertThat(updatedAt.value()).isEqualTo("updatedAt");
    }

    @Test
    void deleteLogicallyDeletesItemWithOwnIdAsDeleteToken() throws Exception {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(ITEM_ID)).thenReturn(dictItem(
                ITEM_ID, TYPE_ID, "男", "MALE", 1, 1, null));
        when(dictItemMapper.logicalDeleteById(eq(ITEM_ID), eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull()))
                .thenReturn(1);

        service.deleteDictItem(TYPE_ID, ITEM_ID);

        verify(dictItemMapper).logicalDeleteById(
                eq(ITEM_ID), eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull());
        String sql = String.join(
                "\n",
                SysDictItemMapper.class
                        .getMethod(
                                "logicalDeleteById",
                                Long.class,
                                Long.class,
                                Long.class,
                                LocalDateTime.class
                        )
                        .getAnnotation(org.apache.ibatis.annotations.Update.class)
                        .value()
        );
        assertThat(sql)
                .contains("deleted = 1")
                .contains("delete_token = #{id}")
                .contains("id = #{id}")
                .contains("type_id = #{typeId}")
                .contains("deleted = 0");
    }

    @Test
    void createMapsDuplicateKeyFailureToValidationError() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "MALE", null)).thenReturn(0L);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);
        doThrow(new DuplicateKeyException("Duplicate entry '60-MALE'"))
                .when(dictItemMapper).insert(any(SysDictItemEntity.class));

        assertThatThrownBy(() -> service.createDictItem(
                TYPE_ID,
                new DictItemCreateRequest("男", "MALE", 1, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
            assertThat(exception.getMessage()).contains("MALE");
        });

        verify(transactionManager).rollback(transaction);
        verify(transactionManager, never()).commit(transaction);
    }

    @Test
    void updateMapsDuplicateKeyFailureToValidationError() {
        currentUser(CURRENT_USER_ID);
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectById(ITEM_ID)).thenReturn(dictItem(
                ITEM_ID, TYPE_ID, "男", "MALE", 1, 1, null));
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "FEMALE", ITEM_ID)).thenReturn(0L);
        doThrow(new DuplicateKeyException("Duplicate entry '60-FEMALE'"))
                .when(dictItemMapper).updateById(any(SysDictItemEntity.class));

        assertThatThrownBy(() -> service.updateDictItem(
                TYPE_ID,
                ITEM_ID,
                new DictItemUpdateRequest("女", "FEMALE", 2, 1, null)
        )).isInstanceOfSatisfying(BusinessException.class, exception -> {
            assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
            assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
            assertThat(exception.getMessage()).contains("FEMALE");
        });
    }

    @Test
    void requestsValidateLabelValueSortAndStatus() throws Exception {
        Field createValue = DictItemCreateRequest.class.getDeclaredField("value");
        Pattern createValuePattern = createValue.getAnnotation(Pattern.class);
        assertThat(createValuePattern).isNotNull();
        assertThat(createValuePattern.regexp()).isEqualTo("^[A-Za-z0-9_-]{1,64}$");
        assertThat(createValue.getAnnotation(NotBlank.class)).isNotNull();
        Field createLabel = DictItemCreateRequest.class.getDeclaredField("label");
        assertThat(createLabel.getAnnotation(NotBlank.class)).isNotNull();
        assertThat(createLabel.getAnnotation(Size.class).max()).isEqualTo(64);
        Field createSort = DictItemCreateRequest.class.getDeclaredField("sort");
        assertThat(createSort.getAnnotation(NotNull.class)).isNotNull();
        Field createStatus = DictItemCreateRequest.class.getDeclaredField("status");
        assertThat(createStatus.getAnnotation(NotNull.class)).isNotNull();
        assertThat(createStatus.getAnnotation(Min.class).value()).isZero();
        assertThat(createStatus.getAnnotation(Max.class).value()).isEqualTo(1);
        assertThat(DictItemCreateRequest.class.getDeclaredField("remark")
                .getAnnotation(Size.class).max()).isEqualTo(255);

        Field updateValue = DictItemUpdateRequest.class.getDeclaredField("value");
        Pattern updateValuePattern = updateValue.getAnnotation(Pattern.class);
        assertThat(updateValuePattern.regexp()).isEqualTo("^[A-Za-z0-9_-]{1,64}$");
        assertThat(updateValue.getAnnotation(NotBlank.class)).isNotNull();
        assertThat(DictItemUpdateRequest.class.getDeclaredField("label")
                .getAnnotation(NotBlank.class)).isNotNull();
        assertThat(DictItemUpdateRequest.class.getDeclaredField("label")
                .getAnnotation(Size.class).max()).isEqualTo(64);
        assertThat(DictItemUpdateRequest.class.getDeclaredField("sort")
                .getAnnotation(NotNull.class)).isNotNull();
        Field updateStatus = DictItemUpdateRequest.class.getDeclaredField("status");
        assertThat(updateStatus.getAnnotation(NotNull.class)).isNotNull();
        assertThat(updateStatus.getAnnotation(Min.class).value()).isZero();
        assertThat(updateStatus.getAnnotation(Max.class).value()).isEqualTo(1);
        assertThat(DictItemUpdateRequest.class.getDeclaredField("remark")
                .getAnnotation(Size.class).max()).isEqualTo(255);
    }

    @Test
    void controllerParsesValidStringPathIdsToLongServiceIds() {
        currentUser(CURRENT_USER_ID);
        DictItemController controller = new DictItemController(service);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        when(dictTypeMapper.selectByIdForUpdate(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectDictItems(any(), eq(TYPE_ID), eq(null), eq(null)))
                .thenReturn(page(List.of(), 0L, 1L, 20L));
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "MALE", null)).thenReturn(0L);
        when(transactionManager.getTransaction(any())).thenReturn(Mockito.mock(TransactionStatus.class));
        doAnswer(invocation -> {
            SysDictItemEntity saved = invocation.getArgument(0);
            saved.setId(ITEM_ID);
            return 1;
        }).when(dictItemMapper).insert(any(SysDictItemEntity.class));

        Result<PageResult<DictItemResponse>> pageResult = controller.page(
                "60", new DictItemPageRequest(null, null, 1L, 20L));
        assertThat(pageResult.getCode()).isEqualTo(0);

        Result<DictItemResponse> createResult = controller.create(
                "60", new DictItemCreateRequest("男", "MALE", 1, 1, null));
        assertThat(createResult.getData().typeId()).isEqualTo("60");

        when(dictItemMapper.selectById(ITEM_ID)).thenReturn(dictItem(
                ITEM_ID, TYPE_ID, "男", "MALE", 1, 1, null));
        when(dictItemMapper.countDuplicateValue(TYPE_ID, "FEMALE", ITEM_ID)).thenReturn(0L);
        when(dictItemMapper.updateById(any(SysDictItemEntity.class))).thenReturn(1);
        Result<DictItemResponse> updateResult = controller.update(
                "60", "70", new DictItemUpdateRequest("女", "FEMALE", 2, 1, null));
        assertThat(updateResult.getData().id()).isEqualTo("70");

        when(dictItemMapper.logicalDeleteById(eq(ITEM_ID), eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull()))
                .thenReturn(1);
        Result<Void> deleteResult = controller.delete("60", "70");
        assertThat(deleteResult.getCode()).isEqualTo(0);

        verify(dictItemMapper).insert(argThat((SysDictItemEntity saved) ->
                saved.getTypeId().equals(TYPE_ID) && saved.getId().equals(ITEM_ID)));
        verify(dictItemMapper).updateById(argThat((SysDictItemEntity updated) ->
                updated.getId().equals(ITEM_ID) && updated.getTypeId().equals(TYPE_ID)));
        verify(dictItemMapper).logicalDeleteById(
                eq(ITEM_ID), eq(TYPE_ID), eq(CURRENT_USER_ID), isNotNull());
    }

    @Test
    void controllerRejectsInvalidStringPathIdsWithValidationError() {
        DictItemController controller = new DictItemController(service);
        DictItemUpdateRequest request = new DictItemUpdateRequest(
                "女", "FEMALE", 2, 1, null);

        assertThatThrownBy(() -> controller.update("not-a-number", "70", request))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage())
                            .contains("Dictionary type ID")
                            .contains("valid numeric string")
                            .contains("not-a-number");
                });

        assertThatThrownBy(() -> controller.update("60", "bad", request))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_VALIDATION_ERROR);
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002");
                    assertThat(exception.getMessage())
                            .contains("Dictionary item ID")
                            .contains("valid numeric string")
                            .contains("bad");
                });

        assertThatThrownBy(() -> controller.delete("bad", "70"))
                .isInstanceOfSatisfying(BusinessException.class, exception ->
                        assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0002"));

        verifyNoInteractions(dictTypeMapper, dictItemMapper);
    }

    @Test
    void controllerExposesBoundRoutesPermissionsOperationLogsAndNumericSuccess() throws Exception {
        DictItemController controller = new DictItemController(service);
        when(dictTypeMapper.selectById(TYPE_ID)).thenReturn(activeType());
        when(dictItemMapper.selectDictItems(any(), eq(TYPE_ID), eq(null), eq(null)))
                .thenReturn(page(List.of(), 0L, 1L, 20L));

        Result<PageResult<DictItemResponse>> result = controller.page(
                "60", new DictItemPageRequest(null, null, 1L, 20L));

        assertThat(result.getCode()).isEqualTo(0);
        assertThat(result.getData().getTotal()).isZero();
        assertThat(controller.getClass().getAnnotation(RestController.class)).isNotNull();
        assertThat(controller.getClass().getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/system");

        Method page = DictItemController.class.getMethod(
                "page", String.class, DictItemPageRequest.class);
        assertThat(page.getAnnotation(GetMapping.class).value())
                .containsExactly("/dicts/{typeId}/items");
        assertThat(page.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:dict-item:list')");
        assertThat(page.getAnnotation(OperationLog.class)).isNull();

        Method create = DictItemController.class.getMethod(
                "create", String.class, DictItemCreateRequest.class);
        assertThat(create.getAnnotation(PostMapping.class).value())
                .containsExactly("/dicts/{typeId}/items");
        assertThat(create.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:dict-item:create')");
        assertOperationLog(create, "创建字典项");
        assertPathParameter(create, 0);
        assertValidatedRequestBody(create);

        Method update = DictItemController.class.getMethod(
                "update", String.class, String.class, DictItemUpdateRequest.class);
        assertThat(update.getAnnotation(PutMapping.class).value())
                .containsExactly("/dicts/{typeId}/items/{itemId}");
        assertThat(update.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:dict-item:update')");
        assertOperationLog(update, "更新字典项");
        assertPathParameter(update, 0);
        assertPathParameter(update, 1);
        assertValidatedRequestBody(update);

        Method delete = DictItemController.class.getMethod(
                "delete", String.class, String.class);
        assertThat(delete.getAnnotation(DeleteMapping.class).value())
                .containsExactly("/dicts/{typeId}/items/{itemId}");
        assertThat(delete.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasAuthority('PERMISSION_system:dict-item:delete')");
        assertOperationLog(delete, "删除字典项");
        assertPathParameter(delete, 0);
        assertPathParameter(delete, 1);
    }

    private void assertOperationLog(Method method, String action) {
        OperationLog operationLog = method.getAnnotation(OperationLog.class);
        assertThat(operationLog).isNotNull();
        assertThat(operationLog.module()).isEqualTo("字典管理");
        assertThat(operationLog.action()).isEqualTo(action);
    }

    private void assertPathParameter(Method method, int parameterIndex) {
        assertThat(method.getParameters()[parameterIndex].getAnnotation(PathVariable.class))
                .isNotNull();
    }

    private void assertValidatedRequestBody(Method method) {
        jakarta.validation.Valid valid = method.getParameters()[method.getParameterCount() - 1]
                .getAnnotation(jakarta.validation.Valid.class);
        assertThat(valid).isNotNull();
        assertThat(method.getParameters()[method.getParameterCount() - 1]
                .getAnnotation(RequestBody.class)).isNotNull();
    }

    private Page<SysDictItemEntity> page(
            List<SysDictItemEntity> records,
            long total,
            long current,
            long size
    ) {
        Page<SysDictItemEntity> page = new Page<>(current, size);
        page.setRecords(records);
        page.setTotal(total);
        return page;
    }

    private SysDictTypeEntity activeType() {
        return dictType(TYPE_ID, "gender", 1);
    }

    private SysDictTypeEntity disabledType() {
        return dictType(TYPE_ID, "gender", 0);
    }

    private SysDictTypeEntity dictType(Long id, String code, Integer status) {
        SysDictTypeEntity entity = new SysDictTypeEntity();
        entity.setId(id);
        entity.setCode(code);
        entity.setName("Gender");
        entity.setStatus(status);
        entity.setDeleted(0);
        entity.setDeleteToken(0L);
        return entity;
    }

    private SysDictItemEntity dictItem(
            Long id,
            Long typeId,
            String label,
            String value,
            Integer sort,
            Integer status,
            String remark
    ) {
        SysDictItemEntity entity = new SysDictItemEntity();
        entity.setId(id);
        entity.setTypeId(typeId);
        entity.setLabel(label);
        entity.setValue(value);
        entity.setSort(sort);
        entity.setStatus(status);
        entity.setRemark(remark);
        entity.setCreatedBy(40L);
        entity.setCreatedAt(CREATED_AT);
        entity.setDeleted(0);
        entity.setDeleteToken(0L);
        return entity;
    }

    private void currentUser(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(userId, "admin"), List.of()));
    }
}
