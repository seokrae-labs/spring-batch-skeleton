package com.example.batch.launcher.cli;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.job.Job;
import org.springframework.boot.SpringApplication;

class CliLauncherApplicationTest {

  @Test
  @DisplayName("연결한 모든 잡 그룹과 함께 런처가 시작한다")
  void startsWithEveryJobGroup() {
    try (var context = SpringApplication.run(CliLauncherApplication.class)) {
      assertThat(context.getBeansOfType(Job.class)).isNotEmpty();
    }
  }
}
