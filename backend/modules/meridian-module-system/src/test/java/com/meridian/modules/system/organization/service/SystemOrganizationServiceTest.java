package com.meridian.modules.system.organization.service;
import com.meridian.modules.system.datascope.service.DataScopeGuard;
import com.meridian.modules.system.datascope.service.DataScopeResolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.meridian.modules.system.organization.dto.OrgCreateRequest;
import com.meridian.modules.system.organization.dto.OrgDetailResponse;
import com.meridian.modules.system.organization.dto.OrgTreeResponse;
import com.meridian.modules.system.organization.dto.OrgUpdateRequest;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.meridian.modules.system.shared.entity.SysOrgEntity;
import com.meridian.modules.system.shared.mapper.SysOrgMapper;
import com.meridian.modules.system.shared.model.DataScope;
import com.meridian.modules.system.shared.model.DataScopeContext;
import com.meridian.modules.system.organization.web.OrganizationController;
import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.core.result.Result;
import org.springframework.security.access.prepost.PreAuthorize;
import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.lang.reflect.Method;
import java.lang.reflect.ParameterizedType;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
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

class SystemOrganizationServiceTest {
    private static final Long CURRENT_USER_ID = 50L;

    private SysOrgMapper orgMapper;
    private DataScopeResolver dataScopeResolver;
    private PlatformTransactionManager transactionManager;
    private TransactionTemplate transactionTemplate;
    private SystemOrganizationService service;

    @BeforeEach
    void setUp() {
        orgMapper = Mockito.mock(SysOrgMapper.class);
        dataScopeResolver = Mockito.mock(DataScopeResolver.class);
        transactionManager = Mockito.mock(PlatformTransactionManager.class);
        transactionTemplate = new TransactionTemplate(transactionManager);
        service = new SystemOrganizationService(
                orgMapper,
                dataScopeResolver,
                new DataScopeGuard(),
                transactionTemplate
        );
        currentUser(CURRENT_USER_ID);
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenAnswer(invocation ->
                new DataScopeContext(CURRENT_USER_ID, 2L, "/root/", DataScope.ALL));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void treeConversionNestsChildrenAndSortsBySortThenNumericId() {
        SysOrgEntity root = org(1L, null, "Meridian", "/1/", 1, 1, 0);
        SysOrgEntity laterNumericId = org(10L, 1L, "Later", "/1/10/", 2, 1, 0);
        SysOrgEntity earlierNumericId = org(9L, 1L, "Earlier", "/1/9/", 2, 1, 0);
        SysOrgEntity grandchild = org(100L, 10L, "Grandchild", "/1/10/100/", 1, 1, 0);
        when(orgMapper.selectAllInScope(any()))
                .thenReturn(List.of(root, laterNumericId, earlierNumericId, grandchild));

        List<OrgTreeResponse> tree = service.listTree();

        assertThat(tree).singleElement().satisfies(treeRoot -> {
            assertThat(treeRoot.id()).isEqualTo("1");
            assertThat(treeRoot.parentId()).isNull();
            assertThat(treeRoot.children())
                    .extracting(OrgTreeResponse::id)
                    .containsExactly("9", "10");
        });
        assertThat(tree.get(0).children().get(1).children())
                .extracting(OrgTreeResponse::id)
                .containsExactly("100");
    }

    @Test
    void treePassesAllScopeToMapperAndReturnsAllOrganizations() {
        DataScopeContext scope = scope(DataScope.ALL);
        SysOrgEntity root = org(2L, null, "Root", "/root/", 1, 1, 0);
        SysOrgEntity child = org(3L, 2L, "Child", "/root/3/", 2, 1, 0);
        SysOrgEntity outside = org(9L, null, "Outside", "/outside/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenReturn(scope);
        when(orgMapper.selectAllInScope(scope)).thenReturn(List.of(root, child, outside));

        List<OrgTreeResponse> tree = service.listTree();

        assertThat(tree).extracting(OrgTreeResponse::id).containsExactly("2", "9");
        assertThat(tree.get(0).children()).extracting(OrgTreeResponse::id).containsExactly("3");
        verify(orgMapper).selectAllInScope(scope);
    }

    @Test
    void treePassesOrgAndChildrenScopeToMapperAndReturnsCurrentAndDescendantOrganizations() {
        DataScopeContext scope = scope(DataScope.ORG_AND_CHILDREN);
        SysOrgEntity root = org(2L, null, "Root", "/root/", 1, 1, 0);
        SysOrgEntity child = org(3L, 2L, "Child", "/root/3/", 2, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenReturn(scope);
        when(orgMapper.selectAllInScope(scope)).thenReturn(List.of(root, child));

        List<OrgTreeResponse> tree = service.listTree();

        assertThat(tree).extracting(OrgTreeResponse::id).containsExactly("2");
        assertThat(tree.get(0).children()).extracting(OrgTreeResponse::id).containsExactly("3");
        verify(orgMapper).selectAllInScope(scope);
    }

    @Test
    void treePassesOrgOnlyScopeToMapperAndReturnsCurrentOrganizationOnly() {
        DataScopeContext scope = scope(DataScope.ORG_ONLY);
        SysOrgEntity current = org(2L, null, "Current", "/root/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenReturn(scope);
        when(orgMapper.selectAllInScope(scope)).thenReturn(List.of(current));

        List<OrgTreeResponse> tree = service.listTree();

        assertThat(tree).extracting(OrgTreeResponse::id).containsExactly("2");
        assertThat(tree.get(0).children()).isEmpty();
        verify(orgMapper).selectAllInScope(scope);
    }

    @Test
    void treeMapsSelfScopeToCurrentOrganizationOnly() {
        DataScopeContext scope = scope(DataScope.SELF);
        SysOrgEntity current = org(2L, null, "Current", "/root/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenReturn(scope);
        when(orgMapper.selectAllInScope(scope)).thenReturn(List.of(current));

        List<OrgTreeResponse> tree = service.listTree();

        assertThat(tree).extracting(OrgTreeResponse::id).containsExactly("2");
        assertThat(tree.get(0).children()).isEmpty();
        verify(orgMapper).selectAllInScope(scope);
    }

    @Test
    void updateRejectsTargetOutsideDataScopeBeforeMutation() {
        SysOrgEntity target = org(9L, null, "Outside", "/outside/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(scope(DataScope.ORG_AND_CHILDREN));
        when(orgMapper.selectById(9L)).thenReturn(target);

        assertThatThrownBy(() -> service.update(9L, new OrgUpdateRequest("Outside", null, 1, 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(orgMapper, never()).update(any(), any(UpdateWrapper.class));
        verify(transactionManager, never()).getTransaction(any());
    }

    @Test
    void deleteRejectsTargetOutsideDataScopeBeforeMutation() {
        SysOrgEntity target = org(9L, null, "Outside", "/outside/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(scope(DataScope.ORG_AND_CHILDREN));
        when(orgMapper.selectById(9L)).thenReturn(target);

        assertThatThrownBy(() -> service.delete(9L))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(orgMapper, never()).deleteById(9L);
        verify(orgMapper, never()).countActiveUsers(9L);
    }

    @Test
    void createRejectsParentOutsideDataScopeBeforeMutation() {
        SysOrgEntity parent = org(9L, null, "Outside parent", "/outside/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(scope(DataScope.ORG_AND_CHILDREN));
        when(orgMapper.selectById(9L)).thenReturn(parent);

        assertThatThrownBy(() -> service.create(new OrgCreateRequest("Child", "9", 2, 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(orgMapper, never()).insert(any(SysOrgEntity.class));
    }

    @Test
    void createAllowsParentInsideDataScope() {
        SysOrgEntity parent = org(2L, null, "Current", "/root/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(scope(DataScope.ORG_AND_CHILDREN));
        when(orgMapper.selectById(2L)).thenReturn(parent);
        when(orgMapper.selectByParentId(2L)).thenReturn(List.of());

        OrgDetailResponse response = service.create(new OrgCreateRequest("Child", "2", 2, 1, null));

        ArgumentCaptor<SysOrgEntity> inserted = ArgumentCaptor.forClass(SysOrgEntity.class);
        verify(orgMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getParentId()).isEqualTo(2L);
        assertThat(inserted.getValue().getPath()).isEqualTo("/root/" + inserted.getValue().getId() + "/");
        assertThat(response.parentId()).isEqualTo("2");
    }

    @Test
    void createValidatesParentExistsAndIsActive() {
        SysOrgEntity disabledParent = org(1L, null, "Disabled parent", "/1/", 1, 0, 0);
        when(orgMapper.selectById(1L)).thenReturn(disabledParent);
        OrgCreateRequest request = new OrgCreateRequest("Child", "1", 2, 1, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode()).isEqualTo(StandardErrorCode.COMMON_NOT_FOUND);
                    assertThat(exception.getStatus()).isEqualTo(404);
                })
                .hasMessageContaining("Parent organization does not exist or is unavailable");

        verify(orgMapper, never()).insert(any(SysOrgEntity.class));
    }

    @Test
    void createRejectsDisabledParentOutsideDataScopeBeforeDetailedValidation() {
        SysOrgEntity disabledOutsideParent = org(9L, null, "Outside", "/outside/", 1, 0, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(scope(DataScope.ORG_AND_CHILDREN));
        when(orgMapper.selectById(9L)).thenReturn(disabledOutsideParent);
        OrgCreateRequest request = new OrgCreateRequest("Child", "9", 2, 1, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(orgMapper, never()).insert(any(SysOrgEntity.class));
    }

    @Test
    void createRejectsDuplicateNameUnderSameParent() {
        SysOrgEntity parent = org(1L, null, "Parent", "/1/", 1, 1, 0);
        SysOrgEntity sibling = org(2L, 1L, "Child", "/1/2/", 2, 1, 0);
        when(orgMapper.selectById(1L)).thenReturn(parent);
        when(orgMapper.selectByParentId(1L)).thenReturn(List.of(sibling));
        OrgCreateRequest request = new OrgCreateRequest("Child", "1", 3, 1, null);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Organization name already exists under this parent");

        verify(orgMapper, never()).insert(any(SysOrgEntity.class));
    }

    @Test
    void createChecksRootAndNestedSiblingNamesSeparately() {
        SysOrgEntity rootSibling = org(2L, null, "Different root name", "/2/", 1, 1, 0);
        SysOrgEntity nestedSibling = org(3L, 1L, "Shared", "/1/3/", 2, 1, 0);
        when(orgMapper.selectAll()).thenReturn(List.of(rootSibling, nestedSibling));
        OrgCreateRequest request = new OrgCreateRequest("Shared", null, 3, 1, null);

        service.create(request);

        ArgumentCaptor<SysOrgEntity> inserted = ArgumentCaptor.forClass(SysOrgEntity.class);
        verify(orgMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getParentId()).isNull();
    }

    @Test
    void createComputesPathAsParentPathPlusIdPlusSlash() {
        SysOrgEntity parent = org(1L, null, "Parent", "/1/", 1, 1, 0);
        when(orgMapper.selectById(1L)).thenReturn(parent);
        when(orgMapper.selectByParentId(1L)).thenReturn(List.of());
        OrgCreateRequest request = new OrgCreateRequest("Child", "1", 2, 1, "Operations");

        OrgDetailResponse response = service.create(request);

        ArgumentCaptor<SysOrgEntity> inserted = ArgumentCaptor.forClass(SysOrgEntity.class);
        verify(orgMapper).insert(inserted.capture());
        Long generatedId = inserted.getValue().getId();
        assertThat(generatedId).isNotNull();
        assertThat(inserted.getValue().getParentId()).isEqualTo(1L);
        assertThat(inserted.getValue().getPath()).isEqualTo("/1/" + generatedId + "/");
        assertThat(response.id()).isEqualTo(String.valueOf(generatedId));
        assertThat(response.parentId()).isEqualTo("1");
        assertThat(response.path()).isEqualTo("/1/" + generatedId + "/");
    }

    @Test
    void updateRejectsMovingOrganizationUnderItselfOrDescendant() {
        SysOrgEntity target = org(1L, null, "Target", "/1/", 1, 1, 0);
        SysOrgEntity descendant = org(2L, 1L, "Child", "/1/2/", 2, 1, 0);
        when(orgMapper.selectById(1L)).thenReturn(target);
        when(orgMapper.selectAll()).thenReturn(List.of(target, descendant));
        OrgUpdateRequest request = new OrgUpdateRequest("Target", "1", 1, 1, null);

        assertThatThrownBy(() -> service.update(1L, request))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Organization cannot be moved under itself or a descendant");

        verify(orgMapper, never()).updateById(any(SysOrgEntity.class));
        verify(transactionManager, never()).getTransaction(any());
    }

    @Test
    void updateRebuildsDescendantPathsInTransactionAndWritesNullColumns() {
        SysOrgEntity oldParent = org(1L, null, "Old parent", "/1/", 1, 1, 0);
        SysOrgEntity target = org(2L, 1L, "Target", "/1/2/", 2, 1, 0);
        target.setRemark("Old remark");
        SysOrgEntity descendant = org(3L, 2L, "Child", "/1/2/3/", 1, 1, 0);
        when(orgMapper.selectById(2L)).thenReturn(target);
        when(orgMapper.selectAll()).thenReturn(List.of(oldParent, target, descendant));
        OrgUpdateRequest request = new OrgUpdateRequest("Root target", null, 2, 1, null);
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        OrgDetailResponse response = service.update(2L, request);

        InOrder ordered = inOrder(transactionManager, orgMapper);
        ordered.verify(transactionManager).getTransaction(any());
        ArgumentCaptor<UpdateWrapper<SysOrgEntity>> targetUpdate = wrapperCaptor();
        ordered.verify(orgMapper).update(Mockito.isNull(), targetUpdate.capture());
        ArgumentCaptor<SysOrgEntity> descendantUpdate = ArgumentCaptor.forClass(SysOrgEntity.class);
        ordered.verify(orgMapper).updateById(descendantUpdate.capture());
        ordered.verify(transactionManager).commit(transaction);

        assertWrapperUpdates(targetUpdate.getValue(), 2L);
        Map<String, Object> targetValues = setColumnValues(targetUpdate.getValue().getSqlSet(),
                targetUpdate.getValue().getParamNameValuePairs());
        assertThat(targetValues)
                .containsEntry("parent_id", null)
                .containsEntry("remark", null)
                .containsEntry("name", "Root target")
                .containsEntry("path", "/2/");
        assertThat(descendantUpdate.getValue().getId()).isEqualTo(3L);
        assertThat(descendantUpdate.getValue().getPath()).isEqualTo("/2/3/");
        assertThat(response.id()).isEqualTo("2");
        assertThat(response.parentId()).isNull();
        assertThat(response.path()).isEqualTo("/2/");
    }

    @Test
    void updateAllowsOrgAndChildrenCurrentOrganizationWithUnchangedParent() {
        SysOrgEntity target = org(2L, 1L, "Current", "/root/2/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(scope(DataScope.ORG_AND_CHILDREN));
        when(orgMapper.selectById(2L)).thenReturn(target);
        when(orgMapper.selectByParentId(1L)).thenReturn(List.of());
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        OrgDetailResponse response = service.update(
                2L, new OrgUpdateRequest("Updated current", "1", 3, 1, "Unchanged parent"));

        ArgumentCaptor<UpdateWrapper<SysOrgEntity>> update = wrapperCaptor();
        verify(orgMapper).update(Mockito.isNull(), update.capture());
        Map<String, Object> values = setColumnValues(
                update.getValue().getSqlSet(), update.getValue().getParamNameValuePairs());
        assertThat(values)
                .containsEntry("parent_id", 1L)
                .containsEntry("name", "Updated current")
                .containsEntry("path", "/root/2/");
        assertThat(response.parentId()).isEqualTo("1");
        assertThat(response.path()).isEqualTo("/root/2/");
        verify(orgMapper, never()).selectById(1L);
        verify(orgMapper, never()).selectAll();
        verify(orgMapper, never()).updateById(any(SysOrgEntity.class));
        verify(transactionManager).commit(transaction);
    }

    @Test
    void updateAllowsOrgOnlyCurrentRootWithUnchangedNullParentWithoutDescendantRewrite() {
        SysOrgEntity target = org(2L, null, "Current root", "/root/", 1, 1, 0);
        SysOrgEntity descendant = org(3L, 2L, "Descendant", "/root/3/", 2, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenReturn(scope(DataScope.ORG_ONLY));
        when(orgMapper.selectById(2L)).thenReturn(target);
        when(orgMapper.selectAll()).thenReturn(List.of(target, descendant));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        OrgDetailResponse response = service.update(
                2L, new OrgUpdateRequest("Updated root", null, 3, 1, "Non-moving update"));

        ArgumentCaptor<UpdateWrapper<SysOrgEntity>> update = wrapperCaptor();
        verify(orgMapper).update(Mockito.isNull(), update.capture());
        Map<String, Object> values = setColumnValues(
                update.getValue().getSqlSet(), update.getValue().getParamNameValuePairs());
        assertThat(values)
                .containsEntry("parent_id", null)
                .containsEntry("name", "Updated root")
                .containsEntry("path", "/root/");
        assertThat(response.parentId()).isNull();
        assertThat(response.path()).isEqualTo("/root/");
        verify(orgMapper, never()).updateById(any(SysOrgEntity.class));
        verify(transactionManager).commit(transaction);
    }

    @Test
    void updateRejectsChangedNullParentOutsideDataScope() {
        SysOrgEntity target = org(2L, 1L, "Current", "/root/2/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenReturn(scope(DataScope.ORG_ONLY));
        when(orgMapper.selectById(2L)).thenReturn(target);

        assertThatThrownBy(() -> service.update(2L, new OrgUpdateRequest("Current", null, 1, 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(orgMapper, never()).update(any(), any(UpdateWrapper.class));
        verify(transactionManager, never()).getTransaction(any());
    }

    @Test
    void updateRejectsDisabledParentOutsideDataScopeBeforeDetailedValidation() {
        SysOrgEntity target = org(2L, 1L, "Current", "/root/2/", 1, 1, 0);
        SysOrgEntity disabledOutsideParent = org(9L, null, "Outside", "/outside/", 1, 0, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(scope(DataScope.ORG_AND_CHILDREN));
        when(orgMapper.selectById(2L)).thenReturn(target);
        when(orgMapper.selectById(9L)).thenReturn(disabledOutsideParent);

        assertThatThrownBy(() -> service.update(2L, new OrgUpdateRequest("Current", "9", 1, 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(orgMapper, never()).update(any(), any(UpdateWrapper.class));
        verify(transactionManager, never()).getTransaction(any());
    }

    @Test
    void updateRejectsNewParentOutsideDataScopeBeforeMutation() {
        SysOrgEntity target = org(2L, null, "Current", "/root/", 1, 1, 0);
        SysOrgEntity outsideParent = org(9L, null, "Outside", "/outside/", 1, 1, 0);
        when(dataScopeResolver.resolve(CURRENT_USER_ID))
                .thenReturn(scope(DataScope.ORG_AND_CHILDREN));
        when(orgMapper.selectById(2L)).thenReturn(target);
        when(orgMapper.selectById(9L)).thenReturn(outsideParent);

        assertThatThrownBy(() -> service.update(2L, new OrgUpdateRequest("Current", "9", 1, 1, null)))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(orgMapper, never()).update(any(), any(UpdateWrapper.class));
        verify(transactionManager, never()).getTransaction(any());
    }

    @Test
    void deleteRejectsBuiltInRootOutsideDataScopeAsDataNotFound() {
        when(dataScopeResolver.resolve(CURRENT_USER_ID)).thenReturn(scope(DataScope.ORG_ONLY));
        when(orgMapper.selectById(1L)).thenReturn(org(1L, null, "Root", "/1/", 1, 1, 0));

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOfSatisfying(BusinessException.class, exception -> {
                    assertThat(exception.getErrorCode().getCode()).isEqualTo("COMMON_0404");
                    assertThat(exception.getStatus()).isEqualTo(404);
                    assertThat(exception.getMessage()).isEqualTo("Data not found");
                });

        verify(orgMapper, never()).deleteById(1L);
    }

    @Test
    void deleteRejectsBuiltInRootOrganizationIdOne() {
        when(orgMapper.selectById(1L)).thenReturn(org(1L, null, "Root", "/1/", 1, 1, 0));

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Built-in root organization cannot be deleted");

        verify(orgMapper, never()).updateById(any(SysOrgEntity.class));
    }

    @Test
    void deleteRejectsActiveChildren() {
        SysOrgEntity target = org(2L, 1L, "Parent", "/1/2/", 2, 1, 0);
        SysOrgEntity child = org(3L, 2L, "Child", "/1/2/3/", 1, 1, 0);
        when(orgMapper.selectById(2L)).thenReturn(target);
        when(orgMapper.selectByParentId(2L)).thenReturn(List.of(child));

        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Organization has child records");

        verify(orgMapper, never()).updateById(any(SysOrgEntity.class));
    }

    @Test
    void deleteRejectsActiveUsers() {
        SysOrgEntity target = org(2L, 1L, "Target", "/1/2/", 2, 1, 0);
        when(orgMapper.selectById(2L)).thenReturn(target);
        when(orgMapper.selectByParentId(2L)).thenReturn(List.of());
        when(orgMapper.countActiveUsers(2L)).thenReturn(1L);

        assertThatThrownBy(() -> service.delete(2L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Organization has active user records");

        verify(orgMapper, never()).updateById(any(SysOrgEntity.class));
    }

    @Test
    void logicalDeleteSucceedsForUnusedCustomOrganization() {
        SysOrgEntity target = org(2L, 1L, "Target", "/1/2/", 2, 1, 0);
        when(orgMapper.selectById(2L)).thenReturn(target);
        when(orgMapper.selectByParentId(2L)).thenReturn(List.of());
        when(orgMapper.countActiveUsers(2L)).thenReturn(0L);

        service.delete(2L);

        verify(orgMapper).deleteById(2L);
        verify(orgMapper, never()).updateById(any(SysOrgEntity.class));
    }

    @Test
    void controllerContractsUseStringApiIdsAndExactSeededPermissions() throws Exception {
        assertThat(OrganizationController.class.getAnnotation(RestController.class)).isNotNull();
        assertThat(OrganizationController.class.getAnnotation(RequestMapping.class).value())
                .containsExactly("/api/system");

        Method listMethod = OrganizationController.class.getMethod("list");
        GetMapping listMapping = listMethod.getAnnotation(GetMapping.class);
        assertThat(listMapping.value()).containsExactly("/orgs");
        assertThat(listMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:org:list')");
        assertThat(listMethod.getGenericReturnType()).isInstanceOf(ParameterizedType.class);
        ParameterizedType listResult = (ParameterizedType) listMethod.getGenericReturnType();
        assertThat(listResult.getRawType()).isEqualTo(Result.class);
        assertThat(listResult.getActualTypeArguments()[0].getTypeName())
                .isEqualTo("java.util.List<com.meridian.modules.system.organization.dto.OrgTreeResponse>");

        Method createMethod = OrganizationController.class.getMethod("create", OrgCreateRequest.class);
        PostMapping createMapping = createMethod.getAnnotation(PostMapping.class);
        assertThat(createMapping.value()).containsExactly("/orgs");
        assertThat(createMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:org:create')");
        assertResultDataType(createMethod.getGenericReturnType(), OrgDetailResponse.class);
        assertThat(createMethod.getParameters()[0].getAnnotation(RequestBody.class)).isNotNull();

        Method updateMethod = OrganizationController.class.getMethod(
                "update", Long.class, OrgUpdateRequest.class);
        PutMapping updateMapping = updateMethod.getAnnotation(PutMapping.class);
        assertThat(updateMapping.value()).containsExactly("/orgs/{id}");
        assertThat(updateMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:org:update')");
        assertResultDataType(updateMethod.getGenericReturnType(), OrgDetailResponse.class);
        assertThat(updateMethod.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();
        assertThat(updateMethod.getParameters()[1].getAnnotation(RequestBody.class)).isNotNull();

        Method deleteMethod = OrganizationController.class.getMethod("delete", Long.class);
        DeleteMapping deleteMapping = deleteMethod.getAnnotation(DeleteMapping.class);
        assertThat(deleteMapping.value()).containsExactly("/orgs/{id}");
        assertThat(deleteMethod.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasAuthority('PERMISSION_system:org:delete')");
        assertThat(deleteMethod.getGenericReturnType().getTypeName())
                .isEqualTo("com.meridian.platform.core.result.Result<java.lang.Void>");
        assertThat(deleteMethod.getParameters()[0].getAnnotation(PathVariable.class)).isNotNull();

        assertThat(OrgTreeResponse.class.getRecordComponents())
                .extracting(item -> item.getName() + ":" + item.getType().getSimpleName())
                .containsExactly(
                        "id:String", "parentId:String", "name:String", "path:String",
                        "sort:Integer", "status:Integer", "children:List"
                );
        assertThat(OrgCreateRequest.class.getRecordComponents())
                .extracting(item -> item.getName() + ":" + item.getType().getSimpleName())
                .containsExactly(
                        "name:String", "parentId:String", "sort:Integer",
                        "status:Integer", "remark:String"
                );
        assertThat(OrgUpdateRequest.class.getRecordComponents())
                .extracting(item -> item.getName() + ":" + item.getType().getSimpleName())
                .containsExactly(
                        "name:String", "parentId:String", "sort:Integer",
                        "status:Integer", "remark:String"
                );
        assertThat(OrgDetailResponse.class.getRecordComponents())
                .extracting(item -> item.getName() + ":" + item.getType().getSimpleName())
                .containsExactly(
                        "id:String", "parentId:String", "name:String", "path:String",
                        "sort:Integer", "status:Integer", "remark:String"
                );
    }

    private void assertResultDataType(java.lang.reflect.Type returnType, Class<?> dataType) {
        ParameterizedType resultType = (ParameterizedType) returnType;
        assertThat(resultType.getRawType()).isEqualTo(Result.class);
        assertThat(resultType.getActualTypeArguments()).containsExactly(dataType);
    }

    @SuppressWarnings("unchecked")
    private ArgumentCaptor<UpdateWrapper<SysOrgEntity>> wrapperCaptor() {
        return ArgumentCaptor.forClass((Class) UpdateWrapper.class);
    }

    private void assertWrapperUpdates(UpdateWrapper<SysOrgEntity> wrapper, Long expectedId) {
        assertThat(wrapper.getSqlSet()).isNotBlank();
        Map<String, Object> values = setColumnValues(wrapper.getSqlSet(), wrapper.getParamNameValuePairs());
        assertThat(values).containsKeys("parent_id", "name", "path", "sort", "status", "remark");
        assertThat(conditionColumnValue(wrapper.getSqlSegment(), "id", wrapper.getParamNameValuePairs()))
                .isEqualTo(expectedId);
    }

    private Object conditionColumnValue(
            String sqlSegment,
            String column,
            Map<String, Object> parameters
    ) {
        Pattern placeholder = Pattern.compile(
                "(?:^|[(\\s])" + column + "\\s*=\\s*#\\{ew\\.paramNameValuePairs\\.([^}]+)}"
        );
        Matcher matcher = placeholder.matcher(sqlSegment);
        if (!matcher.find()) {
            throw new AssertionError("Expected " + column + " condition in: " + sqlSegment);
        }
        return parameters.get(matcher.group(1));
    }

    private Map<String, Object> setColumnValues(
            String sqlSet,
            Map<String, Object> parameters
    ) {
        Pattern placeholder = Pattern.compile("([a-z_]+)=#\\{ew\\.paramNameValuePairs\\.([^}]+)}");
        Map<String, Object> values = new java.util.LinkedHashMap<>();
        Matcher matcher = placeholder.matcher(sqlSet);
        while (matcher.find()) {
            values.put(matcher.group(1), parameters.get(matcher.group(2)));
        }
        return values;
    }

    private DataScopeContext scope(DataScope dataScope) {
        return new DataScopeContext(CURRENT_USER_ID, 2L, "/root/", dataScope);
    }

    private void currentUser(Long userId) {
        SecurityContextHolder.getContext().setAuthentication(new MeridianAuthenticationToken(
                new CurrentPrincipal(userId, "current"), List.of()));
    }

    private SysOrgEntity org(
            Long id, Long parentId, String name, String path,
            Integer sort, Integer status, Integer deleted
    ) {
        SysOrgEntity entity = new SysOrgEntity();
        entity.setId(id);
        entity.setParentId(parentId);
        entity.setName(name);
        entity.setPath(path);
        entity.setSort(sort);
        entity.setStatus(status);
        entity.setDeleted(deleted);
        return entity;
    }
}
