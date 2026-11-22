package com.meridian.platform.core.result;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PageResultTest {
    @Test
    void ofCreatesStablePaginationShape() {
        PageResult<String> result = PageResult.of(List.of("a", "b"), 11, 1, 2);
        assertThat(result.getRecords()).containsExactly("a", "b");
        assertThat(result.getTotal()).isEqualTo(11);
        assertThat(result.getPage()).isEqualTo(1);
        assertThat(result.getSize()).isEqualTo(2);
    }
}
