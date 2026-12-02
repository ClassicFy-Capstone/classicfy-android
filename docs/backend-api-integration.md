# ClassicFy Android — Backend API 연동 기반 사용 안내

## 1. 목적과 현재 상태

- Android 2단계에서 구축한 네트워크 계층의 구조와 사용 규칙을 기록한다. 이후 3~6단계 개발의 기준 문서이다.
- 구현된 API는 **Health(`GET /health`)와 Composition 목록(`GET /api/v1/compositions`) 두 개**뿐이다.
- 실제 Supabase Auth, 실제 Backend 연결, 운영 URL은 **아직 없다**. 앱의 기존 Mock/로컬 데이터 UI는 그대로이며, 네트워크 계층은 앱 실행 경로(`ClassicFyApp` 등)에 연결되어 있지 않다. 앱 시작 시 HTTP Client를 자동으로 만들지 않는다.

## 2. 구조

```
Repository (data/repository)
  ↓ executeApiCall { ... }
공통 호출 Executor (data/remote/result/ApiCallExecutor.kt)
  ↓
ClassicFyApi (data/remote/api)        ← DTO를 직접 반환, 비 2xx는 retrofit2.HttpException
  ↓
Retrofit (RetrofitFactory) / OkHttp (HttpClientFactory + AuthInterceptor)
  ↓
MockWebServer(테스트) 또는 향후 실제 Backend
```

패키지 기준 `com.classicfy.app.data`:

| 클래스 | 역할 |
|---|---|
| `remote.ApiConfig` | Base URL과 Timeout 검증. 운영 경로 `create(...)`는 HTTPS만 허용. 위반 시 `ApiConfigurationException` |
| `remote.ClassicFyJson` | 엄격한 JSON 설정(`ignoreUnknownKeys`, `explicitNulls`, 강제 변환 없음) |
| `remote.HttpClientFactory` | 공유 OkHttp Client 생성. 재시도·Redirect 끔, 로깅 인터셉터 없음 |
| `remote.RetrofitFactory` | Retrofit 생성(kotlinx.serialization Converter) |
| `remote.auth.AccessTokenProvider` / `NoAccessToken` / `@RequiresAuth` | 토큰 공급(동기, 메모리 값)과 인증 필요 표시 |
| `remote.auth.AuthInterceptor` | `@RequiresAuth` 메서드에만 Bearer 첨부, 다른 Origin 차단 |
| `remote.dto.*` | `HealthResponseDto`, `HealthStatusDto`, `CompositionDto`, `CompositionPageDto`, `EraGroupDto` |
| `remote.api.ClassicFyApi` | `health()`, `compositions(q, eraGroup, limit, offset)` |
| `remote.result.ApiResult` / `ApiError` / `ErrorDetail` / `ValidationIssue` | 공통 결과와 오류 분류 |
| `remote.result.ApiErrorParser` | FastAPI 오류 본문 파서(내부용) |
| `remote.result.executeApiCall` / `configurationResult` | 공통 호출 래퍼와 설정 오류 경계 |
| `repository.HealthRepository` / `CatalogRepository` | `ClassicFyApi`를 생성자로 받아 `ApiResult<DTO>` 반환 |

## 3. Base URL 설정

- Gradle Property: `-Pclassicfy.apiBaseUrl=https://<host>/` → `BuildConfig.API_BASE_URL`.
- Gradle 빌드 검증(기본 형식): `https://`, 호스트(선택 포트), `/`로 시작하는 경로, 허용 문자(`A-Za-z0-9._~/-`)만 허용한다. 이 정규식은 경로 끝의 `/`까지 강제하지 않는다.
- `ApiConfig`의 최종 검증(URL 해석 후): HTTPS, 자격 증명·쿼리·프래그먼트 불가, 경로가 `/`로 끝나야 함. 끝 `/`가 없으면 `ApiConfigurationException`이다.
- 값이 없으면 빈 문자열(미설정)이며, 이때 `ApiConfig.create("")`는 `ApiConfigurationException`을 던진다. 운영 주소는 확정되지 않았고 추정하지 않는다.
- Base URL은 **서버 루트 또는 프록시 접두사**여야 한다. Endpoint 경로가 상대 경로(`api/v1/...`)이기 때문이다.

| Base URL | 결과 |
|---|---|
| `https://example.invalid/` | `/api/v1/compositions` |
| `https://example.invalid/proxy/` | `/proxy/api/v1/compositions` |
| `https://example.invalid/api/v1/` | `/api/v1/api/v1/compositions` 가 되므로 **잘못된 설정** |

(`example.invalid`는 예시 표기이며 실제 요청을 보내지 않는다.)

사용 예(현재 공개 API 기준, 아직 앱에 연결하지 않음):

```kotlin
val config = ApiConfig.create(BuildConfig.API_BASE_URL)           // 설정 오류는 예외
val client = HttpClientFactory.create(config, tokenProvider)      // 앱 전체에서 1개만 생성해 재사용
val api = RetrofitFactory.create(config, client).create(ClassicFyApi::class.java)
val catalog = CatalogRepository(api)
val result = catalog.compositions(query = "chopin", eraGroup = EraGroupDto.ROMANTIC_IMPRESSIONIST, limit = 20, offset = 0)
```

설정 단계의 예외는 `configurationResult { ApiConfig.create(...) }`로 `ApiError.Configuration`으로 바꿀 수 있다.

테스트 전용 loopback: `ApiConfig.createForLoopbackTest`는 `internal`이며 `localhost`/`127.0.0.1`/`::1`에만 평문 HTTP를 허용한다. production 소스에 존재하지만 앱 코드에서 호출되지 않는다(검증 기록 참조). `internal`이 Release 바이너리에서 제거된다는 뜻은 아니다.

## 4. 새 Endpoint 추가 절차

1. 실제 Backend Router/Schema를 읽어 계약을 확인한다(임의 필드 추가 금지).
2. DTO를 작성한다(기본값 없음, nullable과 필수 구분, 정확한 wire value).
3. `ClassicFyApi`에 Retrofit 메서드를 추가한다(상대 경로, DTO 직접 반환).
4. Backend 인증 요구를 확인해 필요하면 `@RequiresAuth`를 붙인다. 공개 Endpoint에는 붙이지 않는다. **새 Endpoint마다 인증 여부를 테스트로 확인한다.**
5. Repository에서 `executeApiCall { api.xxx() }`로 호출한다.
6. MockWebServer 계약 테스트(Method/Path/Query/헤더/필드/오류)를 작성한다.
7. JVM 전체 회귀와 필요한 빌드를 실행한다.

## 5. 공통 오류 처리

- `ApiResult.Success(data)` / `ApiResult.Failure(error)`. 정상 빈 목록은 Success. 로딩·빈 화면 같은 UI 상태는 UI 계층의 책임이다.
- 분류: `AuthenticationRequired`(로컬 토큰 없음, 요청 미전송) ≠ `Unauthorized`(HTTP 401). 그 외 `Forbidden` 403, `NotFound` 404, `Conflict` 409, `Validation` 422, `ServiceUnavailable` 503, `ServerError` 그 외 5xx, `UnexpectedHttp`, `Timeout`, `Network`, `ResponseContract`(2xx인데 DTO 불일치), `ForeignOrigin`, `Configuration`. HTTP 상태 코드는 `httpStatus`로 보존한다.
- `CancellationException`은 항상 재전파한다. 예상 밖 프로그래밍 예외는 잡지 않고 전파한다.
- 자동 재시도·토큰 갱신·재인증은 없다.
- 오류 본문 파싱은 16KB 읽기, 텍스트 200자, 검증 항목 20개, `loc` 10개로 제한하고 제어문자를 제거한다. **Retrofit이 오류 본문을 미리 버퍼링하므로 이 제한은 전체 HTTP 응답 메모리의 상한이 아니다.**
- 서버 `detail`은 신뢰할 수 없는 텍스트이며 비밀값이 포함될 수 있다. 규칙:
  - `ApiError` 전체나 `ErrorDetail.toString()`을 로그에 남기지 않는다.
  - 서버 `detail`을 사용자 UI에 그대로 표시하지 않는다. UI는 오류 유형별 자체 안내 문구를 쓴다.
- 알려진 정책: 알 수 없는 `EraGroup`이 하나라도 있으면 페이지 전체가 `ResponseContract`이다. 따옴표 붙은 숫자(`"3"`)는 라이브러리가 정수로 받아들인다. 일반 스레드 인터럽트는 `Timeout`으로 분류될 수 있다.

## 6. 테스트 작성과 실행

- 위치: `app/src/test/java/com/classicfy/app/data/` 아래 `remote`(`ApiConfigTest`, `JsonConfigTest`, `HttpFoundationTest`, `ClassicFyApiContractTest`, `BuildConfigApiUrlTest`), `remote/result`(`ApiErrorParserTest`, `ApiCallExecutorTest`), `repository`(`RepositoryTest`). 공용 도구는 `NetworkTestSupport.kt`, `TestApi.kt`.
- 실행:

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

- 이 테스트는 JVM + MockWebServer(루프백)이다. **실제 Backend 종단 테스트가 아니며**, 실제 네트워크·TLS·기기 동작을 검증하지 않는다.

## 7. 후속 단계 (미구현)

- Android 3단계: 실제 Supabase Auth, 사용자 프로필, `AccessTokenProvider` 연결.
- Android 4단계: 실제 카탈로그 연동과 ID 전환.
- Android 5단계: 좋아요, Cold Start 연동.
- Android 6단계: 개인화 추천 연동.
