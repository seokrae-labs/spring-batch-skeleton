# Spring Batch Skeleton

Spring Batch 6와 Spring Boot 4로 만든 멀티 모듈 배치 템플릿입니다.
잡 메타 DB와 업무 DB를 분리한 구성, 재시작에 안전한 샘플 잡, AI 코딩 에이전트용 지침(`AGENTS.md`)과 검증 훅을 담고 있습니다.

GitHub에서 **Use this template**으로 새 저장소를 만들어 시작하세요.

## 요구 사항

| 항목 | 버전이 정해지는 곳 |
|---|---|
| JDK | 25 (빌드와 실행 모두) |
| Spring Boot | `gradle/libs.versions.toml` |
| Spring Batch, Spring Framework 등 | Spring Boot BOM이 정함 |
| Gradle | `gradle/wrapper/gradle-wrapper.properties` (wrapper 포함) |
| jq | 훅 스크립트 `check-java.sh`에서 사용 (선택) |

버전은 Dependabot이 매주 확인해 PR로 올립니다. 릴리즈마다 그 시점의 버전은 릴리즈 노트에 적습니다. 지금 쓰는 버전은 이렇게 확인합니다.

```bash
grep spring-boot gradle/libs.versions.toml
grep distributionUrl gradle/wrapper/gradle-wrapper.properties
./gradlew -q :batch-core:dependencyInsight --dependency spring-batch-core --configuration runtimeClasspath
```

- 로컬에 JDK 25가 없으면 Gradle이 foojay toolchain resolver로 내려받습니다.
- 25로 컴파일한 클래스는 더 낮은 JDK에서 실행되지 않습니다. 실행 서버의 JDK도 25 이상이어야 합니다.

## 디렉터리 구조

```
.
├── batch-core/                    # 배치 인프라, 잡 메타 DB
├── batch-db-main/                 # 업무 DB
├── batch-job-sample/              # 샘플 잡 그룹 (CSV 파일 → 업무 DB)
├── batch-launcher-cli/            # Spring Boot 실행 jar
├── buildSrc/                      # 모든 모듈 공통 빌드 설정 (아래 설명)
├── gradle/libs.versions.toml      # Spring Boot 버전 (한 곳에서만 관리, Dependabot이 갱신)
├── gradlew, gradle/wrapper/       # Gradle wrapper (배포 파일 체크섬 고정)
├── settings.gradle                # 모듈 목록과 모듈 이름 검사, JDK 자동 설치(foojay) 플러그인
├── scripts/                       # 훅 스크립트와 CI 검사 스크립트 (아래 "빌드가 강제하는 규칙")
├── AGENTS.md                      # AI 코딩 에이전트 지침
├── .claude/settings.json          # Claude Code 훅 등록 (로직은 scripts/)
├── .github/workflows/build.yml    # CI: 빌드, 스모크 테스트, 훅과 규칙 테스트, ShellCheck, JDK 자동 설치, 검사 파일 변경 표시
├── .github/dependabot.yml         # 매주 Gradle 의존성, wrapper, GitHub Actions 업데이트 PR
├── .gitattributes                 # 줄바꿈 고정 (gradlew는 LF, gradlew.bat은 CRLF 그대로 저장)
└── LICENSE                        # MIT
```

### 모듈 이름 규칙

모듈 이름은 `batch-<역할>-<이름>` 형식입니다. 역할 접두사의 알파벳 순서가 의존 순서(아래층 → 위층)와 같아서, 폴더 목록과 IDE에서 모듈이 아래층부터 차례로 놓입니다.

| 순서 | 역할 | 모듈 이름 | 빌드 플러그인 | 예 | 의존할 수 있는 모듈 |
|---|---|---|---|---|---|
| 1 | 배치 인프라 | `batch-core` | `batch.core` | `batch-core` (하나만 둠) | 없음 |
| 2 | 업무 DB | `batch-db-<이름>` | `batch.db` | `batch-db-main`, `batch-db-order` | 없음 |
| 3 | 잡 그룹 | `batch-job-<이름>` | `batch.job` | `batch-job-sample`, `batch-job-report` | `batch-core`, 쓰는 `batch-db-*` |
| 4 | 실행 모듈 | `batch-launcher-<이름>` | `batch.launcher` | `batch-launcher-cli`, `batch-launcher-web` | `batch-job-*` |

이 규칙은 빌드가 검사합니다. 어기면 `./gradlew` 명령이 설정 단계에서 실패합니다(아래 "빌드가 강제하는 규칙").

모듈 안의 이름도 같은 규칙을 따릅니다.

| 대상 | 규칙 | 예 |
|---|---|---|
| 패키지 | `com.example.batch.<역할>.<이름>` | `...batch.core`, `...batch.db.main`, `...batch.job.sample`, `...batch.launcher.cli` |
| 속성 파일과 키 | `<역할>-<이름>.properties`, `<역할>-<이름>.*` | `db-main.properties`, `db-main.jdbc-url` (`batch-core`는 `core.properties`, `core.*`) |
| 업무 DB 설정 | `<Name>DbConfig`, 빈 `<name>DataSource`, `<name>TransactionManager` | `MainDbConfig`, `mainDataSource` |
| 잡 그룹 | `<Name>JobGroup`, `<Name>JobGroupBootstrap` | `SampleJobGroup` |
| 실행 모듈 | `<Name>LauncherApplication` | `CliLauncherApplication` |

### 모듈별 파일

**`batch-core`**: 모든 잡 그룹이 쓰는 배치 인프라입니다. 업무 DB는 알지 못합니다.

```
batch-core/src/main/
├── java/com/example/batch/core/
│   ├── BatchConfig.java           # @EnableBatchProcessing, 잡 메타 DB 데이터 소스와 트랜잭션 관리자, JobRegistry
│   ├── JobService.java            # 잡 이름과 파라미터로 잡을 실행 (batch-launcher-cli가 사용)
│   ├── JobRunResult.java          # 실행 ID와 종료 코드
│   ├── MdcJobListener.java        # 로그에 잡 이름과 잡 실행 ID를 붙임 (BatchConfig가 모든 잡에 등록)
│   └── UnknownJobException.java   # 등록되지 않은 잡 이름
└── resources/
    ├── core.properties            # 잡 메타 DB 접속 정보, 스키마 초기화 여부
    └── logback.xml                # 두 실행 경로가 함께 쓰는 로그 설정

batch-core/src/testFixtures/java/com/example/batch/core/
├── BeanNameRules.java             # 잡 그룹 테스트가 쓰는 검사: 빈 이름이 겹치지 않는가
└── StepTransactionRules.java      # 잡 그룹 테스트가 쓰는 검사: 모든 스텝이 업무 DB 트랜잭션으로 실행되는가
```

**`batch-db-main`**: 업무 DB 하나의 접속 설정입니다. 업무 DB가 늘면 이 모듈을 복사해 하나 더 만듭니다.

```
batch-db-main/src/main/
├── java/com/example/batch/db/main/
│   └── MainDbConfig.java          # mainDataSource, mainTransactionManager
└── resources/
    ├── db-main.properties         # 업무 DB 접속 정보, 스키마 초기화 여부
    └── db-main-schema-local.sql   # 로컬과 테스트용 샘플 테이블
```

**`batch-job-sample`**: 샘플 잡 그룹입니다. 새 잡 그룹은 이 모듈을 복사해 만듭니다.

```
batch-job-sample/src/
├── main/java/com/example/batch/job/sample/
│   ├── SampleJobGroup.java            # 이 그룹의 잡 설정과 업무 DB 설정을 @Import
│   ├── SampleJobGroupBootstrap.java   # 배치 인프라 + 그룹 = 실행 컨텍스트 (CLI 실행, 잡 테스트의 진입점)
│   ├── SampleJobConfig.java           # sampleJob: verifyInputStep → clearTargetDateStep → loadSampleRecordStep
│   ├── VerifyInputTasklet.java        # 입력 파일이 없거나 비어 있으면 실패 (재시작 때도 다시 실행)
│   ├── ClearTargetDateTasklet.java    # 대상일 데이터 삭제, 건수는 WRITE_COUNT에 기록 (재시작 때도 다시 실행)
│   ├── SampleFieldSetMapper.java      # CSV 한 줄(itemKey, amount) → SampleRecord (컬럼 수가 다르면 실패)
│   ├── SampleProcessor.java           # 금액이 0 이하인 행 걸러내기
│   ├── SampleRecord.java              # 아이템 타입
│   └── SampleSql.java                 # SQL 상수
├── main/resources/
│   └── job-sample.properties          # 입력 파일 위치, 청크 크기
└── test/java/com/example/batch/job/sample/
    ├── SampleJobTest.java             # 잡 실행, 재시작, 강제 종료 복구, 입력 검증, 파라미터 검증, 스텝 트랜잭션 검사
    ├── SampleFieldSetMapperTest.java
    └── SampleProcessorTest.java
```

**`batch-launcher-cli`**: Spring Boot 실행 jar입니다. 실행할 잡 그룹을 `@Import`합니다.

```
batch-launcher-cli/src/
├── main/java/com/example/batch/launcher/cli/
│   ├── CliLauncherApplication.java    # @SpringBootApplication, 잡 그룹 @Import
│   └── JobLaunchingRunner.java        # --job.name으로 잡을 실행하고 결과를 종료 코드로 반환
└── test/java/com/example/batch/launcher/cli/
    ├── CliLauncherApplicationTest.java   # 연결한 모든 잡 그룹과 함께 런처가 시작하는가
    └── JobLaunchingRunnerTest.java
```

### buildSrc

`buildSrc`는 애플리케이션 모듈이 아니라 Gradle이 쓰는 빌드 설정 폴더입니다. Gradle은 빌드를 시작할 때 이 폴더를 먼저 컴파일하고, 그 결과를 모든 모듈의 빌드 스크립트에서 쓸 수 있게 합니다. `settings.gradle`에 등록하지 않으며, 실행 jar에도 들어가지 않습니다.

```
buildSrc/
├── settings.gradle                         # 루트의 gradle/libs.versions.toml을 buildSrc에서도 쓰도록 연결
├── build.gradle                            # 카탈로그의 버전으로 Spring Boot Gradle 플러그인을 가져옴
└── src/main/groovy/
    ├── batch.common.gradle                 # 모든 역할의 공통 설정
    ├── batch.core.gradle                   # 역할별 플러그인 (파일 이름이 곧 플러그인 id)
    ├── batch.db.gradle
    ├── batch.job.gradle
    ├── batch.launcher.gradle
    └── buildlogic/BatchModuleRules.groovy  # 모듈 이름과 의존 방향 검사
```

| 플러그인 | 하는 일 |
|---|---|
| `batch.common` | `java-library`, Spring Boot BOM으로 버전 관리, JDK 25 toolchain, UTF-8, `-parameters`, 제거 예정 API 경고를 오류로 처리(`-Xlint:removal -Werror`), 테스트 클래스마다 새 JVM 사용(`forkEvery = 1`), `spring-batch-core`와 테스트 의존성 |
| `batch.core` | 공통 설정, 로그와 커넥션 풀, 잡 그룹 테스트용 test fixtures |
| `batch.db` | 공통 설정, 커넥션 풀과 JDBC 드라이버 |
| `batch.job` | 공통 설정, `batch-core` 의존과 test fixtures, 실행용 jar 모으기(`copyRuntime`) |
| `batch.launcher` | 공통 설정, Spring Boot 플러그인과 starter |

각 모듈의 `build.gradle`은 역할 플러그인 하나를 적용하고, 그 모듈에만 필요한 의존성을 더합니다. 라이브러리 버전은 쓰지 않습니다.

```groovy
plugins {
    id 'batch.job'
}

dependencies {
    implementation project(':batch-db-main')
}
```

`buildSrc`를 고치면 모든 모듈의 빌드 설정이 함께 바뀝니다.

### 모듈 의존 방향

의존 방향은 위에서 아래로 한 방향입니다.

```
batch-launcher-cli
  └── batch-job-sample        (잡 그룹)
        ├── batch-core        (api)
        └── batch-db-main     (implementation, 업무 DB를 쓰는 그룹만)
```

- **잡 그룹**: 관련된 잡을 묶은 Gradle 모듈입니다. `SampleJobGroup`이 `@Import`로 잡 설정과 그 그룹이 쓰는 DB 설정을 모으고, `SampleJobGroupBootstrap`이 여기에 배치 인프라를 더해 실행 컨텍스트를 만듭니다.
- **컨텍스트 범위**: 잡 그룹 모듈을 직접 실행하면 그 그룹의 잡만 컨텍스트에 올라갑니다. `batch-launcher-cli`는 자신이 `@Import`한 모든 그룹을 한 컨텍스트에 올립니다.
- **스프링 부트**: `batch-launcher-cli`에만 의존합니다. 나머지 모듈은 Spring Batch와 Spring Framework만 씁니다.

## 빠른 시작

```bash
./gradlew build

mkdir -p input
printf 'a,100\nb,0\nc,300\n' > input/2026-11-25.csv
```

잡은 두 가지 방법으로 실행합니다.

**1. 잡 그룹 모듈을 `CommandLineJobOperator`로 실행**

```bash
java -cp "batch-job-sample/build/runtime/*" \
  org.springframework.batch.core.launch.support.CommandLineJobOperator \
  com.example.batch.job.sample.SampleJobGroupBootstrap \
  start sampleJob targetDate=2026-11-25,java.time.LocalDate
```

- `build`가 `copyRuntime` 태스크로 이 모듈의 jar와 실행에 필요한 jar를 `batch-job-sample/build/runtime`에 모읍니다.
- 다른 오퍼레이션은 잡 이름 대신 잡 실행 ID를 받습니다: `stop <jobExecutionId>`, `restart <jobExecutionId>`, `abandon <jobExecutionId>`, `recover <jobExecutionId>`.
- 다른 프로세스에서 `stop`, `restart`를 하려면 잡 메타 DB가 영속 DB여야 합니다. 기본값인 H2 메모리 DB는 프로세스가 끝나면 사라집니다.
- 이 경로는 잡이 끝나면 컨텍스트를 닫지 않고 바로 종료합니다. 커넥션 풀 종료 로그가 남지 않는 것은 정상입니다.

**2. `batch-launcher-cli` 실행 jar로 실행**

```bash
java -jar batch-launcher-cli/build/libs/batch-launcher-cli-0.1.0.jar --job.name=sampleJob \
  targetDate=2026-11-25,java.time.LocalDate
```

- 잡 이름은 `--job.name=<이름>` 또는 `-Djob.name=<이름>`으로 넘깁니다.
- 나머지 인자(`이름=값`)는 잡 파라미터가 됩니다.

### 잡 파라미터 형식

`이름=값,타입` 형식입니다. 타입을 생략하면 문자열로 전달됩니다.

샘플 잡의 `targetDate`는 `java.time.LocalDate`로 넘기세요. 타입을 생략했을 때 `batch-launcher-cli`는 Spring Boot의 변환 서비스로 날짜를 읽지만, `CommandLineJobOperator` 경로는 변환하지 못해 잡이 실패합니다.

### 종료 코드

| 종료 코드 | CommandLineJobOperator | batch-launcher-cli |
|---|---|---|
| 0 | 잡이 `COMPLETED` | 잡이 `COMPLETED` |
| 1 | 그 밖의 종료 상태, 등록되지 않은 잡 이름 | 그 밖의 종료 상태, 필수 파라미터 누락이나 잘못된 인자 같은 예외 |
| 2 | 잡 구성 클래스를 찾지 못함 | 잡 이름이 없거나 등록되지 않은 이름 |

### 강제 종료된 잡 실행 복구

`kill -9`나 서버 장애로 프로세스가 죽으면, 잡 메타 DB의 잡 실행이 `STARTED`로 남습니다. 이 상태에서는 같은 파라미터로 `start`하거나 `restart`해도 실패합니다. 아래 순서로 복구합니다. 잡 메타 DB가 영속 DB일 때만 쓸 수 있습니다.

> [!WARNING]
> `recover`를 실행하기 전에 그 잡의 프로세스가 끝났는지 확인하세요. `recover`는 프로세스가 살아 있는지 검사하지 않습니다. 살아 있는 잡을 `recover`하고 재시작하면, 같은 잡이 동시에 두 번 실행됩니다.

1. 잡 실행 ID를 찾습니다. 로그의 `[잡 이름 잡 실행 ID]`에 있습니다. 로그가 없으면 잡 메타 DB에서 조회합니다.

   ```sql
   SELECT i.JOB_NAME, e.JOB_EXECUTION_ID, e.START_TIME
   FROM BATCH_JOB_EXECUTION e JOIN BATCH_JOB_INSTANCE i ON i.JOB_INSTANCE_ID = e.JOB_INSTANCE_ID
   WHERE e.STATUS = 'STARTED';
   ```

2. 그 잡의 프로세스가 끝났는지 확인합니다.
3. `recover`로 상태를 `FAILED`로 바꿉니다.

   ```bash
   java -cp "batch-job-sample/build/runtime/*" \
     org.springframework.batch.core.launch.support.CommandLineJobOperator \
     com.example.batch.job.sample.SampleJobGroupBootstrap \
     recover <jobExecutionId>
   ```

   **`recover`는 성공해도 종료 코드가 1입니다.** 성공했는지는 `BATCH_JOB_EXECUTION.STATUS`가 `FAILED`인지로 확인합니다.
4. 같은 명령에서 `recover`를 `restart`로 바꿔 실행합니다. 같은 파라미터로 `start`해도 됩니다. 재시작은 종료 코드 0으로 성공을 확인합니다.

`SampleJobTest`가 이 동작을 검증합니다. Spring Batch를 올린 뒤 이 테스트가 실패하면 절차도 다시 확인하세요.

## 템플릿으로 시작한 뒤 할 일

**1. 패키지와 group 바꾸기**

아래 명령은 `com.example.batch`를 새 패키지로 바꾸고 소스 폴더를 옮깁니다. bash에서 저장소 루트에서 실행하고, 실행 전에 작업 내용을 커밋해 두세요.

```bash
NEW=com.acme.settlement
NEW_DIR=$(echo "$NEW" | tr . /)
git grep -lz 'com\.example\.batch' | xargs -0 perl -pi -e "s/com\\.example\\.batch/$NEW/g"
git grep -lz 'com/example/batch' | xargs -0 perl -pi -e "s#com/example/batch#$NEW_DIR#g"
for d in */src/*/java/com/example/batch; do
  base=${d%/com/example/batch}
  mkdir -p "$base/$NEW_DIR"
  git mv "$d"/* "$base/$NEW_DIR"/
done
find */src -type d -empty -delete
./gradlew build
```

`buildSrc`의 `group`, README의 실행 명령, `scripts/`의 경로도 함께 바뀝니다.

**2. 이름과 라이선스**

- [ ] `settings.gradle`의 `rootProject.name`을 프로젝트 이름으로 바꿉니다.
- [ ] `LICENSE`의 저작권자를 바꾸거나, 프로젝트에 맞는 라이선스로 교체합니다.
- [ ] README를 이 프로젝트의 설명으로 바꿉니다.

**3. 샘플 정리**

- [ ] `batch-job-sample`을 실제 잡 그룹 이름(`batch-job-<이름>`)으로 바꾸거나 지웁니다. 함께 바꿀 곳은 `settings.gradle`, `batch-launcher-cli/build.gradle`의 의존성, `CliLauncherApplication`의 `@Import`입니다.
- [ ] `batch-db-main`을 실제 업무 DB 이름(`batch-db-<이름>`)으로 바꿉니다. 함께 바꿀 곳은 `MainDbConfig`, 빈 이름(`mainDataSource`, `mainTransactionManager`), `db-main.*` 키입니다.
- [ ] `db-main-schema-local.sql`의 샘플 테이블을 지우거나 실제 테이블로 바꿉니다.

**4. 운영 환경**

- [ ] 아래 "운영 DB로 바꿀 때"를 따라 드라이버, 스키마 초기화, 접속 정보를 설정합니다.
- [ ] 실행 서버에 JDK 25 이상을 준비합니다.

**5. GitHub 저장소 설정**

템플릿으로 만든 저장소에는 파일만 복사되고 저장소 설정은 복사되지 않습니다. 필요하면 다시 설정하세요.

- [ ] Dependabot 보안 업데이트, Secret scanning
- [ ] `main` 브랜치 보호 규칙 (CI `build` 통과 필수, force push 금지)

**6. AI 코딩 에이전트**

- [ ] Claude Code를 쓰면 `jq`를 설치합니다(`check-java.sh`가 사용).
- [ ] `AGENTS.md`를 프로젝트 규칙에 맞게 고칩니다.

## 설정

| 파일 | 모듈 | 내용 |
|---|---|---|
| `core.properties` | batch-core | 잡 메타 DB 접속 정보, 스키마 초기화 여부 |
| `db-main.properties` | batch-db-main | 업무 DB 접속 정보, 스키마 초기화 여부 |
| `job-sample.properties` | batch-job-sample | 입력 파일 위치, 청크 크기 |
| `logback.xml` | batch-core | 로그 형식과 레벨 |

기본값은 두 DB 모두 H2 메모리 DB입니다. 프로세스가 끝나면 데이터가 사라집니다.

`logback.xml`은 두 실행 경로가 함께 쓰도록 `batch-core`에 하나만 둡니다. 실행 모듈마다 로그 설정을 따로 두려면 이 파일을 옮기세요. 클래스패스에 `logback.xml`이 둘 이상 있으면 Logback이 경고를 내고 그중 하나를 고릅니다.

잡이 실행되는 동안의 로그에는 `[잡 이름 잡 실행 ID]`가 붙습니다. `stop`, `restart` 같은 오퍼레이션에 넘길 ID를 로그에서 찾을 수 있습니다. `BatchConfig`가 모든 잡에 `MdcJobListener`를 등록하므로, 잡마다 따로 등록하지 않습니다. MDC는 스레드 단위라서, 다른 스레드에서 실행되는 구간의 로그에는 값이 붙지 않습니다.

시스템 속성과 환경 변수가 속성 파일보다 우선합니다. `batch-launcher-cli`에서는 `--이름=값` 형식의 명령행 인자도 씁니다.

```bash
java -Dcore.jdbc-url=jdbc:postgresql://meta-host/batch -cp ...
DB_MAIN_JDBC_URL=jdbc:postgresql://main-host/app java -jar ...
```

### 운영 DB로 바꿀 때

> [!WARNING]
> 접속 주소만 바꾸면 기본 설정(`initialize-schema=true`, H2용 스키마 스크립트)이 운영 DB에 그대로 실행됩니다. 접속 주소와 함께 아래 값도 바꾸세요.

1. `batch-core`와 각 `batch-db-*` 모듈의 `runtimeOnly 'com.h2database:h2'`를 운영 DB의 JDBC 드라이버로 바꿉니다.
2. `core.initialize-schema=false`, `db-main.initialize-schema=false`로 두고 스키마를 별도로 관리합니다.
3. 잡 메타 DB 스키마는 `spring-batch-core`에 들어 있는 `org/springframework/batch/core/schema-<db>.sql`을 씁니다(`mysql`, `postgresql`, `oracle`, `sqlserver` 등). 자동 초기화를 계속 쓰려면 `core.schema-script`를 이 스크립트로 바꿉니다.
4. `db-main-schema-local.sql`은 로컬과 테스트용 샘플 테이블입니다.

## 새 잡 추가하기

1. 잡의 성격에 맞는 잡 그룹 모듈에 `XxxJobConfig`를 만듭니다. 잡 이름은 상수로 선언합니다. 빈 이름에는 잡 이름을 넣습니다(예: `clearSampleTargetDateStep`). 런처에 연결한 모든 잡 그룹이 컨텍스트 하나를 함께 쓰기 때문입니다.
2. 그 그룹의 `*JobGroup` 클래스의 `@Import` 목록에 추가합니다.
3. 업무 DB에 쓰는 스텝이면 아래 "재시작 전략"을 따릅니다.
4. 결과 데이터까지 단언하는 잡 테스트를 추가합니다. 재시작을 다루면 실패 후 재시작 테스트도 추가합니다.

새 잡 그룹이 필요하면 `batch-job-sample`을 `batch-job-<이름>`으로 복사해 `settings.gradle`에 추가합니다. 그런 다음 `batch-launcher-cli`의 의존성과 `CliLauncherApplication`의 `@Import`에 그 그룹을 더합니다. 복사한 잡 테스트에는 스텝 트랜잭션 검사와 빈 이름 검사가 이미 들어 있으니 지우지 마세요. 이름이나 의존을 규칙과 다르게 적으면 빌드가 알려 줍니다.

## 설계 결정

### 잡 메타 DB와 업무 DB 분리

| 용어 | 뜻 | 빈 |
|---|---|---|
| 잡 메타 DB | Spring Batch가 잡 실행 이력과 상태(`BATCH_*` 테이블)를 저장하는 DB | `jobMetaDataSource`, `jobMetaTransactionManager` |
| 업무 DB | 잡이 읽고 쓰는 업무 데이터가 있는 DB | `mainDataSource`, `mainTransactionManager` |

업무 DB 설정은 `batch-core`가 아니라 별도 모듈(`batch-db-main`)에 둡니다.

- `batch-core`의 책임을 배치 인프라로 한정합니다.
- 업무 DB를 쓰지 않는 잡 그룹은 업무 DB 설정과 커넥션 풀 의존을 받지 않습니다.
- 업무 DB가 늘어나면 `batch-db-*` 모듈을 추가하고, 공통 모듈은 고치지 않습니다.
- 여러 그룹이 같은 업무 DB를 써도 잡 그룹 사이의 의존 없이 설정을 공유합니다.

`JobOperator`와 `JobRepository`는 모두 `jobMetaTransactionManager`를 씁니다.

### 재시작 전략

DB를 나누면 청크 하나의 처리 순서가 다음과 같습니다.

```
ChunkOrientedStep.doExecute()
└─ 청크 트랜잭션 시작 (mainTransactionManager, 업무 DB)
    ├─ read → process → write                 업무 DB에 쓰기 (커밋 전)
    └─ saveState()
        ├─ jobRepository.updateExecutionContext()   ① 잡 메타 DB 커밋
        └─ jobRepository.update()                   ② 잡 메타 DB 커밋
           (jobMetaTransactionManager, PROPAGATION_REQUIRED:
            업무 DB 트랜잭션에 합류하지 않고 호출마다 새 트랜잭션으로 커밋)
└─ 청크 트랜잭션 커밋                                 ③ 업무 DB 커밋
```

②와 ③ 사이에 프로세스가 죽으면, 잡 메타 DB에는 그 청크가 처리된 것으로 남고 업무 데이터는 롤백됩니다. 리더가 위치를 저장했다면 재시작은 그 청크를 건너뜁니다.

그래서 업무 DB에 쓰는 스텝은 처음부터 다시 처리하는 방식으로 만듭니다.

- 리더는 `saveState(false)`로 두어 재시작 위치를 저장하지 않습니다.
- 첫 스텝(`verifyInputStep`)이 입력 파일을 검사합니다. 파일이 없거나 비어 있으면, 데이터를 지우기 전에 잡이 실패합니다. 빈 파일이 정상인 잡이면 이 검사를 고치세요.
- 다음 스텝(`clearTargetDateStep`)이 대상일 데이터를 지웁니다.
- 두 스텝은 `allowStartIfComplete(true)`로 재시작할 때도 다시 실행됩니다.
- 그래서 재시작은 대상일 전체를 다시 적재하고, 누락과 중복이 생기지 않습니다. `SampleJobTest`의 재시작 테스트가 이 동작을 검증합니다.

잡 메타 DB와 업무 DB가 같은 DB이고 같은 트랜잭션 관리자를 쓰면 ①, ②, ③이 하나의 트랜잭션으로 묶입니다. 그 경우에는 리더 상태를 저장해 중간부터 재시작하는 방식도 쓸 수 있습니다.

커밋 결과를 알 수 없는 경우(커밋 중 연결이 끊기는 등), Spring Batch는 스텝을 `UNKNOWN`으로 표시하고 사람이 확인하기 전에는 재시작하지 않습니다.

근거 소스 (이 분석을 확인한 버전):

- [`ChunkOrientedStep` (Spring Batch v6.1.0)](https://github.com/spring-projects/spring-batch/blob/v6.1.0/spring-batch-core/src/main/java/org/springframework/batch/core/step/item/ChunkOrientedStep.java)
- [`AbstractJobRepositoryFactoryBean` (Spring Batch v6.1.0)](https://github.com/spring-projects/spring-batch/blob/v6.1.0/spring-batch-core/src/main/java/org/springframework/batch/core/repository/support/AbstractJobRepositoryFactoryBean.java)
- [`DataSourceTransactionManager` (Spring Framework v7.1.0)](https://github.com/spring-projects/spring-framework/blob/v7.1.0/spring-jdbc/src/main/java/org/springframework/jdbc/datasource/DataSourceTransactionManager.java)

## 빌드가 강제하는 규칙

AI 코딩 에이전트와 함께 개발하는 것을 전제로, 문서로만 두면 놓치기 쉬운 규칙을 빌드와 CI가 검사합니다. 모두 위반하면 실패하고, 메시지에 어긴 규칙이 나옵니다.

| 규칙 | 검사하는 곳 | 실패하는 시점 |
|---|---|---|
| 모듈 이름이 `batch-core` 또는 `batch-<db\|job\|launcher>-<이름>` | `settings.gradle` | 모든 `./gradlew` 명령 |
| 역할 플러그인과 모듈 이름이 맞음 | `BatchModuleRules` | 모든 `./gradlew` 명령 |
| 의존 방향 (`batch-job-*`끼리 의존 금지, `batch-core`와 `batch-db-*`는 다른 모듈에 의존 금지 등) | `BatchModuleRules` | 모든 `./gradlew` 명령 |
| Spring Boot는 `batch-launcher-*`에만 | `BatchModuleRules` | 모든 `./gradlew` 명령 |
| 제거 예정 API를 쓰지 않음 | `batch.common` (`-Xlint:removal -Werror`) | 컴파일 |
| 모든 스텝이 업무 DB 트랜잭션 관리자로 실행됨 | `StepTransactionRules` (잡 그룹 테스트) | 테스트 |
| 잡 그룹 안에서 빈 이름이 겹치지 않음 | `BeanNameRules` (잡 그룹 테스트) | 테스트 |
| 런처에 연결한 잡 그룹 사이에서 빈 이름이 겹치지 않음 | `CliLauncherApplicationTest` (런처 테스트) | 테스트 |
| Gradle 경고가 없음 (다음 메이저 버전에서 깨질 설정) | CI `--warning-mode=fail` | CI |

`scripts/test-build-rules.sh`가 위 규칙을 하나씩 일부러 어긴 사본을 만들어, 빌드가 실제로 실패하는지 CI에서 확인합니다. 속성이 다른 잡 테스트 클래스 둘을 함께 실행해도 통과하는지도 같은 스크립트가 확인합니다. H2 메모리 DB는 JVM이 끝날 때까지 남으므로, 테스트 클래스마다 새 JVM을 써서 DB를 나눕니다.

잡 그룹을 새로 만들면 그 그룹의 잡 테스트에 스텝 트랜잭션 검사와 빈 이름 검사를 한 줄씩 넣습니다. 업무 DB에 쓰지 않는 스텝은 이름을 넘겨 제외합니다.

```java
StepTransactionRules.assertStepsUseTransactionManager(context, "mainTransactionManager", Set.of());
BeanNameRules.assertNoDuplicateBeanNames(SampleJobGroupBootstrap.class);
```

`CommandLineJobOperator`가 만드는 컨텍스트는 이름이 같은 빈이 둘이면 예외 없이 뒤의 빈으로 덮어씁니다. 그러면 잡이 다른 잡의 리더나 스텝을 쓸 수 있어서, 테스트에서 미리 막습니다. `batch-launcher-cli`는 Spring Boot가 시작할 때 이 중복을 오류로 처리합니다. `CliLauncherApplicationTest`가 런처를 시작해 보므로, 그룹 사이에서 겹친 이름은 빌드에서 드러납니다.

**검사 자체가 바뀌는 경우**: 규칙을 정하는 파일(`buildSrc/`, `scripts/`, `.github/workflows/`, `.claude/`, `AGENTS.md`, `settings.gradle`, `.gitattributes`)을 바꾸는 PR에는 CI의 `guarded-paths` job이 경고를 남기고, 바뀐 파일 목록을 요약에 적습니다. 막히면 검사를 고쳐서 통과시키는 일을 사람이 알아차리게 하려는 장치입니다. 병합을 막지는 않으니, 경고가 보이면 그 파일들은 직접 읽고 판단하세요.

## AI 코딩 에이전트

- `AGENTS.md`에 이 프로젝트에서 지켜야 할 규칙을 적었습니다. 여러 에이전트가 함께 읽도록 영어로 썼습니다.
- Claude Code는 `CLAUDE.md`가 없으면 `AGENTS.md`를 읽습니다(v2.1.277 이상). Codex도 `AGENTS.md`를 읽습니다.
- `.claude/settings.json`이 Claude Code 훅을 등록합니다. 실패하면 종료 코드 2로 에이전트에게 알립니다.

| 훅 | 스크립트 | 하는 일 |
|---|---|---|
| 파일 수정 뒤 | `scripts/check-java.sh` | 메인 코드의 `@Autowired`, `@Inject`, `@Resource`, 테스트의 `@DisplayName` 누락을 검사하고 컴파일 |
| 작업 종료 전 | `scripts/run-tests.sh` | 전체 테스트 실행 |

- `check-java.sh`는 `jq`가 없으면 검사를 건너뜁니다. `run-tests.sh`는 `jq` 없이 항상 테스트를 실행합니다.
- `run-tests.sh`는 마지막으로 테스트가 통과한 뒤 코드가 바뀌었을 때만 테스트를 실행합니다. 커밋, 작업 트리 변경, `HEAD` 이동을 모두 변경으로 봅니다. git이 없으면 매번 실행합니다.
- 테스트가 실패하면 통과할 때까지 작업 종료를 막습니다. Claude Code의 연속 차단 상한은 Claude가 도구를 호출할 때마다 초기화됩니다. 그래서 JDK 설치나 의존성 다운로드처럼 코드 밖의 원인으로 계속 실패하면, 사람이 멈추거나 원인을 고쳐야 합니다.
- `check-java.sh`는 줄 단위 문자열 검사입니다. 주석 줄은 건너뛰지만, 클래스에 붙은 `@DisplayName`도 개수에 포함하는 등 한계가 있습니다. 정교한 규칙은 ArchUnit 테스트로 옮기세요.
- 다른 에이전트에서도 같은 스크립트를 훅으로 등록해 쓸 수 있습니다. 이 저장소에는 Claude Code 설정만 포함했습니다.

## 포함하지 않은 것

- HTTP로 잡을 실행하는 모듈
- 스킵, 재시도 예시
- 스케줄링과 모니터링 구성

## 참고 자료

- [Spring Batch Reference Documentation](https://docs.spring.io/spring-batch/reference/)
- [Spring Boot System Requirements](https://docs.spring.io/spring-boot/system-requirements.html)
- 정상혁, 『AI 에이전트와 스프링 배치를 활용한 배치 엔지니어링』, 위키북스, 2026.
  - 모듈 구성(공통 배치 모듈, 잡 그룹 모듈, 실행 모듈), 잡 그룹 단위 `@Import` 구성, 빌드 설정, 두 가지 실행 방식(`CommandLineJobOperator`, `ApplicationRunner`)은 이 책의 예제 구성을 따랐습니다.
  - 에이전트 지침을 `AGENTS.md`로 관리하고 훅 스크립트로 검증하는 방식도 이 책에서 착안했습니다. `AGENTS.md`의 내용은 이 저장소의 구조와 설계를 기준으로 작성했습니다.
  - 두 DB 분리에 따른 재시작 전략, 종료 코드 처리, 샘플 잡은 이 저장소에서 새로 설계했습니다.

## 라이선스

[MIT License](LICENSE)
