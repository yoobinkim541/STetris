# 개발자 모드 통합·대전 화면 표시·#188 후속 수정 — 작업 보고

계획: `docs/superpowers/plans/2026-11-16-dev-net-overlay-v2.md` (Task 5·6·7)
브랜치: `feature/dev-net-overlay` (base `develop`)
PR: https://github.com/yoobinkim541/SE_tetris_team6/pull/189 (OPEN, MERGEABLE, 병합하지 않음)

## 작업별 커밋

| Task | 커밋 | 내용 |
|---|---|---|
| (기반) | `2779ab1` | WIP: 화면 연결 진행 중 — 컴파일되지 않는 상태로 남아 있던 커밋 |
| Task 5 | `530265c` | `Feat: [dev] 설정 토글과 --dev를 하나의 개발자 모드로 통합` |
| Task 6 | `3a0f9dc` | `Fix: [dev] RTT 표본을 이쪽 송신 기록 기준으로 계산하고 자동 기록을 200개로 제한 (#188 후속)` |
| Task 7 | `708235e` | `Feat: [dev] 로비·온라인 대전 화면에 연결 상태 줄 표시` |

푸시: `git push -u origin feature/dev-net-overlay` (force push 없음). PR #189 생성, 병합하지 않음.

## Ruling

계획과 실제 코드가 어긋난 지점과, 목표를 지키는 가장 작은 변경.

1. **Task 5의 red 실행이 WIP 컴파일 오류에 막힘.**
   `2779ab1`의 `NetDebugOverlay`가 당시 존재하지 않는 `P2pLobbyPanel.setDebugLines`/`debugLines()`를 호출해 `compileJava`가 실패했다. 계획은 "Task 7이 고친다"고 했지만 그러면 Task 5·6의 red/green 실행 자체가 불가능하다.
   → `NetDebugOverlay`에서 죽은 `P2pLobbyPanel` 호출 2곳만 제거해 컴파일을 되살리고 Task 5 red를 실행했다. 이 클래스는 Task 7에서 계획대로 새 구조(`BooleanSupplier` + `Supplier<DevRttPanel>`)로 다시 썼다. `P2pLobbyPanel`은 계획대로 손대지 않았다.

2. **WIP 테스트 `NetDebugOverlayTest`를 Task 5에서 삭제.**
   WIP 테스트 226줄이 폐기된 설계(`P2pLobbyPanel.setDebugLines`, `new NetDebugOverlay(Settings, …)`)를 검증하고 있어 컴파일이 막혔다. 계획 Task 7 Step 1이 "WIP를 새 구조에 맞게 수정"을 요구하므로, Task 5에서 파일을 내리고 Task 7에서 계획의 6개 시나리오로 새로 작성했다.

3. **`DevMode.set(boolean)` 의미 유지 범위.**
   계획: "테스트용 `set(boolean)`은 두 값을 함께 초기화하도록 유지". `set(v)`를 `flagEnabled = v; settingEnabled = false;`로 구현했다(`--dev`만 켜는 상태를 표현). 기존 `DevModeTest.onlyTheDevFlagTurnsItOn`이 그대로 통과한다.

4. **설정 변경 경로에서 `DevMode` 반영 위치.**
   계획은 `MainFrame.onSettingsChanged`에 `DevMode.setSettingEnabled(...)` + 제목 갱신 + 오버레이 갱신을 요구했다. `Main.launch`의 `frame.setTitle(... + " [개발자 모드]")`는 `MainFrame.updateTitle()`로 옮겼다(생성자에서 한 번, 설정 변경마다 다시). `Main.launch`는 설정 로드 직후 `DevMode.setSettingEnabled(settings.isDevNetworkOverlay())`만 한다.

5. **`DevRttPanel` 자동 기록 제한의 "측정 표본 보호" 해석.**
   계획의 Review Focus 5("측정 중에는 200개 제한으로 측정 표본이 잘리지 않음")와 "PONG 200개가 모이면 자동 기록으로 돌아간다"를 함께 만족시키려면, 측정이 끝난 뒤 자동 표본이 밀려 들어올 때 측정 표본을 지우면 안 된다. `protectedSamples`(측정으로 받은 표본 수)와 `measuringLeft`(남은 측정 PONG 수)를 두어, 제한은 `samples.size() - protectedSamples > AUTO_SAMPLE_LIMIT`일 때 측정 표본 뒤쪽(자동 표본)부터 지운다.

6. **RTT 표본의 `localShownNanos < inputNanos` 방어.**
   `LatencySample`이 그 조합을 거부하므로 `received = Math.max(sent.nanos(), System.nanoTime())`로 올림 처리했다(계획의 "작으면 저장값으로 올림"과 동일). `nanoTime`은 단조 증가라 실제로는 발생하지 않는다.

7. **`P2pLobbyPanel` 미수정 확인.**
   `git diff origin/develop -- src/main/java/tetris/ui/versus/P2pLobbyPanel.java` 결과 없음. `feature/versus/**`·`feature/game/**`·프로토콜 메시지(`MessageType`, `ControlPayloads`)도 변경 없음 — `SocketLobbyClient`는 기존 `PING`/`PONG` payload의 `sentAtNanos`를 읽지 않게만 바꿨다.

## 테스트 명령과 결과 (XML 기준)

| 명령 | XML 결과 |
|---|---|
| `.\gradlew.bat test --tests "tetris.DevModeTest" --no-daemon -PskipCoverage` | red: `setSettingEnabled` 심볼 없음(컴파일 실패) → green: 5 tests, 0 failures |
| `.\gradlew.bat test --tests "tetris.versus.network.LinkHealthLobbyTest" --tests "tetris.versus.ui.DevRttPanelTest" --no-daemon -PskipCoverage` | red: 2 failures (`PONG의_sentAtNanos를_바꿔도…`, `자동_기록은_최근_200개만…`) → green |
| `.\gradlew.bat test --tests "tetris.versus.network.*" --tests "tetris.versus.ui.DevRttPanelTest" --no-daemon -PskipCoverage` | 162 tests, 0 failures, 0 errors |
| `.\gradlew.bat test --tests "tetris.versus.ui.NetDebugOverlayTest" --no-daemon -PskipCoverage` | red: 20 컴파일 오류(`setDebugLines`/`debugLines`/`debugLabel` 없음) → green: 8 tests, 0 failures |
| `.\gradlew.bat check --no-daemon` | BUILD SUCCESSFUL. `build/test-results/test/*.xml` 114 suites, 1274 tests, 0 failures, 0 errors, 21 skipped |

커버리지(`build/reports/jacoco/test/jacocoTestReport.xml`): LINE **88.25%** (5324/6033), BRANCH 79.92% (2746/3436). 기준 LINE ≥ 70% 충족.

스모크(커밋하지 않은 임시 테스트, 실행 후 삭제): `.\gradlew.bat guiAcceptance --tests "tetris.versus.ui.NetDebugOverlayWiringSmokeTest"` — 실제 `MainFrame`에서
1. 개발자 모드 ON + `openP2pLobby()` → `debugOverlay.isRunning()` true, `DevRttPanel.debugLines()` 첫 줄 `[DEV] …`, 둘째 줄에 `RTT 9ms`;
2. 설정 OFF 후 `onSettingsChanged()` 경로 → 타이머 정지, 로비 줄 비움.
`build.gradle`은 스모크 필터 추가분을 되돌려 원상 복구했다(`git diff` 비어 있음).

## 수동 확인 방법

1. 설정에서 "개발자: 연결 상태 표시"를 켠다(또는 `--dev`로 실행). 창 제목에 `[개발자 모드]`가 붙는다.
2. 대전 → P2P 대전(같은 LAN) → 호스트 대기 또는 접속.
3. P2P 로비 측정 패널의 RTT 통계 아래에 4줄이 0.5초마다 갱신된다:
   `[DEV] 호스트 · 192.168.x.x · 정상` / `RTT 12ms (최소 3 / 평균 8 / 최대 21, 20회)` / `마지막 수신 …ms 전 · 수신 31/s · STATE 30/s` / `PING 140 / PONG 139`.
4. 양쪽이 "게임 시작"을 누르면 온라인 대전 화면 오른쪽 아래에 같은 4줄이 표시된다.
5. 설정으로 돌아가 토글을 끄면 열려 있던 화면의 줄이 즉시 사라지고 타이머가 멈춘다. `--dev`로 실행했다면 토글을 꺼도 개발자 모드가 유지된다.
6. 로컬 대전·싱글 게임 화면에는 어떤 줄도 나타나지 않는다.
7. 로비에서 "RTT 200회 측정"을 누르면 표본이 200개를 넘어도 잘리지 않고, 측정이 끝난 뒤 자동 기록은 다시 최근 200개로 유지된다.
