# spring-boot-4-template

Spring Boot 4 + Java 25 기반 신규 프로젝트용 베이스 템플릿입니다.

## 스택

- Spring Boot 4.1.2
- Java 25 (Gradle Toolchain으로 고정)
- Gradle 9.9.1 (Groovy DSL)
- Spring Data JPA + MySQL (local/테스트는 H2 인메모리)
- Spring Validation
- QueryDSL — [OpenFeign이 포크해 유지보수 중인 버전](https://github.com/OpenFeign/querydsl) (`io.github.openfeign.querydsl`, 원본 `com.querydsl`은 사실상 유지보수 중단 상태)
- Spring Data Redis (조회 캐시) + Redisson (분산락)
- Spring Cloud OpenFeign
- Spring Boot Actuator (`/actuator/health`)
- springdoc-openapi (Swagger UI)
- Logback (`logback-spring.xml`)
- Lombok (생성자/Getter 등 보일러플레이트 축소 목적으로 제한적으로 사용)
- embedded-redis (local/test용 내장 Redis)

## 프로필

| 프로필 | DB | Redis | 비고 |
|--------|----|-------|------|
| `local` | H2 인메모리 | 내장 Redis (자동 실행) | 프로필 미지정 시 기본값, 테이블 자동 생성, SQL 로그 출력 |
| `dev` | MySQL (환경변수) | 환경변수 | SQL 로그 출력 |
| `stg` | MySQL (환경변수) | 환경변수 | |
| `prod` | MySQL (환경변수) | 환경변수 | |
| `test` | H2 인메모리 | 내장 Redis (자동 실행) | 테스트 전용 (`src/test/resources/application-test.yml`) |

- dev/stg/prod는 `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` 환경변수가 필요하고, 로그 디렉터리는 `LOG_DIR`(기본 `/logs`)로 지정합니다.
- Redis는 `SPRING_DATA_REDIS_HOST`(필수), `SPRING_DATA_REDIS_PORT`(기본 6379), `SPRING_DATA_REDIS_PASSWORD`(없으면 비움)로 지정합니다.
- local은 외부 DB/Redis 없이 실행됩니다. DB와 Redis 모두 인메모리라 재시작하면 데이터가 초기화됩니다.
- local/test의 Redis는 `config/EmbeddedRedisConfig`가 띄웁니다. embedded-redis 라이브러리에 들어 있는 `redis-server` 실행 파일을 빈 포트에서 자식 프로세스로 실행하고, 앱이 종료되면 함께 종료합니다(Docker 불필요).
  - 내장 Redis는 6.2 버전이라 운영 Redis(8.x)와 다릅니다. 버전에 따라 달라지는 기능은 실제 Redis에서 따로 확인하세요.
  - macOS용 실행 파일은 Homebrew `openssl@3`(`/opt/homebrew/opt/openssl@3`)를 사용합니다. 없으면 `brew install openssl@3`로 설치하세요.
  - 실행 파일(OS별 합계 약 27MB)이 운영 jar에도 포함되지만, `local`/`test` 프로필에서만 실행됩니다.
- 실행: `./gradlew bootRun --args='--spring.profiles.active=dev'` 또는 `SPRING_PROFILES_ACTIVE=dev`.

### 스키마 관리

dev/stg/prod는 스키마를 DDL로 직접 관리합니다(`spring.jpa.hibernate.ddl-auto: none`).
H2를 쓰는 `local`과 `test` 프로필에서만 `create-drop`으로 엔티티 기준 테이블을 자동 생성합니다.
샘플 테이블 DDL(MySQL):

```sql
CREATE TABLE items (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    name             VARCHAR(255) NULL COMMENT '이름',
    age              INT          NULL COMMENT '나이',
    description      VARCHAR(255) NULL COMMENT '요약',
    stock            INT          NOT NULL DEFAULT 0 COMMENT '재고',
    created_datetime DATETIME(6)  NOT NULL COMMENT '생성일시',
    updated_datetime DATETIME(6)  NOT NULL COMMENT '수정일시',
    PRIMARY KEY (id)
);
```

### 생성/수정 일시

엔티티가 `common.domain.BaseTimeEntity`를 상속하면 JPA Auditing(`JpaAuditingConfig`)이
`created_datetime`, `updated_datetime`을 자동으로 채웁니다.

### 운영 관련

- 헬스체크: `GET /actuator/health` → `{"status":"UP"}` (상세 정보는 노출하지 않음). nginx 포트 스위칭 배포의 준비 확인용으로 사용합니다.
- Graceful shutdown: 종료 신호를 받으면 새 요청은 받지 않고, 처리 중인 요청을 최대 30초(`spring.lifecycle.timeout-per-shutdown-phase`)까지 기다린 뒤 종료합니다.
- 로그 파일: `app_{포트}.log`(INFO 이상 전체), `error_{포트}.log`(ERROR만). 파일명에 `server.port`를 넣어서, nginx 포트 스위칭 배포 중 블루/그린 두 컨테이너가 같은 로그 볼륨을 써도 서로 다른 파일에 기록됩니다(같은 파일을 두 프로세스가 롤링하면 로그가 섞이거나 유실됩니다).
- 요청 추적: `TraceIdFilter`가 요청마다 UUID를 만들어 MDC(`traceId`)에 넣고, 로그 패턴에 `[traceId]`로 찍힙니다. 한 요청에서 남은 로그를 이 id로 묶어 찾을 수 있습니다. 요청 밖의 로그(기동/종료 등)는 `[]`로 나옵니다.
- 예외 로그 레벨: 클라이언트 오류(4xx, 검증 실패, 없는 리소스)는 스택트레이스 없이 `WARN`, 서버 오류(5xx)만 `ERROR`로 남겨서 `error_{포트}.log`에는 실제 장애만 쌓입니다.

## 테스트

`./gradlew test`로 실행합니다. 테스트는 H2 기반 `test` 프로필을 쓰고, Redis가 필요한 테스트는 내장 Redis를 자동으로 띄우므로 Docker가 필요 없습니다.
실행이 끝나면 커버리지 리포트가 `build/reports/jacoco/test/html/index.html`에 생성됩니다.

| 대상 | 방식 | 예시 |
|------|------|------|
| Domain | JUnit 5 단위 테스트 | `domain/ItemTest` |
| Service | JUnit 5 + Mockito 단위 테스트 | `service/ItemServiceTest` |
| Controller | `@WebMvcTest` + MockMvc (서비스는 `@MockitoBean`) | `controller/ItemControllerTest` |
| Repository | `@DataJpaTest` + QueryDSL/Auditing 설정 `@Import` | `repository/ItemQueryRepositoryTest` |
| Redis 연동 | `@SpringBootTest` (`test` 프로필의 내장 Redis 사용) | `common/lock/DistributedLockTest`, `service/ItemStockServiceConcurrencyTest`, `service/ItemCacheTest` |

## 코드 스타일

IntelliJ 코드 스타일을 기준으로 합니다: 들여쓰기 2칸, continuation 4칸, 한 줄 100자.

- `=` 뒤에서 줄을 바꾸지 않습니다. 메서드 체인은 첫 호출까지 같은 줄에 두고 이어지는 호출만 다음 줄로 내립니다.
- 인자/파라미터 목록이 길면 `(` 뒤에서 줄을 바꾸고, 닫는 괄호는 마지막 인자에 붙이지 않고 단독 줄에 둡니다.

```java
public static ErrorInfo fromInvalidFormat(
    String fieldName, Object rejectedValue, Class<?> targetType
) {
```

google-java-format은 이 규칙을 지원하지 않아서(항상 닫는 괄호를 붙이고 줄바꿈이 잦음) Spotless 같은 자동 포맷터는 쓰지 않습니다.

## 샘플 CRUD (Item)

`Item` 리소스 하나를 Controller → Service → Repository → Entity 전 계층에 걸쳐 예제로 포함했습니다.

| Method | Path             | 설명        |
|--------|------------------|-------------|
| POST   | `/api/items`     | 생성        |
| GET    | `/api/items`     | 목록 조회 (QueryDSL projection) |
| GET    | `/api/items/{id}`| 단건 조회   |
| PUT    | `/api/items/{id}`| 수정        |
| DELETE | `/api/items/{id}`| 삭제        |
| POST   | `/api/items/{id}/stock/increase` | 재고 증가 (분산락) |
| POST   | `/api/items/{id}/stock/decrease` | 재고 차감 (분산락) |

- 목록 조회(`GET /api/items`)는 `ItemQueryRepository`(QueryDSL)가 필요한 필드만 DTO로 조회합니다. Entity 전체를 그대로 반환하지 않고 항상 DTO로 변환합니다.
- QueryDSL 조회 결과를 DTO로 받을 때는 `Projections.constructor` 대신 **`@QueryProjection`**을 씁니다. DTO 생성자에 `@QueryProjection`을 붙이면 `Q<DTO>` 클래스가 생성되어(`new QItemResult(...)`), 인자 개수나 타입이 어긋나면 런타임이 아니라 컴파일 단계에서 오류가 납니다.
- 조회 트랜잭션은 `@Transactional(readOnly = true)`, 쓰기 트랜잭션은 `@Transactional`을 사용합니다.

### 계층별 DTO 규칙

| 계층 | 입력 | 출력 | 위치 |
|------|------|------|------|
| Controller | `ItemRequest` (검증 애노테이션) | `ItemResponse`, `ItemListResponse` | `controller/dto` |
| Service | `ItemCommand` | `ItemResult` | `service/dto` |

- 서비스는 컨트롤러 DTO를 알지 못합니다. 컨트롤러가 `ItemRequest` → `ItemCommand`, `ItemResult` → `ItemResponse`로 변환합니다.
- 변환은 정적 팩토리 메서드로 합니다(`ItemCommand.of(...)`, `ItemResult.from(Item)`, `ItemResponse.from(ItemResult)`). 서비스 계층 객체는 컨트롤러 DTO를 받지 않고 값만 받아서, 의존 방향이 항상 컨트롤러 → 서비스가 되게 합니다.
- QueryDSL `@QueryProjection`은 서비스 계층 객체(`ItemResult`)에 붙입니다. 리포지토리도 컨트롤러 DTO를 참조하지 않습니다.
- 목록을 반환할 때는 `CommonResponse<List<...>>`가 아니라 래퍼 클래스로 한 번 더 감쌉니다(`CommonResponse<ItemListResponse>` → `{"data": {"itemList": [...]}}`).

## Redis

### 조회 캐시 (Spring Cache + Redis)

`ItemService.findById`의 결과를 Redis에 캐시합니다(`@Cacheable`, 키 `item::{id}`).

- 설정: `config/RedisCacheConfig`. TTL(10분)과 null 캐시 여부는 `application.yml`의 `spring.cache.redis.*`에 있습니다.
- 값은 캐시별로 타입을 지정한 JSON(`JacksonJsonRedisSerializer<ItemResult>`)으로 저장합니다. Boot 기본값은 JDK 직렬화라 `Serializable`이 필요하고 Redis에서 내용을 읽을 수 없습니다.
- 수정/삭제/재고 변경 시 `@CacheEvict`로 비웁니다.
  - `transactionAware()`를 켜서 `@Transactional` 메서드의 캐시 삭제가 커밋 이후에 일어나게 했습니다. 커밋 전에 지우면 그 사이 다른 요청이 이전 값을 다시 캐시할 수 있습니다.
  - Spring Data Redis 4부터 Lettuce에서는 캐시 쓰기/삭제가 기본적으로 비동기라, 삭제 직후 조회에 이전 값이 보일 수 있습니다. 그래서 `RedisCacheWriter`에 `immediateWrites()`를 켰습니다.
- `spring.cache.type: redis`를 명시했습니다. 명시하지 않으면 Redisson이 함께 가져오는 JCache 구현이 Redis보다 먼저 선택됩니다.
- 새 캐시를 추가하려면 `RedisCacheConfig`에 캐시 이름 상수를 만들고 `withCacheConfiguration`으로 값 타입을 등록하세요.

### 분산락 (Redisson)

여러 서버가 같은 자원을 동시에 바꾸면 안 될 때 `common/lock/DistributedLock`을 씁니다.

```java
return distributedLock.execute("item:" + id, LOCK_WAIT_TIME, () ->
    transactionTemplate.execute(status -> {
      Item item = itemRepository.findById(id).orElseThrow(...);
      item.decreaseStock(quantity);
      return ItemResult.from(item);
    })
);
```

- 키 앞에 `lock:`이 붙습니다(`lock:item:1`). `waitTime` 동안 락을 기다리고, 얻지 못하면 `ApiErrorException(LOCK_ACQUISITION_FAILED)`(409, `resultCode 1002`)를 던집니다.
- 보유 시간을 지정하지 않아 Redisson watchdog이 작업이 끝날 때까지 락 만료를 연장합니다. 프로세스가 죽으면 연장이 멈춰 30초 뒤 자동으로 풀립니다.
- **락은 트랜잭션 바깥에서 잡아야 합니다.** 순서는 락 획득 → 트랜잭션 시작 → 커밋 → 락 해제입니다. `@Transactional` 메서드 안에서 락을 잡으면 커밋 전에 락이 풀려, 다음 요청이 커밋되지 않은 이전 값을 읽습니다. 그래서 `ItemStockService`는 `@Transactional` 없이 락 안에서 `TransactionTemplate`으로 트랜잭션을 엽니다.
- `ItemStockServiceConcurrencyTest`에서 재고 100개에 동시 차감 100건 → 재고 0, 재고 50개에 동시 차감 100건 → 성공 50건/`OUT_OF_STOCK` 50건을 실제 Redis로 검증합니다. 락을 빼면 이 테스트가 실패합니다(재고가 0이 아니라 87처럼 남음).
- Redisson 클라이언트는 `config/RedissonConfig`에서 Boot의 `DataRedisConnectionDetails`로 만들어, `spring.data.redis` 설정과 테스트의 `@ServiceConnection`을 그대로 따릅니다. `redisson-spring-boot-starter`는 Boot 3.x 자동 설정 클래스를 참조해서 쓰지 않았습니다.
- 현재는 SSL 없는 standalone Redis만 지원합니다. sentinel/cluster/SSL 설정이 들어오면 기동 시점에 실패합니다.

### 재고 필드 규칙

재고(`stock`)는 생성/수정 API로 바꾸지 않고 재고 증가/차감 API로만 바꿉니다. 두 API가 같은 락 키를 써서, 락 없이 재고를 덮어쓰는 경로가 생기지 않게 했습니다. 새 아이템의 재고는 0입니다.

## 공통 응답 / 예외 처리

`com.example.template.common.dto.CommonResponse<T>`로 모든 API 응답을 감싸고, `com.example.template.exception.ApiCommonAdvice`(`@RestControllerAdvice`)가 예외를 공통 포맷으로 변환합니다.

- `ApiErrorException(ResponseCodeEnum)` — 도메인 에러를 던질 때 사용하는 공통 예외. 새로운 에러가 필요하면 `ResponseCodeEnum`에 코드를 추가하고 이 예외로 던지면 됩니다.
- `MethodArgumentNotValidException`, `HttpMessageNotReadableException`, `MethodArgumentTypeMismatchException`, `HandlerMethodValidationException` — Bean Validation/역직렬화 관련 예외를 400으로, 필드별 에러 상세를 `ErrorInfo` 목록으로 변환합니다.
- 그 외 처리되지 않은 예외는 500으로 응답하며 상세 스택트레이스는 클라이언트에 노출하지 않습니다.
- Spring Security를 도입하면 `AccessDeniedException` 핸들러를 `ApiCommonAdvice`에 추가하세요 (현재는 Security 의존성이 없어 제외되어 있습니다).

## OpenFeign 클라이언트 추가하기

`@EnableFeignClients`가 이미 활성화되어 있습니다. 외부 API 클라이언트가 필요하면 인터페이스만 추가하면 됩니다.

```java
@FeignClient(name = "example-client", url = "${example.client.base-url}")
public interface ExampleClient {

    @GetMapping("/resource/{id}")
    ExampleResponse getResource(@PathVariable("id") Long id);
}
```

## Spring Boot 4로 넘어오며 바뀐 것들 (템플릿 구성 시 확인한 내용)

- 스타터 이름 변경: `spring-boot-starter-web` → `spring-boot-starter-webmvc`. H2 콘솔도 `spring-boot-h2console`로 분리.
- `spring-boot-starter-test` 하나로 묶여 있던 테스트 지원이 스타터별로 분리(`spring-boot-starter-data-jpa-test`, `spring-boot-starter-webmvc-test` 등).
- Jackson이 3.x로 올라가며 데이터바인딩 패키지가 `com.fasterxml.jackson.databind.*` → `tools.jackson.databind.*`로 이동 (단, `jackson-annotations`는 기존 `com.fasterxml.jackson.annotation` 패키지 유지). `JacksonException.Reference#getFieldName()`도 `getPropertyName()`으로 이름이 바뀌었습니다.

## 다른 프로젝트에 적용하기

1. `group`/`rootProject.name`/`package` 이름(`com.example.template`)을 프로젝트에 맞게 변경
2. `Item` 샘플 CRUD 슬라이스를 참고해 실제 도메인으로 대체
3. 각 프로필의 DB/Redis 접속 정보와 테이블 DDL을 프로젝트에 맞게 준비
4. Redis 캐시나 분산락이 필요 없으면 `RedisCacheConfig`, `RedissonConfig`, `common/lock`과 관련 의존성을 제거
