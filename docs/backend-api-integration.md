# ClassicFy Android — Backend API 연동 기반 사용 안내

## 1. 목적과 현재 상태

- Android 2단계에서 구축한 네트워크 계층의 구조와 사용 규칙을 기록한다. 이후 3~6단계 개발의 기준 문서이다.
- 2단계 API: Health(`GET /health`), Composition 목록(`GET /api/v1/compositions`).
- 3단계(완료): 실제 Supabase Auth 로그인·회원가입·세션 복원·로그아웃과 사용자 프로필 API(`POST /api/v1/users/me/initialize`, `GET`/`PATCH /api/v1/users/me`)가 앱 실행 경로에 연결되었다. 구조·설정·검증 결과는 [8장](#8-supabase-auth와-사용자-프로필-android-3단계)을 참고한다.
- 4단계(완료): 실제 Catalog API 4종(작품 검색·작품 상세·작품별 연주 목록·연주 상세) 연동과 Backend ID 전환. [9장](#9-실제-카탈로그-연동과-id-전환-android-4단계)을 참고한다.
- 5단계(완료): 좋아요 API 3종과 Cold Start API 2종 연동. 선호 데이터를 실제 서버에 저장·조회·복원한다. [10장](#10-좋아요와-cold-start-서버-연동-android-5단계)을 참고한다.
- 실제 취향 분석과 개인화 추천은 6단계(AI 서버 연동)에서 연결한다.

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
| `remote.HttpClientFactory` | 공유 OkHttp Client 생성. 재시도·Redirect 끔, 유휴 연결 60초 후 폐기(9.6), 로깅 인터셉터 없음 |
| `remote.RetrofitFactory` | Retrofit 생성(kotlinx.serialization Converter) |
| `remote.auth.AccessTokenProvider` / `NoAccessToken` / `@RequiresAuth` | 토큰 공급(동기, 메모리 값)과 인증 필요 표시 |
| `remote.auth.AuthInterceptor` | `@RequiresAuth` 메서드에만 Bearer 첨부, 다른 Origin 차단 |
| `remote.dto.*` | `HealthResponseDto`, `HealthStatusDto`, `CompositionDto`, `CompositionPageDto`, `EraGroupDto`, `PerformanceSummaryDto`, `PerformanceListDto`, `PerformanceDetailDto` |
| `remote.api.ClassicFyApi` | `health()`, `compositions(q, eraGroup, limit, offset)`, `composition(id)`, `compositionPerformances(id)`, `performance(id)` (카탈로그는 모두 `@RequiresAuth`) |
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

## 7. 후속 단계

- Android 3단계: 완료(8장).
- Android 4단계: 완료(9장).
- Android 5단계: 완료(10장).
- Android 6단계: 개인화 추천 연동.

## 8. Supabase Auth와 사용자 프로필 (Android 3단계)

### 8.1 구성

| 위치 | 역할 |
|---|---|
| `data.auth.SupabaseAuthGateway` / `AuthSessionCoordinator` | supabase-kt로 로그인·가입·갱신·로그아웃. 세션 세대(generation)로 이전 세션의 응답을 무시 |
| `data.auth.session.EncryptedSessionStore` | 세션을 기기 암호화 저장소에만 보관(평문·로그·SavedState·Navigation 인자 금지) |
| `remote.auth.AuthInterceptor` + `SessionBinding` | 요청마다 사용자·세대를 묶어 Bearer 첨부. 401이면 세션 거부 처리. 같은 Origin에만 첨부 |
| `data.repository.UserRepository` / `data.profile.UserProfileCoordinator` | 프로필 initialize·조회·닉네임 수정. 응답의 `userID`가 현재 사용자와 다르면 사용하지 않음 |
| `session.ClassicFyAppSession` / `AppSessionHolder` | 프로세스당 1개. `AppGate`가 매번 현재 세션으로 계산되어, 현재 사용자·세대의 프로필이 있을 때만 서비스 화면(`Ready`)을 연다 |

- 설정이 없거나 잘못되면 `AppGate.ConfigurationError` 화면이며 Mock 로그인으로 대체하지 않는다.
- 로그아웃 결과: 로컬 정리가 보장되지 않으면(`NOT_GUARANTEED`) 로그인 화면에 안내를 표시한다. 서버 응답만으로 서버 세션 폐기를 확인했다고 표현하지 않는다(`REQUEST_COMPLETED_UNVERIFIED`는 폐기 확인이 아니다).

### 8.2 실제 환경 설정 (Git에 비밀정보를 넣지 않음)

필요한 Gradle Property 3개(모두 빌드 시 형식 검증, 앱 실행 시 재검증):

| Property | 형식 |
|---|---|
| `classicfy.apiBaseUrl` | HTTPS, `/`로 끝남. 예: `https://<backend-host>/` |
| `classicfy.supabaseUrl` | `https://<project-ref>.supabase.co` (HTTPS·도메인만, IP·localhost 불가) |
| `classicfy.supabasePublishableKey` | `sb_publishable_…` (Secret·service_role·legacy JWT 키는 거부) |

- 값은 저장소의 `gradle.properties`(Git 추적)에 쓰지 않는다. 다음 중 하나로 공급한다.
  - 빌드 명령의 프로세스 환경 변수: `ORG_GRADLE_PROJECT_classicfy.apiBaseUrl` 등(검증 시 사용한 방식, 파일이 남지 않음).
  - 사용자 Gradle 설정(`~/.gradle/gradle.properties`, 저장소 밖). 모든 프로젝트에 적용되므로 `classicfy.` 접두사 외 키를 넣지 않는다.
  - `-P` 명령행 인자(셸 기록에 남을 수 있음).
- `local.properties`는 Gradle Property로 읽히지 않으므로 이 용도로 쓰지 않는다.
- DB 접속 문자열, Secret Key, 서버 SSH 키는 Android에 넣지 않는다.

PowerShell 예(값은 저장소 밖 파일이나 비밀 관리 수단에서 읽어 넣는다):

```powershell
${env:ORG_GRADLE_PROJECT_classicfy.apiBaseUrl} = "https://<backend-host>/"
${env:ORG_GRADLE_PROJECT_classicfy.supabaseUrl} = "<Supabase Project URL>"
${env:ORG_GRADLE_PROJECT_classicfy.supabasePublishableKey} = "<Publishable Key>"
.\gradlew.bat :app:assembleDebug
```

### 8.3 MVP 정책: Confirm Email OFF

- 시연용 MVP는 Supabase Confirm Email을 **OFF**로 운영한다. 가입 응답에 세션이 오면 앱은 인증 안내 없이 바로 로그인하고 프로필 initialize 후 가입 시 입력한 닉네임을 적용한다.
- ON일 때의 흐름(가입 후 인증 안내 화면, `SignUpOutcome.ConfirmationRequired`)은 코드에 남아 있으나 실제 환경에서 끝까지 검증하지 않았다. 다시 켜려면 Supabase의 Site URL/Redirect URL이 localhost가 아닌 실제 주소여야 한다.

### 8.4 실제 서버 연동 검증 결과 (STEP 7, 2026-12-03)

환경: AWS EC2 Backend(Nginx + Let's Encrypt IP 인증서, `https://<EC2 Public IP>/`), 기존 Supabase 프로젝트, Debug APK, 에뮬레이터 `Pixel_9_API_35`(Android 15), 전용 테스트 계정 A/B. 실제 UI로 확인:

| 항목 | 결과 |
|---|---|
| Android의 HTTPS IP 인증서 신뢰(우회 없음) | 통과 |
| 로그인(A) | 통과 |
| Confirm Email OFF 가입 + 자동 로그인(B), 인증 안내 화면 없음 | 통과 |
| 프로필 initialize, MY 페이지 닉네임·이메일 표시 | 통과 |
| 닉네임 수정 후 앱 재실행 시 서버 값 유지 | 통과 |
| 앱 강제 종료 후 세션 복원 | 통과 |
| 로그아웃 후 로그인 화면, 재실행해도 로그인 화면 | 통과 |
| A↔B 전환 시 이전 사용자의 프로필·이메일·시대 상태 미노출 | 통과 |
| 수집한 logcat에 토큰·키 형태 문자열 | 0건 |

JVM 테스트(MockWebServer·Fake)는 별도이며 실제 서버 검증이 아니다.

### 8.5 알려진 제한사항

1. Cold Start 상태는 아직 로컬에만 있으며(앱 재실행 시 다시 표시, 계정별 구분 없음) 실제 서버 연동은 Android 5단계에서 진행한다.
2. 가입 시 입력한 닉네임은 메모리에만 보관되어, 가입 직후 프로필 반영 전에 프로세스가 종료되면 유실될 수 있다(MY에서 다시 설정).
3. Confirm Email ON 흐름은 실제 환경에서 완전히 검증하지 않았다.
4. 실제 서버 요청 로그(Nginx)는 SSH 허용 IP 변경으로 확인하지 못했다. 서버 반영은 앱 재실행 후 서버 값으로 확인했다.
5. EC2 Public IP가 바뀌면(인스턴스 중지·시작, Elastic IP 미사용) HTTPS 인증서 재발급과 `classicfy.apiBaseUrl` 재설정·재빌드가 필요하다.
6. 인증서는 약 6일짜리(shortlived)이다. 자동 갱신 dry-run은 통과했지만 실제 첫 자동 갱신 성공은 아직 확인하지 않았다. 시연 전 만료일을 확인한다.
7. 에뮬레이터가 GPU 문제로 종료되면 소프트웨어 렌더링(`emulator -avd <AVD> -gpu swiftshader_indirect`)으로 실행한다.
8. 로그아웃 시 서버 세션 폐기 여부를 확인하지 않았으므로, 서버 토큰이 완전히 폐기되었다고 주장하지 않는다.

## 9. 실제 카탈로그 연동과 ID 전환 (Android 4단계)

### 9.1 연동 범위

| Endpoint | 앱 사용처 |
|---|---|
| `GET /api/v1/compositions?q&limit&offset` | 작품 검색(페이지 크기 20, 스크롤 끝에서 다음 페이지) |
| `GET /api/v1/compositions/{compositionID}` | 작품 정보·시대 |
| `GET /api/v1/compositions/{compositionID}/performances` | 작품별 연주 목록(서버 순서 유지) |
| `GET /api/v1/performances/{performanceID}` | 선택한 연주가 해당 작품에 속하는지 확인 |

- 네 Endpoint 모두 Bearer 인증이 필요하며 `CatalogRepository` → `ClassicFyAppSession.authorizedCall`(세션 세대 바인딩)로 호출한다. 사용자 전환·로그아웃 후 늦게 도착한 응답은 버린다.
- 작품 화면은 작품·연주 목록·(선택 연주가 있으면) 연주 상세를 동시에 요청하고 모두 성공해야 표시한다. 연주 상세의 `compositionID`가 다르거나 404이면 선택만 해제한다.
- 주요 클래스: `ui.catalog.CatalogSearchController`, `WorkPerformancesLoader`, `CatalogLoadViews`, `RemoteCatalogMapping`, `KoreanCatalogQuery`.

### 9.2 Backend ID 규칙

- 작품: `composition_{composition_id}` (예: `composition_655`, 앞자리 0 없음).
- 연주: `performance_{int(perf_id)}` (예: ATEPP `perf_id` `03104` → `performance_3104`).
- 앱은 위 정규 형식(`0|[1-9][0-9]{0,8}`)의 ID만 서버로 보낸다. 기존 Mock ID(`bach_goldberg`, `asap_…` 등)는 전송하지 않는다.
- 번들 CSV(`atepp_catalog.csv`)와 홈·A/B·취향 분석의 로컬 상수도 같은 규칙으로 전환했다(기존 예외 작품 Clair de lune → `composition_655`). 좋아요·Cold Start·향후 AI 추천이 같은 ID를 공유한다.

### 9.3 한국어 단일 검색어 변환

- 서버 검색은 제목·작곡가명 영문 ILIKE이므로 앱이 한국어를 영문 검색어로 바꿔 보낸다.
- 범위: 작곡가 16명(베토벤, 쇼팽, 바흐 …)과 기존 앱이 제공하던 대표 작품(달빛, 월광, 골드베르크, 녹턴, 도깨비불). `드뷔시 달빛`처럼 작곡가+작품 조합은 작품명으로 바꾼다.
- 그 외 입력은 공백 정리 후 그대로(최대 100자) 보낸다. 한국어 복합 검색은 구현·평가 범위에서 제외했다.

### 9.4 실제 카탈로그와 임시 로컬 데이터

| 실제 서버 | 앱 번들(임시 로컬) |
|---|---|
| 검색 결과, 작품 정보, 작품별 연주 목록, 연주 상세 | 홈 큐레이션·A/B 비교 목록, 특징 태그(상대 지표), 검수 하이라이트 목록, 취향 분석 |

- 서버 요청이 실패해도 로컬 CSV 결과로 대체하지 않는다.
- YouTube 영상·클립 구간은 서버 값을 쓰며, 재생 가능한 값일 때만 플레이어에 전달한다. 서버 값이 검수 목록과 정확히 일치할 때만 검수된 하이라이트로 표시한다.

### 9.5 Pagination, 오류 및 재시도

- 검색은 `offset`을 받은 항목 수만큼 늘린다. 이전 검색어의 늦은 응답은 무시한다. 같은 검색어를 결과가 표시된 상태에서 다시 제출하면 요청하지 않는다.
- 첫 페이지 실패: 오류 문구와 "다시 시도"를 표시한다. 다음 페이지 실패: 기존 결과는 유지하고 그 페이지만 다시 시도한다.
- 오류 문구는 유형별 자체 안내이며 서버 `detail`은 표시하지 않는다(네트워크·Timeout / 503·5xx / 404 / 인증).
- 자동 재시도는 없다.

### 9.6 OkHttp 연결 풀 수정

- 증상: 약 75초 넘게 서버 호출이 없다가 보낸 첫 요청이 즉시 네트워크 오류로 실패하고, "다시 시도"하면 성공했다.
- 원인: 서버 Nginx는 약 75초 유휴 연결을 닫는데 OkHttp 기본 풀은 유휴 연결을 5분간 재사용한다. `retryOnConnectionFailure(false)` 정책이라 닫힌 연결을 다시 잡지 않는다.
- 수정: `HttpClientFactory`에 `.connectionPool(ConnectionPool(5, 60, TimeUnit.SECONDS))`. 유휴 연결을 서버보다 먼저 버린다. 쓰기 요청 중복 전송을 막는 기존 재시도 금지 정책은 유지한다.

### 9.7 실제 서버 검증 결과 (2026-12-03)

환경: 8.4와 같은 Backend·Supabase, 실서버 설정 Debug APK, 에뮬레이터 `Pixel_9_API_35`, 기존 테스트 계정 A(업데이트 설치로 로그인·앱 데이터 유지).

| 항목 | 결과 |
|---|---|
| 영문 검색(Chopin 등), 결과 없음 화면 | 통과 |
| 검색 다음 페이지 로딩(Chopin 55개 작품까지), 중복 ID로 인한 오류 없음 | 통과 |
| 대표 작품 3개의 작품·연주 목록·연주 정보가 서버 값·CSV 원본과 일치 | 통과 |
| 홈에서 선택한 연주가 작품 화면에서 유지(연주 상세로 소속 확인) | 통과 |
| 대표 연주 YouTube 하이라이트 클립 구간 재생·연주 전환·특징 태그 | 통과 |
| 로컬 좋아요가 실제 연주 ID로 취향 탭에 반영 | 통과 |
| 네트워크 차단 시 오류·재시도, 복구 후 재시도 성공, CSV 대체 없음 | 통과 |
| 연결 풀 수정 전 90초 유휴 후 첫 검색 요청 | 2회 중 0회 성공 |
| 수정 후 90초 유휴 후 첫 검색 요청 | 3회 중 3회 성공 |
| 수정 후 유휴 후 작품 진입(여러 API 동시 요청) | 2회 중 2회 성공 |

JVM 테스트: 422개 통과(MockWebServer·Fake 기반이며 실제 서버 검증이 아님).

### 9.8 알려진 제한사항

1. 한국어 검색은 변환 JVM 테스트만 통과했다. 실제 한국어 UI 검색은 미검증이다.
2. 한국어 복합 검색은 추가 구현 및 평가 범위에서 제외했다.
3. 실제 Pagination 동작은 확인했으나 서버 `total`과 전체 결과의 일치 여부는 확인하지 않았다.
4. Cold Start·좋아요는 5단계에서 서버 연동했다(10장). 추천은 6단계에서 연동한다.
5. Cold Start 반복 표시와 완료 후 이동 흐름은 5단계에서 수정했다(10.3).
6. Instrumentation test는 컴파일만 확인했다(실행하지 않음).
7. YouTube 재생은 대표 영상만 검증했다. 영상 삭제·임베드 제한은 외부 요인이다.
8. 유휴 연결 문제는 제한된 재현 시험(유휴 90초, 위 횟수)에서 해결을 확인했다.

### 9.9 후속 단계

- Android 5단계: 좋아요·Cold Start 서버 저장(실제 `performance_N`·`composition_N` ID 사용), Cold Start 흐름 정리.
- Android 6단계: AI 서버 기반 개인화 추천 연동.

## 10. 좋아요와 Cold Start 서버 연동 (Android 5단계)

### 10.1 연동 API

| API | 용도 |
|---|---|
| `PUT /api/v1/users/me/likes/{performanceID}` | 좋아요 등록(서버 상태 `isLiked`·`changed`·`createdAt` 반환) |
| `DELETE /api/v1/users/me/likes/{performanceID}` | 좋아요 취소 |
| `GET /api/v1/users/me/likes` | 좋아요 목록(작품명·작곡가·연주자·시대·등록 시각) |
| `GET /api/v1/users/me/cold-start` | 시대별 상태(`isCompleted`·`canStart`·`hasEmbedding`·고정 A/B 질문) |
| `POST /api/v1/users/me/cold-start/{eraGroup}/selection` | A/B 선택 저장(201 `changed:true`, 200 `changed:false`, 409 충돌) |

- 구현: `TasteDto.kt`, `TasteRepository`(Backend ID 검증, 응답 계약 검증), `TasteServerSync.kt`(초기 병렬 조회·오류 문구), `TasteSessionState`(서버 상태 반영).
- 모든 호출은 기존 `authorizedCall`로 세션에 묶인다. 이전 계정의 늦은 응답은 버린다.

### 10.2 서버 기반 선호 데이터

- 로그인 후 좋아요 목록과 Cold Start 상태를 서버에서 받아야 화면을 결정한다. 그 전에는 로딩 화면, 실패하면 오류 화면과 "다시 시도"를 표시한다. 실패를 빈 상태로 간주하지 않는다.
- 좋아요·Cold Start 상태는 기기에 저장하지 않고 앱 실행마다 서버에서 복원한다.
- 취향 탭은 서버 목록으로 표시한다. CSV에 없는 연주도 서버 메타데이터(작품명·연주자)로 표시할 수 있다(단위 테스트로만 확인).

### 10.3 Cold Start 흐름

- 최초 Cold Start: 완료된 시대가 없고 시작 가능한 시대가 있으면 시대 선택 화면을 띄운다. 시작 불가 시대는 비활성화하고, "잘 모르겠어요"는 시작 가능한 시대 중에서 고른다.
- A/B 선택 POST 성공(201·200) 후 완료 화면을 유지하고, "추천 보러 가기"로 해당 시대 탐색에 들어간다. 재실행 시 Cold Start를 다시 띄우지 않는다.
- 원인 수정: `startDestination`이 바뀌면 NavHost가 그래프를 재생성해 완료 화면이 홈으로 튀었다. 시작 화면을 `rememberSaveable`로 한 번만 계산한다.
- MY 추가 시대: MY 카드에서 A/B를 진행하고 저장 후 MY로 돌아간다. 해당 시대 카드는 "취향 분석 준비 중"이 된다.
- 같은 시대에 좋아요가 있으면 서버가 `canStart=false`를 준다. 카드에는 "준비 중"만 표시하고 진입시키지 않는다. 409 응답 시 안내 문구를 표시하고 상태를 다시 조회한다.
- A/B 선택은 자동 좋아요하지 않는다.

### 10.4 좋아요 실패 처리

- 낙관적 업데이트: 탭 즉시 반영하고, 서버 응답이 오면 서버 상태로 맞춘다. 같은 연주의 요청이 진행 중이면 추가 탭을 무시한다.
- 실패 시 이전 상태(등록 시각 포함)로 되돌리고 Snackbar로 알린다. Backend ID가 아닌 연주는 요청하지 않고 저장할 수 없다고 안내한다.
- 취향 탭 "취향 연주에서 제외했어요" 다이얼로그: 취소 실패로 행이 복원되면 다이얼로그를 닫는다(아래 10.7). 정상 취소 시 다이얼로그와 "되돌리기"는 그대로다.

### 10.5 CSV 의존성 제거 범위와 AI 미연결 상태

- 서버로 전환: 좋아요 저장·목록·복원, Cold Start 완료 여부·시작 가능 여부, MY 카드 상태.
- 앱 번들 유지: 홈 큐레이션, A/B 비교 연주 목록(서버 고정 질문과 같은 연주), 특징 태그, 하이라이트 목록.
- MY의 mock 취향 분석·키워드는 제거했다. 입력(완료 또는 좋아요)이 있는 시대는 "취향 분석 준비 중"으로만 표시한다.
- AI 서버 미연결 상태에서도 좋아요·Cold Start 저장과 복원은 동작한다(서버 임베딩 생성은 커밋 후 비동기). 실제 취향 분석과 개인화 추천은 6단계에서 연동한다.

### 10.6 Backend 제약

- Backend는 A/B에서 선택한 `performanceID` 자체를 조회 가능한 형태로 저장하지 않는다(완료 여부·임베딩만 노출). 앱은 이번 요청에서 저장한 선택만 세션 동안 기억하며, 재실행 후에는 "완료됨"만 알 수 있다.
- `eraKeyword` 등 분석 결과는 서버가 제공하지 않으며 앱도 만들어 내지 않는다.

### 10.7 검증 결과

**단위·UI 테스트 (실제 서버 아님)**

- STEP 2: `TasteRepositoryTest` 9개(MockWebServer), `TasteServerStateTest` 12개 추가. 전체 JVM 테스트 통과.
- STEP 4: JVM 테스트 443개 통과. Instrumentation `TastePerformanceListScreenTest` 중 관련 3개 실행 통과(신규 `removalNoticeClosesWhenAFailedUnlikeIsRolledBack` 포함). Debug 빌드 성공.

**실제 서버 검증 (STEP 3, 2026-12-03)**

환경: 9.7과 같은 Backend·Supabase, 실서버 설정 Debug APK, `Pixel_9_API_35`, 기존 테스트 계정 A(업데이트 설치로 데이터 유지).

| 항목 | 결과 |
|---|---|
| 서버 상태 조회 전 로딩, 이후 진입 화면 결정 | 통과 |
| 최초 Cold Start(바로크) → 완료 화면 유지 → 탐색, 자동 좋아요 없음, 재실행 시 홈 | 통과 |
| 작품 상세 좋아요 → 취향 탭 표시 → 재실행 후 유지 → 취소 → 재실행 후 서버 반영 | 통과 |
| 취향 탭 "되돌리기" 후 재실행 시 서버에 좋아요 유지 | 통과 |
| MY 추가 시대 Cold Start(고전주의) → MY 복귀, "준비 중", mock 키워드 없음 | 통과 |
| 낭만·인상주의 좋아요 → 카드 진입 차단(재실행 후에도) → 취소 후 다시 시작 가능 | 통과 |
| 오프라인 좋아요 취소 → 롤백 + Snackbar | 통과 |
| 초기 조회 중 네트워크 차단 → 오류 화면 → 복구 후 다시 시도 성공 | 통과 |

**생략한 검증과 사유 (완료로 간주하지 않음)**

- 계정 A/B 선호 데이터 분리: 계정 B 로그인 정보가 없고 새 계정 생성을 하지 않았다. 단위 테스트로만 확인.
- CSV에 없는 연주의 실서버 좋아요: UI에서 해당 연주를 쉽게 찾을 수 없었다. 단위 테스트로만 확인.
- 실제 409 재현: 차단된 시대는 UI에서 진입할 수 없어 자연 재현이 불가능했다. 단위 테스트로만 확인.

**다이얼로그 수정 (STEP 4)**

- 결함: 오프라인 취소 실패 시 롤백·Snackbar는 정상이나 "제외했어요" 다이얼로그가 남았다.
- 수정: `TastePerformanceListScreen`에서 대기 중인 제외 대상이 목록에 다시 나타나면(롤백) 다이얼로그를 닫는다. 상태 관리 구조는 바꾸지 않았다.
- 실서버 확인: 정상 취소 시 다이얼로그 유지·되돌리기 동작, 오프라인 취소 시 좋아요 복원과 다이얼로그 닫힘. 검증용 좋아요는 정리했다.

### 10.8 최종 상태와 후속 단계

- 테스트 계정 A: 바로크·고전주의 Cold Start 완료(초기화하지 않음), 낭만·인상주의 미완료(6단계 AI 연동 검증용), 좋아요 0개.
- Android 6단계: AI 서버 기반 취향 분석·개인화 추천 연동.
