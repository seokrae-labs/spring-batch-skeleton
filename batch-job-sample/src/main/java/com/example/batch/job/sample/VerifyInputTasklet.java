package com.example.batch.job.sample;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.springframework.batch.core.scope.context.ChunkContext;
import org.springframework.batch.core.step.StepContribution;
import org.springframework.batch.core.step.tasklet.Tasklet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;

public class VerifyInputTasklet implements Tasklet {
  private final Path inputFile;

  public VerifyInputTasklet(Path inputFile) {
    this.inputFile = inputFile;
  }

  @Override
  public RepeatStatus execute(StepContribution contribution, ChunkContext chunkContext) throws IOException {
    if (!Files.isRegularFile(inputFile)) {
      throw new IllegalStateException("Input file does not exist: " + inputFile);
    }
    try (Stream<String> lines = Files.lines(inputFile, StandardCharsets.UTF_8)) {
      if (lines.allMatch(String::isBlank)) {
        throw new IllegalStateException("Input file is empty: " + inputFile);
      }
    }
    return RepeatStatus.FINISHED;
  }
}
