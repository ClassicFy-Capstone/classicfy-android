# ClassicFy Android 네트워크 기반 검증 기록 (Android 2단계 STEP 5)

> **과거 시점의 기록입니다.** 2026-12-02, Android 2단계 시점의 수치와 상태이며 현재 구현을 설명하지 않습니다. 현재 상태는 [README](../README.md)와 [Backend 연동 안내](backend-api-integration.md)를 보세요.

## 1. 검증 기준

- 검증 일자: 2026-12-02 (로컬 Windows 11 개발 환경)
- 브랜치: `feature/backend-api-integration` (원격에는 미생성)
- 기준 HEAD: `227759a1ff741dc83d59caa7ed0035790e94fea6` (STEP 4 Commit). 본 검증 기록은 STEP 4 완료 Commit `227759a`의 production 코드, 테스트 및 빌드 설정을 기준으로 작성되었다.
- Android main: `f39ca1d73a770f463ccba86ec15c358c54dc9e6e`, Backend: `95bd6ed1bd22a4bd5621ea900bed3560d8f64fe2` (변경 0)
- 환경: Gradle 9.4.1, AGP 9.2.1, Kotlin 2.2.10, JDK 21, compileSdk/targetSdk 37, minSdk 26
- 해결된 네트워크 의존성(debug/release runtime classpath 동일): Retrofit 3.0.0, converter-kotlinx-serialization 3.0.0, OkHttp 4.12.0(okio 3.6.0), kotlinx-serialization-json/core 1.9.0, kotlinx-coroutines-core 1.9.0. MockWebServer 4.12.0은 unit test classpath에만 존재한다.

## 2. JVM 테스트

| 시점 | JVM 통과 | 근거 |
|---|---|---|
| Android 1단계 | 112 | 기존 기록(UI 기준선) |
| STEP 2 | 143 | 기존 보고 |
| STEP 3 | 165 | 기존 보고 |
| STEP 4 최초 / 보완 | 199 / 207 | 기존 보고 및 Commit 검증 |
| **STEP 5 (이번 실행)** | **207 passed, 0 failed, 0 errors, 0 skipped** (테스트 클래스 27개) | `:app:testDebugUnitTest --rerun-tasks`, XML 집계 |

위 과거 수치는 당시 보고에 기반한 값이며, STEP 5 수치만 이번에 새로 실행한 결과이다. 네트워크 관련 테스트는 95개(STEP 2: 31, STEP 3: 22, STEP 4: 42)이다.

## 3. 빌드와 계측 테스트 컴파일

| 변형 | 명령 | 결과 |
|---|---|---|
| Debug / Release | `:app:assembleDebug :app:assembleRelease` | 성공 |
| deviceRegression | `-Pclassicfy.deviceRegression=true :app:assembleDeviceRegression :app:compileDeviceRegressionAndroidTestKotlin` | 성공 |
| nonDebugRegression | `-Pclassicfy.nonDebugRegression=true :app:assembleNonDebugRegression :app:compileNonDebugRegressionAndroidTestKotlin` | 성공 |

계측 테스트는 **컴파일만** 확인했다. 기기·에뮬레이터 실행은 하지 않았으므로 계측 테스트 통과를 의미하지 않는다.

## 4. APK 검사

| 변형 | 크기(bytes) | 앱 ID | debuggable | 앨범 표지 | WAV | CSV |
|---|---|---|---|---|---|---|
| Debug | 43,710,721 | com.classicfy.app | 예 | 19 | 0 | 2 |
| Release(unsigned) | 36,886,352 | com.classicfy.app | 아니오 | 0 | 0 | 2 |
| deviceRegression | 43,595,642 | com.classicfy.app.testdebug | 예 | 19 | 0 | 2 |
| nonDebugRegression | 37,837,055 | com.classicfy.app.nondebugtest | 아니오 | 0 | 0 | 2 |

- 모든 변형의 minSdk 26, targetSdk 37. Manifest에 cleartext 또는 networkSecurityConfig 설정은 없다(기본 정책).
- Debug와 Release 크기는 기존 STEP 3 기록과 바이트 단위로 같았다. 이 APK는 마지막 production 소스 수정(22:13:44) 이후(22:14, 22:15)에 빌드되었고 STEP 4 클래스(`ApiCallExecutorKt`, `ApiErrorParser`, `CatalogRepository`, `HealthRepository`)가 dex에 포함되어 있음을 확인했다. 그럼에도 크기가 같은 이유는 확인하지 못했으며 추정하지 않는다. 크기 변화만으로 성능이나 다운로드 용량을 판단하지 않는다.
- Debug/Release APK의 dex와 파일 목록에 MockWebServer가 포함되지 않았다. 앨범 표지의 권리 확보는 이 검사로 확인되지 않는다.
- BuildConfig의 `API_BASE_URL`은 Debug와 Release 모두 빈 문자열(미설정)이다.

## 5. 설정·보안 점검 요약

- 운영 `ApiConfig.create`는 HTTPS만 허용한다. `createForLoopbackTest`는 `internal`이며 loopback 호스트만 허용하고, `main` 소스에서 이를 호출하는 곳이 없다.
- `@RequiresAuth`는 Composition에만 있고 Health에는 없다. 다른 Origin은 요청 전에 차단되고, Redirect는 따르지 않으며, `retryOnConnectionFailure=false`이다(실제 확인된 재시도 정책과 테스트 범위만 기록하며 모든 재전송 가능성이 없다고 주장하지 않는다).
- TrustManager/HostnameVerifier 우회, 로깅 코드, 실제 토큰·키는 network 계층 소스에서 발견되지 않았다.
- R8: `isMinifyEnabled = false`이므로 R8 적용 시 호환성은 검증하지 않았다.

## 6. 검증하지 않은 것과 알려진 한계

- 실제 Backend 종단 요청, 실제 Supabase Auth, 실제 AI 서버: 수행하지 않음
- 실제 기기·에뮬레이터 네트워크 동작, API 26 런타임: 미검증. minSdk 26 지원은 이번에 공식 문서를 다시 조회해 확인하지 않았고, Android 빌드 성공(APK minSdk 26)까지만 확인
- 실제 TLS 실패·인증서 환경: 미검증
- Supabase Kotlin SDK 도입 후 Ktor/serialization 의존성 영향: 미검증
- 따옴표 붙은 숫자 허용(직렬화 라이브러리 한계), 알 수 없는 EraGroup은 페이지 전체 실패
- 활성 코루틴의 일반 스레드 인터럽트는 Timeout으로 분류될 수 있음
- MockWebServer가 재사용 연결에서 200 빈 응답을 만드는 내부 원인 미확인
- 오류 본문 16KB 제한은 파서 범위이며 전체 응답 메모리 상한이 아님. 서버 `detail`에는 비밀값이 포함될 수 있음
- 이미 닫힌 오류 본문에서 `IllegalStateException`이 날 가능성은 미검증
- JVM loopback 테스트 함수가 Release 바이너리에 남을 수 있음(호출 경로 없음)

## 7. Evaluation과의 관계

이 기록은 소프트웨어 구현과 API 계약 검증이다. 사용자 선호 예측 성능, NDCG 등 Ranking 지표, 첫 추천 만족도, Population baseline 대비 성능, Re-ranking 개선, 만족하는 연주 발견까지의 추천 횟수는 실제 선호 데이터와 User Study를 통한 별도 Evaluation 대상이며 이번에 수행하지 않았다.
