package com.meridian.modules.system.shared.service;

import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.platform.security.user.AuthUser;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class SystemAuthUserLoaderTest {

    @Test
    void activeUserMapsToSecurityAuthUser() {
        SysUserMapper mapper = Mockito.mock(SysUserMapper.class);
        Mockito.when(mapper.selectActiveOrDisabledByUsername("admin"))
                .thenReturn(user(1));

        SystemAuthUserLoader loader = new SystemAuthUserLoader(mapper);

        Optional<AuthUser> result = loader.findByUsername("admin");

        assertThat(result).isPresent();
        assertThat(result.orElseThrow().id()).isEqualTo(1L);
        assertThat(result.orElseThrow().username()).isEqualTo("admin");
        assertThat(result.orElseThrow().enabled()).isTrue();
    }

    @Test
    void findActiveByIdRejectsDisabledUser() {
        SysUserMapper mapper = Mockito.mock(SysUserMapper.class);
        SysUserEntity disabled = user(1);
        disabled.setStatus(0);
        Mockito.when(mapper.selectAnyStatusById(1L)).thenReturn(disabled);

        assertThat(new SystemAuthUserLoader(mapper).findActiveById(1L)).isEmpty();
    }

    private SysUserEntity user(long id) {
        SysUserEntity entity = new SysUserEntity();
        entity.setId(id);
        entity.setUsername("admin");
        entity.setPasswordHash("hash");
        entity.setNickname("Administrator");
        entity.setStatus(1);
        return entity;
    }
}
