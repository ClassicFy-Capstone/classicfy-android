# ClassicFy Android UI 기준선 검증 기록

> **과거 시점의 기록입니다.** Backend 연동 전(PR #8, `7307f6b`)의 상태이며 현재 구현을 설명하지 않습니다. 현재 상태는 [README](../README.md)와 [Backend 연동 안내](backend-api-integration.md)를 보세요.

## 1. 검증 대상

- 대상 PR: #8 (`feature/ui-refinement`, Draft 유지)
- UI 기준 HEAD: `7307f6b`
- 최종 검증 시 적용된 미커밋 변경: 테스트 환경/테스트 코드 보정, `.gitignore` 한 줄, 미사용 WAV 한 개 삭제
- 실제 기능 및 UI 코드는 변경하지 않았다.
- 현재 UI는 Backend API가 연결되지 않은 Mock 및 로컬 데이터 기반이다.

## 2. JVM 및 빌드 기록

- JVM 단위 테스트: 112 passed, 0 failed, 0 skipped
- Debug 빌드: 성공
- Release 빌드: 성공
- deviceRegression 빌드: 성공
- nonDebugRegression 빌드: 성공
- 마지막 YouTube 계측 테스트 수정은 계측 테스트 코드에 한정되어 JVM 테스트와 nonDebugRegression을 다시 실행하지 않았다. 해당 결과는 이전 실행의 기록이다.

## 3. Android 계측 검증 기록

| 실행 | 통과 | 실패 | skip |
|---|---|---|---|
| 최초 전체 (deviceRegression) | 101 | 13 | 1 |
| 1차 보완 후 전체 | 112 | 2 | 1 |
| 최종 전체 | 114 | 0 (오류 0) | 1 |

- 최종 전체 실행: BUILD SUCCESSFUL, 9분 48초
- 비디버그 전용 `NonDebugTasteResultTest` (nonDebugRegression): 1 passed, 0 failed, 0 skipped
- 전체 계측 115개 중 114개는 최종 deviceRegression 실행에서 통과했다. 의도된 skip 1개(`NonDebugTasteResultTest`)는 이전 nonDebugRegression 실행에서 별도로 통과했다. 한 번의 동일한 실행에서 115개가 모두 통과했다는 뜻이 아니다.
- JVM 112개를 포함한 총 227개 항목의 통과 기록은 서로 다른 실행 시점과 빌드 변형의 합산이다.

## 4. 실패 원인과 개선

| 원인 | 조치 |
|---|---|
| deviceRegression이 Debug 전용 리소스(앨범 표지)를 포함하지 않음 | `deviceRegression` 소스셋에 `src/debug/res` 추가 (파일 복사 없음) |
| 좁은 화면에서 "전체 보기" 탭이 화면 밖에 있어 클릭 실패 | 클릭 전 `performScrollTo()` 추가, 실제 Semantics 태그 사용 |
| 데모 작품 경로 변경(첫 작품 Scarbo)과 테스트 기대값("Clair de lune") 불일치 | 기대값을 "Scarbo"로 갱신 |
| YouTube 테스트가 WebView 중앙 합성 탭으로 재생을 시작하려 해 PLAYING에 도달하지 못함 | 실제 앱의 재생 토글 버튼 클릭으로 변경 (2개 테스트, 3개 지점) |

- 모든 기존 Assertion은 유지했다. 실제 IFrame PLAYING 확인, 재생 시작 위치 확인, 하이라이트 종료 이후 재생 지속, 연주 전환 및 화면 이탈 시 정지 확인과 기존 timeout도 그대로다.
- 기능 코드는 수정하지 않았다.
- WebView 합성 중앙 터치가 정확히 어느 계층에서 실패하는지는 **미확인**이다.
- 외부 YouTube API 및 네트워크 상태에 따라 향후 간헐 실패가 발생할 수 있다. 과거 실행에서 "YouTube API를 불러오지 못했습니다"가 간헐적으로 관찰되었다.

## 5. 실제 기기 수동 검증

사용자가 확인한 항목:

- 전체 보기 접근 및 목록 표시 정상
- YouTube 하이라이트 및 전체 영상 재생 정상
- 찜 목록 영상 재생 및 전환 시 정지 정상
- Cold Start A/B 비교 및 완료 정상
- 홈 앨범 표지 및 작품 진입 정상

위 수동 검증 대상은 2026-11-26에 설치된 기존 일반 Debug 앱이다. 최종 APK를 별도로 설치해 수행한 검증이 아니다.

## 6. APK 최적화

| 빌드 | 삭제 전 | 삭제 후 | 감소율 |
|---|---|---|---|
| Debug | 67,345,415 B | 42,847,285 B | 36.38% |
| Release | 60,834,669 B | 36,336,589 B | 40.27% |

- 위 수치는 당시 APK 파일 검사 결과이며 다운로드 용량이나 설치 후 저장공간을 의미하지 않는다.
- deviceRegression APK의 추가적인 증분 패키징 공간 문제는 원인 미확정이며 이번 검증 범위 밖이다.

## 7. 리소스 및 권리

- 앨범 표지: Debug 19개, deviceRegression 19개, nonDebugRegression 0개, Release 0개
- 삭제한 미사용 WAV는 APK에서 제외되었고, 기존 카탈로그 CSV는 보존되었다.
- 삭제한 WAV는 Git 과거 이력에 남아 있다.
- GitHub Repository는 Private임을 확인했다. 그러나 비공개 저장소라는 사실이 앨범 표지의 권리 확보를 의미하지 않는다.
- 앨범 표지의 내부 공유 및 배포 권한은 **미확인**이다.
- MAESTRO 데모 자료의 상업적 이용 문제는 후속 검토 대상이다.

## 8. 남은 검증 및 개발 범위

- 최신 APK 별도 수동 검증 미수행
- 실제 Release 런타임 폴백 및 Debug 전용 동작 전체 미검증
- WebView 합성 중앙 터치 실패의 세부 원인 미확인
- 실제 Backend API 연동 미구현
- 실제 Supabase Auth 연동 미구현
- 실제 개인화 추천 및 Re-ranking 미연동
- 실제 서비스 추천 품질 평가 미수행
- 앨범 표지 내부 공유 권한 확인 필요

이 문서는 UI 기준선의 검증 기록이며 실제 운영 서비스 출시 준비가 완료되었음을 뜻하지 않는다.
