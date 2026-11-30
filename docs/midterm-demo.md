# 중간발표 구현·시연 가이드

## 목표와 실제 구현 범위

팀이 정한 50% 범위는 다음 네 기능이다. 코드 줄 수 비율을 뜻하지 않는다.

1. 프로젝트 생성과 8자리 초대코드 참여: 생성자는 팀장, 참여자는 팀원. 여러 프로젝트 참여와 프로젝트별 역할 구분.
2. 업무 등록: 제목·마감·요청·담당자·결과파일 조건 저장. 팀원은 본인 업무만 등록.
3. 업무 조회: 전체 프로젝트 홈, 프로젝트 상세 홈, 전체/내 업무 범위와 상태 필터, 상세 요청·마감·파일 조건 조회.
4. 업무 완료와 결과파일 제출: 담당자 진행 시작, 완료 내용(1~500자), 선택/필수 파일 검증, 실제 업로드 후 완료 데이터·결과자료를 원자적으로 저장, 원본 다운로드·열기.

완료 보고가 성공하면 즉시 DONE이다. 팀장 승인 대기 단계가 없다. 팀장·다른 구성원은 제출 결과를 조회한다.

회의 투표·일반 자료 업로드·공지·푸시 알림·업무 수정/삭제는 아직 구현하지 않았다. 월간 캘린더와 이메일 회원가입·로그인·로그아웃은 추가 구현했다. 캘린더는 실제 업무 마감일, 팀 탭은 실제 구성원과 초대코드를 제공한다. 자료 탭은 제출된 결과파일만 조회·검색·필터한다.

## 무료 로컬 서버 실행

운영 Firebase를 활성화하지 않고 Auth/Firestore/Storage 에뮬레이터에 실제 데이터를 저장한다. Firebase CLI 14.14.0, Node.js 20 이상, JDK 21 이상이 필요하다. Android Studio의 내장 JDK 21도 사용할 수 있다.

```sh
# 저장소 루트. JAVA_HOME은 본인 PC의 JDK 21 경로로 설정한다.
./scripts/start-emulators.sh
```

Windows에서는 Git Bash로 위 스크립트를 실행하거나 PowerShell에서 `npx --yes firebase-tools@14.14.0 emulators:start --project demo-magamyojung --only auth,firestore,storage --export-on-exit .emulator-data`를 실행한다. 기존 데이터가 있으면 `--import .emulator-data`를 추가한다. Gradle 명령은 Windows에서 `.\gradlew.bat`로 실행한다.

첫 실행은 CLI와 Java 에뮬레이터 파일을 내려받는다. All emulators ready가 나올 때까지 기다린다. UI는 http://127.0.0.1:4000 에서 확인한다. Auth 9099 / Firestore 8080 / Storage 9199 포트를 사용한다. 충돌 중인 서버를 임의로 종료하지 말고 먼저 어떤 프로그램인지 확인한다.

Ctrl+C로 정상 종료하면 .emulator-data에 내보내고 다음 실행에서 불러온다. 내보낸 데이터는 개인 로컬 데이터이며 Git에서 제외한다. 강제 종료 전 내보내기가 없으면 서버 데이터가 사라질 수 있다. 파일을 포함한 데이터는 이 PC에서만 보존되며 다른 PC에 자동 공유되지 않는다.

## Android 실행

이 문서는 로컬 시연 절차다. 현재 일반 debug는 온라인 연결용이므로 로컬 검증은 firebaseEnvironment=emulator 속성으로 빌드한다. 이 경우 10.0.2.2의 에뮬레이터에 연결한다. app/google-services.json이 없어도 demo-magamyojung 전용 FirebaseApp으로 실행한다. 명시적 로컬 빌드는 실제 설정 파일이 있어도 별도의 midterm-demo 앱을 사용한다.

```sh
./gradlew assembleDebug -PfirebaseEnvironment=emulator
./gradlew testDebugUnitTest
./gradlew lintDebug
```

APK: app/build/outputs/apk/debug/app-debug.apk

두 개의 Android 에뮬레이터에서 서로 다른 이메일로 회원가입한다. 같은 서버의 동일한 이메일로 로그인하면 같은 UID와 프로젝트 소속을 사용한다. 유효한 로그인은 앱 재실행 시 복원된다. 전체 홈 우측 사용자 아이콘에서 로그아웃한다. 기존 익명 사용자는 회원가입 시 유효한 익명 계정에 이메일을 연결해 UID와 프로젝트 소속을 유지한다.

실제 기기를 USB로 시연한다면 아래 포트를 adb reverse한 뒤 호스트를 127.0.0.1로 빌드한다. 여러 기기는 각 명령에 adb -s 기기번호를 지정한다.

```sh
adb reverse tcp:9099 tcp:9099
adb reverse tcp:8080 tcp:8080
adb reverse tcp:9199 tcp:9199
./gradlew assembleDebug -PfirebaseEnvironment=emulator -PfirebaseEmulatorHost=127.0.0.1
```

## 시연 순서

1. 기기 A: 팀장 이메일로 회원가입·로그인 → 프로젝트 생성 → 초대코드 복사·공유.
2. 기기 B: 팀원 이메일로 회원가입·로그인 → 초대코드 참여. 팀 탭에서 역할을 확인한다.
3. 기기 A: + 또는 업무 탭의 등록 버튼 → 기기 B 담당자 선택 → 요청·마감 입력 → 결과 파일 필수 선택 → 저장.
4. 기기 B: 내 업무 필터 → 배정된 업무 상세 → 업무 시작하기.
5. 완료 내용만 입력하고 파일 없이 제출해 오류와 입력 보존을 확인한다.
6. 파일(20MB 이하)을 선택 → 완료 보고 제출. Firestore에는 DONE·완료 내용·처리자·시각과 materials 연결이 저장된다.
7. 기기 A: 상세에서 완료 결과 확인 → 결과 파일 다운로드·열기로 원본을 확인한다. 홈 남은 업무 수에서도 완료 건이 제외된다.
8. 앱 종료·재실행 후 같은 사용자와 저장 데이터가 유지되는지 확인한다. 에뮬레이터 서버도 정상 종료·재실행해 export/import를 확인한다.

빈 프로젝트·필터 결과 없음·잘못된 코드·다른 담당자의 읽기 전용 화면·파일 필수·500자 제한·20MB 제한도 함께 시연할 수 있다.

## 서버 통합 검증

서버 실행 후 아래 스크립트는 localhost에만 접속하여 실제 인증 사용자 3명과 별도 검증 프로젝트를 생성한다. 관리자 우회 토큰을 쓰지 않는다. 기존 시연 프로젝트를 수정하거나 지우지 않는다.

```sh
python3 scripts/check-midterm-emulators.py
```

프로젝트 생성·코드 조회·참여·업무 배정·담당자만 시작·필수 파일 검증·실제 업로드/다운로드 원본 일치·선택 파일 없이 완료·외부인 접근 거절·역할 위조 거절·완료 결과 변경 거절을 확인한다.

## 코드 위치와 서비스 의존성

- data/Models.kt: 공통 필드, 상태, 한국 날짜 경계, 정렬과 완료 조건
- data/FirebaseBackend.kt: debug 에뮬레이터/운영 연결 분리
- data/MidtermRepository.kt: 실제 SDK 읽기·쓰기·트랜잭션·파일 저장
- ui/AppViewModel.kt: 사용자·선택 프로젝트·목록·입력 상태와 역할
- ui/ScreenRenderer.kt, ui/UiComponents.kt: 기존 보라색 모바일 시안의 네이티브 화면
- MainActivity.kt: 화면 연결, 입력 모달, 파일 선택·열기
- firebase/: 현재 중간발표 기능에 허용된 Firestore/Storage 규칙

추가 SDK는 firebase-auth / firebase-firestore / firebase-storage다. 선택한 네 기능에 필요하다. 최초 구현의 무료 로컬 시연 외에 사용자가 온라인 연결·Blaze 전환을 추가 승인했다. 실제 완료 상태는 docs/online-firebase.md를 확인한다. Release는 google-services.json을 요구하며 운영 Auth·DB·파일 서비스의 설정·비용·규칙 검토를 별도로 마쳐야 한다.

## 데이터와 규칙 보충

- project_members.displayName은 목록용 이름 스냅샷이며 권한은 userId/role로 판단한다.
- project_invites/{code}는 초대코드→projectId 연결과 코드 중복 방지용 보조 컬렉션이다. 전체 코드 목록 조회는 금지한다.
- MEMBER 가입에는 joinCode를 저장해 서버 규칙에서 초대코드 소속을 검증한다.
- tasks.completionMaterialId는 첨부 결과 메타데이터를 원자적으로 연결·검증하는 선택 필드다.
- 문서 ID 조합은 이 구현의 Firebase 자동 프로젝트 ID/Auth UID를 ':'로 연결한다. 커스텀 UID 도입 시 공통 ID 헬퍼와 보안 규칙을 함께 검토한다.
- Storage 업로드 뒤 완료 트랜잭션이 실패하면 업로드 파일 삭제를 시도한다. 삭제 실패·프로세스 종료로 생긴 고아 파일의 서버 정리는 운영 전 별도 작업이 필요하다.
- Firestore 규칙은 결과 자료 메타데이터와 완료 기록 연결을 검증한다. Storage 객체의 실제 존재를 Firestore 규칙에서 직접 조회할 수 없으므로 운영 환경에서 물리 파일 존재까지 강제하려면 신뢰 가능한 서버 검증을 추가해야 한다. 앱은 실제 업로드 성공 후에만 완료를 저장한다.

## 현재 한계

- 서버는 노트북에서 실행해야 한다. APK만 설치하면 서버가 자동으로 생기지 않는다.
- 이메일 계정은 같은 서버의 같은 이메일·비밀번호로 다시 로그인해 프로젝트 소속을 복원한다. 서버를 초기화해 계정 데이터가 사라지면 복원되지 않으므로 정상 종료와 export/import를 사용한다.
- 화면 입력과 파일 선택은 화면 회전 중 ViewModel에 보존한다. OS가 프로세스를 완전히 종료한 뒤 작성 중 폼 복원은 이번 구현에 포함하지 않는다.
- 운영 배포·실제 요금제 설정·일반 자료 및 회의 기능은 이 PR에서 구현 완료로 주장하지 않는다.

## 검증 기록 — 2026-10-29

JDK 21 / Android API 36.1 에뮬레이터에서 debug APK 빌드, 업무 정책 단위테스트 13개, 네이티브 실제 파일 제출·다운로드를 포함한 UI 테스트(기존 기본 검사 포함 2개), Firebase 실제 권한·데이터/파일 원본 검증 33개 요청, Android Lint 오류 없음으로 확인했다. 운영 클라우드 배포·다른 실물 기기 검증은 수행하지 않았다.

## 로컬 서버 재시작 후 로그인 정보 만료

저장된 토큰이 유효하지 않으면 이메일·비밀번호로 다시 로그인한다. 이메일 계정을 자동으로 새 익명 계정으로 바꾸지 않는다. 로컬 서버를 종료할 때 Ctrl+C로 정상 종료해 Auth/Firestore/Storage를 함께 내보내고, 다음 실행 시 같은 `.emulator-data`를 불러온다.

예전 익명 계정의 서버 데이터가 사라진 경우에만 명시적인 회원가입 단계에서 새 이메일 계정을 만든다. 이때 이전 소속은 자동 복원되지 않으며 서버에 남아 있는 프로젝트에는 초대코드로 참여한다.
