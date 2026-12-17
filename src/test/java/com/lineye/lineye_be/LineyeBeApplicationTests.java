package com.lineye.lineye_be;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class LineyeBeApplicationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
    }

    @Test
    void 스키마가_적용되고_연결_시간대가_한국_시간이다() {
        Integer machineCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM machine", Integer.class);
        String timeZone = jdbcTemplate.queryForObject("SELECT @@session.time_zone", String.class);

        assertThat(machineCount).isEqualTo(8);
        assertThat(timeZone).isEqualTo("+09:00");
    }

}