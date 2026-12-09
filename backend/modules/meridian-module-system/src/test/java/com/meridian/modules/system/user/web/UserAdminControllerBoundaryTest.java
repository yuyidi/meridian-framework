package com.meridian.modules.system.user.web;

import com.meridian.modules.system.user.dto.UserCreateRequest;
import com.meridian.modules.system.user.dto.UserDetailResponse;
import com.meridian.modules.system.user.dto.UserPageRequest;
import com.meridian.modules.system.user.dto.UserPageResponse;
import com.meridian.modules.system.user.dto.UserResetPasswordRequest;
import com.meridian.modules.system.user.dto.UserRoleAssignRequest;
import com.meridian.modules.system.user.dto.UserRolesResponse;
import com.meridian.modules.system.user.dto.UserStatusRequest;
import com.meridian.modules.system.user.dto.UserUpdateRequest;
import com.meridian.modules.system.user.service.UserAdminCommandService;
import com.meridian.modules.system.user.service.UserAdminQueryService;
import com.meridian.modules.system.user.service.UserRoleAssignmentService;
import com.meridian.platform.core.result.PageResult;
import com.meridian.platform.core.result.Result;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserAdminControllerBoundaryTest {
    private UserAdminQueryService queryService;
    private UserAdminCommandService commandService;
    private UserRoleAssignmentService roleAssignmentService;
    private UserAdminController controller;

    @BeforeEach
    void setUp() {
        queryService = Mockito.mock(UserAdminQueryService.class);
        commandService = Mockito.mock(UserAdminCommandService.class);
        roleAssignmentService = Mockito.mock(UserRoleAssignmentService.class);
        controller = new UserAdminController(queryService, commandService, roleAssignmentService);
    }

    @Test
    void controllerDelegatesEachEndpointToItsOwningServiceBoundary() {
        UserPageRequest pageRequest = new UserPageRequest("alice", 1, 1L, 20L);
        UserPageResponse pageResponse = new UserPageResponse(
                "60",
                "alice",
                "Alice",
                "a***@example.com",
                "138****0000",
                "7",
                1,
                null
        );
        PageResult<UserPageResponse> pageResult = PageResult.of(List.of(pageResponse), 1, 1, 20);
        UserDetailResponse detailResponse = new UserDetailResponse(
                "60",
                "alice",
                "Alice",
                "a***@example.com",
                "138****0000",
                "7",
                "Operations",
                1,
                List.of("2"),
                List.of("Operator"),
                null,
                null,
                null
        );
        UserRolesResponse rolesResponse = new UserRolesResponse("60", List.of("2"));
        UserCreateRequest createRequest = new UserCreateRequest(
                "alice",
                "Alice",
                "strong-password",
                "alice@example.com",
                "13800000000",
                "7",
                Set.of("2"),
                1,
                null
        );
        UserUpdateRequest updateRequest = new UserUpdateRequest(
                "Alice",
                "alice@example.com",
                "13800000000",
                "7",
                Set.of("2"),
                null
        );
        UserStatusRequest statusRequest = new UserStatusRequest(0);
        UserResetPasswordRequest resetRequest = new UserResetPasswordRequest("replacement-password");
        UserRoleAssignRequest assignRequest = new UserRoleAssignRequest(Set.of("2"));
        when(queryService.pageUsers(pageRequest)).thenReturn(pageResult);
        when(queryService.detail(60L)).thenReturn(detailResponse);
        when(queryService.getUserRoles(60L)).thenReturn(rolesResponse);
        when(commandService.create(createRequest)).thenReturn(detailResponse);
        when(commandService.update(60L, updateRequest)).thenReturn(detailResponse);

        Result<PageResult<UserPageResponse>> page = controller.pageUsers(pageRequest);
        Result<UserRolesResponse> roles = controller.getUserRoles(60L);
        Result<UserDetailResponse> detail = controller.detail(60L);
        Result<UserDetailResponse> created = controller.create(createRequest);
        Result<UserDetailResponse> updated = controller.update(60L, updateRequest);
        Result<Void> deleted = controller.delete(60L);
        Result<Void> statusChanged = controller.changeStatus(60L, statusRequest);
        Result<Void> passwordReset = controller.resetPassword(60L, resetRequest);
        Result<Void> rolesAssigned = controller.assignUserRoles(60L, assignRequest);

        assertThat(page.getData()).isEqualTo(pageResult);
        assertThat(roles.getData()).isEqualTo(rolesResponse);
        assertThat(detail.getData()).isEqualTo(detailResponse);
        assertThat(created.getData()).isEqualTo(detailResponse);
        assertThat(updated.getData()).isEqualTo(detailResponse);
        assertThat(deleted.getData()).isNull();
        assertThat(statusChanged.getData()).isNull();
        assertThat(passwordReset.getData()).isNull();
        assertThat(rolesAssigned.getData()).isNull();
        verify(queryService).pageUsers(pageRequest);
        verify(queryService).getUserRoles(60L);
        verify(queryService).detail(60L);
        verify(commandService).create(createRequest);
        verify(commandService).update(60L, updateRequest);
        verify(commandService).delete(60L);
        verify(commandService).changeStatus(60L, statusRequest);
        verify(commandService).resetPassword(60L, resetRequest);
        verify(roleAssignmentService).assignUserRoles(60L, assignRequest);
    }
}
