package com.example.demo;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

import com.example.demo.service.UserService;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(locations = "classpath:application-test.properties", properties = {
    "spring.datasource.url=jdbc:h2:mem:legacy;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER",
    "spring.sql.init.schema-locations=classpath:legacy-user.sql,classpath:db/init-database.sql"
})
class LegacyAccountsTest {
    @Autowired UserService users;

    @Test
    void duplicateLegacyPhoneIsNeitherALoginNorAvailableForRegistration() {
        assertThat(users.getByUsername("first")).isNotNull();
        assertThat(users.getByUsername("second")).isNotNull();
        assertThat(users.getByPhone("13900000001")).isNull();
        assertThatThrownBy(() -> users.createUser("third", "example-password", "13900000001", "USER"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("已被使用");
        assertThat(users.count()).isEqualTo(2);
    }
}
