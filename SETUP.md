# 개발 환경과 실행

업데이트: 2026-11-08. 사용자가 온라인 Firebase와 Blaze 전환을 승인했다. 일반 실행은 온라인용이며 실제 서비스 준비·확인 상태는 [온라인 연결 가이드](docs/online-firebase.md)를 따른다. 기존 로컬 시연은 별도로 선택할 수 있다.

## 기술·버전

- Android Studio / Kotlin 2.3.0 / XML Views와 AppCompat
- ViewBinding, Fragment + Navigation 2.6.0, RecyclerView 1.2.1. 수업 실습과 같은 화면 API를 사용한다.
- Android Gradle Plugin 8.11.2 / Gradle Wrapper 8.13
- compileSdk 36 / targetSdk 36 / minSdk 26
- Gradle과 Firebase 에뮬레이터 실행 JDK 21 권장. Java/Kotlin 바이트코드 타깃은 11이다.
- namespace/applicationId: com.jsh.magamyojeong
- Firebase BoM 34.19.0. 기존 Analytics와 중간발표용 Auth/Firestore/Storage SDK.
- Firebase CLI 14.14.0, Node.js 20 이상.

## 새 PC 실행

1. 저장소를 clone하고 Android Studio로 루트를 연다.
2. SDK Manager에서 Android SDK 36을 설치하고 Gradle JDK 21을 선택한다.
3. 대상 온라인 프로젝트 magamyojung-7f7a4의 Android 설정 파일을 app/google-services.json에 둔다. 온라인 Auth/Firestore/Storage가 준비되어 있어야 한다.
4. Android 기기/API 26 이상 에뮬레이터에서 debug를 Run한다. 일반 실행은 인터넷으로 온라인 Firebase에 연결한다. 로컬 서버는 필요하지 않다.
5. 첫 화면에서 이메일·비밀번호로 로그인한다. 처음 사용하는 팀원은 회원가입에서 이름·이메일·비밀번호·비밀번호 확인을 입력한다. 전체 홈 우측 사용자 아이콘에서 로그아웃할 수 있다. 앱을 새로 시작할 때는 자동 로그인하지 않는다. 같은 서버의 같은 이메일 계정으로 직접 로그인하면 동일한 Auth UID와 프로젝트 소속을 사용한다.

명령행 빌드·검증:

```sh
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
# Firebase 서버와 Android 에뮬레이터가 실행 중일 때
python3 scripts/check-all-emulators.py
./gradlew connectedDebugAndroidTest -PfirebaseEnvironment=emulator
```

환경이 준비되지 않아 실행하지 못한 검사는 미실행으로 기록한다.

## 설정 파일·과금

일반 debug/release는 app/google-services.json과 온라인 서비스 설정이 필요하다. 설정 파일은 Git에 올리지 않는다. 사용자가 Blaze와 온라인 서비스 연결을 승인했으며 실제 결제 프로필 입력·Google 약관 동의는 직접 완료한다. 콘솔 상태 확인 없이 전환 완료로 간주하지 않는다.

로컬 검증: scripts/start-emulators.sh를 실행한 뒤 ./gradlew assembleDebug -PfirebaseEnvironment=emulator로 빌드한다. 이 경우에만 google-services.json 없이 demo-magamyojung/10.0.2.2에 연결한다. Android Studio 로컬 검증도 firebaseEnvironment=emulator 속성을 명시해야 한다.

Firebase 데이터·파일은 .emulator-data로 로컬 내보내기/불러오기를 할 수 있다. 이 디렉터리는 Git에서 제외한다. 강제 종료 시 내보내기가 실패할 수 있다.

## 파일과 코드

결과파일은 1개, 20MB 이하이며 실제 선택 파일의 MIME과 원본을 유지한다. 미리보기 앱이 없는 형식은 공유·저장 경로를 제공한다. 공통 모델·저장소·선택 사용자/프로젝트·화면 계층의 실제 경로는 docs/midterm-demo.md에 기록했다. Firebase 규칙은 firebase/ 아래에서 버전 관리한다.

## 추가 합의

최종 발표 기능 담당자, 파일 형식의 세부 제한, 운영 서비스 도입·비용 및 계정 연결 정책은 이후 이슈에서 정한다. 최초 네 기능과 무료 에뮬레이터 시연 이후 사용자가 온라인 Firebase 및 Blaze 전환을 추가 승인했다.

팀원 계정은 연결한 Firebase 서버 안에서 공유된다. 각 PC가 별도로 실행한 로컬 서버의 계정·데이터는 자동 공유되지 않는다. 일반 debug는 온라인 연결용이다. 로컬 검증 앱은 firebaseEnvironment=emulator로 별도 빌드한다. 같은 PC의 두 Android 에뮬레이터나 같은 서버에 연결한 기기로 시연한다. 자세한 계정 흐름은 docs/authentication.md를 따른다.

## 기본 로컬 서버와 분리한 검증

사용자가 실행 중인 9099/8080/9199 포트를 유지하며 별도 서버를 실행할 수 있다.

```sh
npx firebase-tools@14.14.0 emulators:start --project demo-magamyojung --config firebase.test.json --only auth,firestore,storage
MAGAM_AUTH_PORT=9098 MAGAM_FIRESTORE_PORT=8088 MAGAM_STORAGE_PORT=9198 python3 scripts/check-all-emulators.py
./gradlew connectedDebugAndroidTest -PfirebaseEnvironment=emulator -PfirebaseAuthPort=9098 -PfirebaseFirestorePort=8088 -PfirebaseStoragePort=9198
```

일반 앱 실행과 온라인 APK는 이 테스트 포트 속성을 사용하지 않는다. 운영 서버는 별도 실행 명령 없이 Firebase에서 동작한다.
