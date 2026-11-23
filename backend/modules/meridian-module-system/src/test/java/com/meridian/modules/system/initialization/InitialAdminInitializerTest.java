package com.meridian.modules.system.initialization;

import com.meridian.modules.system.entity.SysUserEntity;
import com.meridian.modules.system.entity.SysUserRoleEntity;
import com.meridian.modules.system.mapper.SysUserMapper;
import com.meridian.modules.system.mapper.SysUserRoleMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class InitialAdminInitializerTest {

    private static final String TEST_INITIAL_PASSWORD = "test-initial-password";
    private static final String TEST_USERNAME = "initializer-admin";

    private final SysUserMapper userMapper = Mockito.mock(SysUserMapper.class);
    private final SysUserRoleMapper userRoleMapper = Mockito.mock(SysUserRoleMapper.class);
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Test
    void disabledInitializerCreatesNoRunnerAndPerformsNoInserts() {
        new ApplicationContextRunner()
                .withBean(SysUserMapper.class, () -> userMapper)
                .withBean(SysUserRoleMapper.class, () -> userRoleMapper)
                .withBean(PasswordEncoder.class, () -> passwordEncoder)
                .withUserConfiguration(InitialAdminInitializer.class)
                .withPropertyValues(
                        "meridian.security.initial-admin.enabled=false",
                        "meridian.security.initial-admin.username=" + TEST_USERNAME,
                        "meridian.security.initial-admin.password=" + TEST_INITIAL_PASSWORD
                )
                .run(context -> {
                    assertThat(context).doesNotHaveBean(ApplicationRunner.class);
                    verifyNoInteractions(userMapper, userRoleMapper);
                });
    }

    @Test
    void enabledInitializerDoesNothingWhenUsersExist() {
        when(userMapper.countActiveRecords()).thenReturn(1L);

        new InitialAdminInitializer().initialize(
                userMapper, userRoleMapper, passwordEncoder, TEST_USERNAME, TEST_INITIAL_PASSWORD);

        verify(userMapper).countActiveRecords();
        verifyNoMoreInteractions(userMapper);
        verifyNoInteractions(userRoleMapper);
    }

    @Test
    void enabledInitializerInsertsEnabledSuperAdminUserAndRoleLink() {
        when(userMapper.countActiveRecords()).thenReturn(0L);
        doAnswer(invocation -> {
            SysUserEntity user = invocation.getArgument(0);
            user.setId(42L);
            return 1;
        }).when(userMapper).insert(any(SysUserEntity.class));

        new InitialAdminInitializer().initialize(
                userMapper, userRoleMapper, passwordEncoder, TEST_USERNAME, TEST_INITIAL_PASSWORD);

        ArgumentCaptor<SysUserEntity> userCaptor = ArgumentCaptor.forClass(SysUserEntity.class);
        ArgumentCaptor<SysUserRoleEntity> roleCaptor = ArgumentCaptor.forClass(SysUserRoleEntity.class);
        verify(userMapper).insert(userCaptor.capture());
        verify(userRoleMapper).insert(roleCaptor.capture());

        SysUserEntity user = userCaptor.getValue();
        assertThat(user.getUsername()).isEqualTo(TEST_USERNAME);
        assertThat(user.getPasswordHash()).isNotBlank();
        assertThat(passwordEncoder.matches(TEST_INITIAL_PASSWORD, user.getPasswordHash())).isTrue();
        assertThat(user.getNickname()).isEqualTo("System Administrator");
        assertThat(user.getOrgId()).isEqualTo(1L);
        assertThat(user.getStatus()).isEqualTo(1);
        assertThat(user.getCreatedAt()).isNotNull();
        assertThat(user.getUpdatedAt()).isNotNull();

        SysUserRoleEntity userRole = roleCaptor.getValue();
        assertThat(userRole.getUserId()).isEqualTo(user.getId());
        assertThat(userRole.getRoleId()).isEqualTo(1L);
        assertThat(userRole.getCreatedAt()).isNotNull();
    }

    @Test
    void enabledInitializerRejectsBlankPassword() {
        assertThatThrownBy(() -> new InitialAdminInitializer().initialize(
                userMapper, userRoleMapper, passwordEncoder, TEST_USERNAME, ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Initial admin password must be at least 8 characters");

        verifyNoInteractions(userMapper, userRoleMapper);
    }

    @Test
    void enabledInitializerRejectsShortPassword() {
        assertThatThrownBy(() -> new InitialAdminInitializer().initialize(
                userMapper, userRoleMapper, passwordEncoder, TEST_USERNAME, "short"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Initial admin password must be at least 8 characters");

        verifyNoInteractions(userMapper, userRoleMapper);
    }

    @Test
    void enabledInitializerRejectsPasswordEqualToUsername() {
        assertThatThrownBy(() -> new InitialAdminInitializer().initialize(
                userMapper, userRoleMapper, passwordEncoder, TEST_USERNAME, TEST_USERNAME))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Initial admin password must differ from username");

        verifyNoInteractions(userMapper, userRoleMapper);
    }
}
