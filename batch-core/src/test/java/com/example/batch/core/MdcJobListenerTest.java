package com.example.batch.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;

@SpringJUnitConfig(MdcJobListenerTest.ProbeJobConfig.class)
class MdcJobListenerTest {

  @Test
  @DisplayName("잡의 스텝과 리스너가 남기는 로그에 잡 이름과 실행 ID가 붙고, 잡이 끝나면 지워진다")
  void putsIdentifiersInMdcWhileJobRuns(
      @Autowired JobOperator jobOperator, @Autowired Job probeJob, @Autowired @Qualifier("seen") Map<String, String> seen)
      throws Exception {
    JobExecution execution = jobOperator.start(probeJob, new JobParameters());

    assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
    String expected = "probeJob:" + execution.getId();
    assertThat(seen).containsExactly(
        Map.entry("beforeJob", expected), Map.entry("step", expected), Map.entry("afterJob", expected));
    assertThat(MDC.get(MdcJobListener.JOB_NAME)).isNull();
    assertThat(MDC.get(MdcJobListener.JOB_EXECUTION_ID)).isNull();
  }

  @Configuration
  @Import(BatchConfig.class)
  static class ProbeJobConfig {

    @Bean
    Map<String, String> seen() {
      return new LinkedHashMap<>();
    }

    @Bean
    Job probeJob(
        JobRepository jobRepository,
        @Qualifier("jobMetaTransactionManager") PlatformTransactionManager transactionManager,
        @Qualifier("seen") Map<String, String> seen) {
      var step = new StepBuilder("probeStep", jobRepository)
          .tasklet((contribution, chunkContext) -> {
            seen.put("step", currentIdentifiers());
            return RepeatStatus.FINISHED;
          }, transactionManager)
          .build();
      return new JobBuilder("probeJob", jobRepository)
          .listener(new JobExecutionListener() {
            @Override
            public void beforeJob(JobExecution jobExecution) {
              seen.put("beforeJob", currentIdentifiers());
            }

            @Override
            public void afterJob(JobExecution jobExecution) {
              seen.put("afterJob", currentIdentifiers());
            }
          })
          .start(step)
          .build();
    }

    private static String currentIdentifiers() {
      return MDC.get(MdcJobListener.JOB_NAME) + ":" + MDC.get(MdcJobListener.JOB_EXECUTION_ID);
    }
  }
}
