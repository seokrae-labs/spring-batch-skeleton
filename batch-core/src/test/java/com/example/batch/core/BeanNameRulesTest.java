package com.example.batch.core;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

class BeanNameRulesTest {

  @Test
  @DisplayName("빈 이름이 겹치지 않으면 통과한다")
  void acceptsUniqueNames() {
    assertThatCode(() -> BeanNameRules.assertNoDuplicateBeanNames(BatchConfig.class))
        .doesNotThrowAnyException();
  }

  @Test
  @DisplayName("두 설정 클래스가 같은 이름의 빈을 정의하면 실패한다")
  void rejectsDuplicateNames() {
    assertThatThrownBy(() -> BeanNameRules.assertNoDuplicateBeanNames(DuplicateGroup.class))
        .isInstanceOf(AssertionError.class)
        .hasMessageContaining("'csvReader'");
  }

  @Import({FirstJobConfig.class, SecondJobConfig.class})
  static class DuplicateGroup {
  }

  @Configuration
  static class FirstJobConfig {
    @Bean
    String csvReader() {
      return "first";
    }
  }

  @Configuration
  static class SecondJobConfig {
    @Bean
    String csvReader() {
      return "second";
    }
  }
}
