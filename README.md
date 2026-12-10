# ClassicFy Android

클래식 피아노 **연주(해석)** 를 비교해 듣고, 사용자의 취향에 맞는 연주를 추천하는 Android 앱입니다. 캡스톤 시연용 MVP입니다.

- Backend 저장소: <https://github.com/ClassicFy-Capstone/classicfy-backend> (비공개 저장소이면 접근 권한이 필요합니다)
- 앱은 Backend REST API와 Supabase Auth를 사용합니다. AI 추론 서버는 Backend가 호출하며 앱이 직접 접속하지 않습니다.

## 구현 범위

### 구현됨

| 기능 | 내용 |
|---|---|
| 인증 | Supabase Auth 이메일 회원가입·로그인·세션 복원·로그아웃 |
| 프로필 | 닉네임 조회·수정 |
| Cold Start | 시대별(바로크, 고전주의, 낭만·인상주의) 연주 A/B 선택을 서버에 저장·복원 |
| 작품 검색 | 서버 카탈로그 검색, 페이지 로딩, 제한된 한국어 별칭(작곡가·대표 작품) |
| 개인화 추천 | 작품별 연주를 사용자 취향 순위로 표시. 취향 데이터가 없으면 순위 없는 전체 목록 |
| 취향(찜) | 좋아요 등록·취소·되돌리기, 취향 연주 목록의 검색·정렬 |
| MY 취향 분석 | 서버가 계산한 시대별 키워드, 연주별 해석 특징(에너지·루바토·음의 연결감) 표시 |
| 재생 | YouTube IFrame 플레이어(하이라이트 구간 재생·일시정지·탐색 포함) |

### 부분 구현 또는 앱 내 임시 데이터

- 홈 큐레이션, A/B 비교 연주 목록, 하이라이트 목록은 앱에 내장된 목록입니다.
- 미니 플레이어와 "이어듣기" 대기열은 로컬 개발용 음원에만 연결된 코드입니다. 서버에서 받은 연주(YouTube)에는 나타나지 않으며, 음원 파일은 저장소와 APK에 없습니다.

### 구현되지 않음

- 비밀번호 변경·재설정, 회원 탈퇴
- 추천 이유 설명, 추천 만족도 피드백
- 일반적인 한국어 검색(복합 검색어, 오타 교정)
- 앱 내 Evaluation / User Study 기능
- 오프라인 사용, 로컬 음원 배포
- Release 서명과 스토어 배포 설정

## 빌드와 실행

### 필요 환경

- Android Studio와 Android SDK (compileSdk·targetSdk 37, minSdk 26)
- JDK 21 (검증에 사용한 버전)
- Gradle 9.4.1 (Wrapper 포함), Android Gradle Plugin 9.2.1, Kotlin 2.2.10
- 실행 중인 ClassicFy Backend와 그 Backend가 쓰는 Supabase 프로젝트
- 네트워크 연결

### 클라이언트 설정 3개

실제 값은 저장소에 넣지 않습니다. 팀의 비밀 관리 수단에서 받아 빌드할 때 공급합니다.

| Gradle Property | 형식 |
|---|---|
| `classicfy.apiBaseUrl` | `https://<backend-host>/` |
| `classicfy.supabaseUrl` | `https://<project-ref>.supabase.co` |
| `classicfy.supabasePublishableKey` | `sb_publishable_…` (Secret·service_role 키는 사용 금지) |

PowerShell 예:

```powershell
${env:ORG_GRADLE_PROJECT_classicfy.apiBaseUrl} = "https://<backend-host>/"
${env:ORG_GRADLE_PROJECT_classicfy.supabaseUrl} = "https://<project-ref>.supabase.co"
${env:ORG_GRADLE_PROJECT_classicfy.supabasePublishableKey} = "<publishable-key>"
.\gradlew.bat :app:assembleDebug
```

설정이 없어도 빌드는 되지만, 앱은 설정 오류 화면을 표시합니다. 다른 공급 방법은 [Backend 연동 안내 8.2](docs/backend-api-integration.md)를 참고하세요.

### 테스트

```powershell
.\gradlew.bat :app:testDebugUnitTest
```

```powershell
.\gradlew.bat :app:assembleDeviceRegressionAndroidTest "-Pclassicfy.deviceRegression=true"
```

- 단위 테스트는 JVM·MockWebServer·Fake 기반이며 실제 서버 검증이 아닙니다.
- 두 번째 명령은 계측 테스트 APK를 **빌드만** 합니다. `deviceRegression` 변형은 앱 ID가 `com.classicfy.app.testdebug`라 설치된 앱 데이터와 분리됩니다.

### 빌드 변형

- `debug`: 시연에 사용하는 변형. 앨범 표지 이미지가 포함됩니다.
- `release`: 서명 설정이 없어 `app-release-unsigned.apk`가 만들어지며, 앨범 표지 이미지가 포함되지 않습니다.

## 문서

| 문서 | 성격 |
|---|---|
| [Backend 연동 안내](docs/backend-api-integration.md) | 네트워크 계층, 인증, API 연동, 단계별 검증 기록 |
| [UI 기준선 검증 기록](docs/ui-baseline-verification.md) | 과거 시점의 기록 |
| [네트워크 기반 검증 기록](docs/network-baseline-verification.md) | 과거 시점의 기록 |
| [데모 음원 안내](docs/demo_audio/README.txt) | 로컬 전용 음원의 출처 |

## 데이터, 글꼴, 이미지, 라이브러리의 출처와 라이선스

"확인 필요"는 이 저장소에서 라이선스나 배포 권한을 확인할 근거를 찾지 못했다는 뜻입니다. 공개 배포 전에 팀이 확인해야 합니다.

### 데이터

| 항목 | 출처 | 라이선스 |
|---|---|---|
| 연주 표시 메타데이터(앨범명·길이), `atepp_performance_display_metadata.csv` | [ATEPP](https://github.com/tangjjbetsy/ATEPP) 1.2 | CC BY 4.0 (ATEPP 저장소 표기). 사용 시 [disclaimer](https://github.com/tangjjbetsy/ATEPP/blob/master/disclaimer.md) 적용 |
| 서비스 카탈로그 `atepp_catalog.csv` (YouTube 영상 매칭·특징값 포함) | 팀이 사용한 ATEPP 기반 YouTube 매칭 자료를 `tools/generate_atepp_catalog.py`로 변환 | ATEPP 부분은 위와 같음. 매칭·특징값 자료의 배포 조건은 **확인 필요** |
| 데모 음원(WAV, Git·APK에 포함하지 않음) | [MAESTRO v2.0.0](https://magenta.tensorflow.org/datasets/maestro), [ASAP](https://github.com/fosfrancesco/asap-dataset) 메타데이터 | 두 데이터셋 모두 CC BY-NC-SA 4.0 (비상업) |
| YouTube 영상 | 각 업로더, YouTube IFrame Player로 재생(영상 파일을 저장·배포하지 않음) | 각 영상의 권리와 YouTube 약관을 따름 |

ATEPP 인용: Zhang, H. et al., "ATEPP: A Dataset of Automatically Transcribed Expressive Piano Performance", ISMIR 2022.

### 글꼴

| 항목 | 출처 | 라이선스 |
|---|---|---|
| Pretendard 1.309 (Regular, Medium, SemiBold) | [orioncactus/pretendard](https://github.com/orioncactus/pretendard), © 2023 Kil Hyung-jin | SIL Open Font License 1.1 (글꼴 파일 내 표기) |

저작권 고지와 라이선스 전문: [Pretendard-OFL.txt](app/src/main/assets/licenses/Pretendard-OFL.txt) (공식 저장소 태그 `v1.3.9`의 `LICENSE`를 수정 없이 복사). 이 파일은 APK의 `assets/licenses/`에도 포함됩니다. 앱 화면에서 보여 주는 기능은 없습니다.

### 이미지

| 항목 | 라이선스·배포 권한 |
|---|---|
| 앨범 표지 `app/src/debug/res/drawable-nodpi/album_*.jpg` | **확인 필요** (배포 권한 미확인, debug 변형에만 포함) |
| MY 시대 배경 `my_*_bg.png` | **확인 필요** (출처 기록 없음) |
| 로고·런처 심볼(`classicfy_*.png`, `design-assets/`) | **확인 필요** (제작자·사용 조건 기록 없음) |
| 아이콘 `res/drawable/ic_*.xml` | **확인 필요** (출처 기록 없음) |

### 주요 라이브러리

각 라이브러리의 Maven POM에 선언된 라이선스입니다. 하위(전이) 의존성은 점검하지 않았습니다.

| 라이브러리 | 라이선스 |
|---|---|
| AndroidX (Core, Activity, Lifecycle, Navigation, Compose) | Apache License 2.0 |
| Retrofit 3.0.0, OkHttp 4.12.0 | Apache License 2.0 |
| kotlinx.serialization 1.9.0 | Apache License 2.0 |
| Ktor 3.2.2 | Apache License 2.0 |
| supabase-kt (auth-kt) 3.2.2 | MIT License |
| JUnit 4.13.2 (테스트 전용) | Eclipse Public License 1.0 |

### 이 저장소의 라이선스

저장소 자체의 `LICENSE` 파일은 없습니다(**확인 필요**).
