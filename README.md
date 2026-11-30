# smart-app-team-project
2-2 스마트앱 프로젝트

## Firebase 설정

- Android 패키지 `com.jsh.magamyojeong`을 Firebase 프로젝트에 연결합니다.
- Firebase Android BoM으로 SDK 버전 호환성을 관리합니다.
- 운영 Firebase 연결은 기존 Google Analytics 설정을 유지합니다. 일반 debug는 온라인 Firebase에 연결하며, 로컬 검증은 -PfirebaseEnvironment=emulator로 선택합니다.
- Auth/Firestore/Storage 의존성은 중간발표 기능을 위해 추가했습니다. 사용자 승인에 따라 기존 프로젝트의 Blaze 및 온라인 Auth/Firestore/Storage를 연결했습니다. Functions 등 다른 제품은 추가하지 않았습니다.

`app/google-services.json`은 로컬 설정으로 Git에 올리지 않습니다. 명시적인 로컬 에뮬레이터 빌드만 이 파일 없이 실행합니다. 운영 release 빌드는 별도의 Firebase 설정 파일과 승인된 서비스 설정이 필요합니다.

현재 프로젝트는 사용자 승인을 받아 Blaze를 사용합니다. 파일 저장 위치는 서울(ASIA-NORTHEAST3)이며 사용량에 따라 요금이 발생할 수 있습니다.

## 팀 공통 개발 지침 v1.0 — 검토용

[실행 환경](SETUP.md)

- [기능·권한·예외 흐름](docs/requirements.md)
- [Firestore 목표 데이터 기준](docs/data-model.md)
- [화면·필터·이동 기준](docs/ui-spec.md)
- [4인 분담과 GitHub 절차](docs/workflow.md)
- [정책 결정과 이름 변경 기록](docs/decisions.md)
- [통합 확인 절차](docs/acceptance.md)
- [참고자료 안내](references/README.md)

현재 기능 범위는 사용자가 이후 확정한 docs/requirements.md의 F01~F09다. 중간발표 네 기능에 이메일 계정·온라인 Firebase, 공동 업무 검토·공지·자료실·일정·회의 투표·앱 내 알림을 확장했다. 기술은 Kotlin/XML 구조를 유지한다. 최초 계획과 이후 정책의 차이 및 최신 확인 결과는 [기능 완성 기준과 검증](docs/functional-readiness-2026-11-20.md)에 기록한다.

## 2026-11-17 협업 기능

우선순위(높음/보통/낮음), 공동 담당자·대표, 지정 검토자의 승인·보완 요청·재검토, 팀원별 진행 현황, 전체/선택 공지와 수동 리마인드를 추가했다. 실제 사용 규칙·검증·온라인 반영 상태는 [협업 기능 반영](docs/collaboration-update.md)을 따른다. 기존 즉시 완료 정책은 이 변경으로 대체한다.

## 현재 전체 기능

일반 파일·링크 등록/수정/삭제/저장, 일정 등록/수정/삭제, 회의 시간 다중 응답 투표와 확정, 개인 읽음 기록이 있는 앱 내 알림을 구현했다. 기존 업무·팀·공지 기능과 함께 실제 Firebase 저장·권한을 사용한다. 디자인은 기존 화면 구조를 유지하며 이후 수정한다. [구현·검증 기록](docs/remaining-features.md)을 확인한다.

## 중간발표 당시 50% 구현 기록

프로젝트 생성·초대코드 참여 / 업무 등록 / 업무 조회 / 업무 완료·결과 파일 제출을 구현합니다. [실행·시연·검증 가이드](docs/midterm-demo.md)를 먼저 읽어 주세요. 온라인 서비스 준비 상태와 실행은 [온라인 연결 가이드](docs/online-firebase.md)를 확인합니다. 로컬 시연은 서버 `./scripts/start-emulators.sh`, 앱 `./gradlew assembleDebug -PfirebaseEnvironment=emulator`로 실행합니다.
