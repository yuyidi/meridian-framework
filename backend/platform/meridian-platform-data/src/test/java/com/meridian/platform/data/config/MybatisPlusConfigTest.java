package com.meridian.platform.data.config;

import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MybatisPlusConfigTest {
    @Test
    void paginationInterceptorIsCreatedForMysql() {
        assertThat(new MybatisPlusConfig().meridianPaginationInterceptor()).isNotNull();
    }
}
