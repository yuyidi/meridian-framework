package com.meridian.modules.system.user.initialization;

import com.meridian.modules.system.shared.entity.SysUserEntity;
import com.meridian.modules.system.user.entity.SysUserRoleEntity;
import com.meridian.modules.system.shared.mapper.SysUserMapper;
import com.meridian.modules.system.user.mapper.SysUserRoleMapper;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;

@Configuration
@ConditionalOnProperty(prefix = "meridian.security.initial-admin", name = "enabled", havingValue = "true")
public class InitialAdminInitializer {

    @Bean
    ApplicationRunner initialAdminRunner(
            SysUserMapper userMapper,
            SysUserRoleMapper userRoleMapper,
            PasswordEncoder passwordEncoder,
            TransactionTemplate transactionTemplate,
            @Value("${meridian.security.initial-admin.username}") String username,
            @Value("${meridian.security.initial-admin.password}") String password
    ) {
        return args -> transactionTemplate.executeWithoutResult(
                status -> initialize(userMapper, userRoleMapper, passwordEncoder, username, password)
        );
    }

    void initialize(
            SysUserMapper userMapper,
            SysUserRoleMapper userRoleMapper,
            PasswordEncoder encoder,
            String username,
            String password
    ) {
        validate(username, password);
        if (userMapper.countActiveRecords() > 0) {
            return;
        }

        SysUserEntity user = new SysUserEntity();
        user.setUsername(username);
        user.setPasswordHash(encoder.encode(password));
        user.setNickname("System Administrator");
        user.setOrgId(1L);
        user.setStatus(1);
        user.setCreatedAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.insert(user);

        SysUserRoleEntity link = new SysUserRoleEntity();
        link.setUserId(user.getId());
        link.setRoleId(1L);
        link.setCreatedAt(LocalDateTime.now());
        userRoleMapper.insert(link);
    }

    private void validate(String username, String password) {
        if (password == null || password.isBlank() || password.length() < 8) {
            throw new IllegalStateException("Initial admin password must be at least 8 characters");
        }
        if (password.equals(username)) {
            throw new IllegalStateException("Initial admin password must differ from username");
        }
    }
}
