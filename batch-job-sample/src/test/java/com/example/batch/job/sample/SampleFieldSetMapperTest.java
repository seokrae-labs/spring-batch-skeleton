package com.example.batch.job.sample;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.batch.infrastructure.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.infrastructure.item.file.transform.FieldSet;
import org.springframework.batch.infrastructure.item.file.transform.IncorrectTokenCountException;

class SampleFieldSetMapperTest {
  private static final LocalDate TARGET_DATE = LocalDate.of(2026, 11, 25);

  private final DelimitedLineTokenizer tokenizer = SampleJobConfig.buildSampleRecordTokenizer();
  private final SampleFieldSetMapper mapper = new SampleFieldSetMapper(TARGET_DATE);

  @Test
  @DisplayName("한 줄의 키와 금액을 대상일이 붙은 SampleRecord로 바꾼다")
  void mapsLine() {
    FieldSet fieldSet = tokenizer.tokenize("item-한글,1200");

    SampleRecord record = mapper.mapFieldSet(fieldSet);

    assertThat(record).isEqualTo(new SampleRecord(TARGET_DATE, "item-한글", 1200L));
  }

  @Test
  @DisplayName("금액이 숫자가 아니면 예외를 던진다")
  void rejectsNonNumericAmount() {
    FieldSet fieldSet = tokenizer.tokenize("item-1,abc");

    assertThatThrownBy(() -> mapper.mapFieldSet(fieldSet))
        .isInstanceOf(NumberFormatException.class);
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"item-1", "item-1,1200,extra"})
  @DisplayName("컬럼 수가 다른 줄은 거부한다")
  void rejectsWrongColumnCount(String line) {
    assertThatThrownBy(() -> tokenizer.tokenize(line))
        .isInstanceOf(IncorrectTokenCountException.class);
  }
}
