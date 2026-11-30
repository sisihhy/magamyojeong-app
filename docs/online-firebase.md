# 온라인 Firebase 연결

## 승인과 대상

2026-11-08 사용자가 Blaze 요금제 전환 및 온라인 Auth/Firestore/Storage 연결을 승인했다. 대상 프로젝트는 magamyojung-7f7a4이며 Android 패키지는 com.jsh.magamyojeong이다. 서비스와 결제 상태는 실제 콘솔에서 확인한 뒤 완료로 기록한다. 결제 프로필 입력과 Google 약관 동의는 사용자가 직접 진행한다.

## 앱 실행 환경

일반 debug와 release는 app/google-services.json의 온라인 Firebase에 연결한다. FirebaseAuth/Firestore/Storage의 useEmulator를 호출하지 않는다. 로컬 연결 실패 시 온라인으로, 온라인 연결 실패 시 로컬로 자동 전환하지 않는다.

로컬 검증은 명시적으로 선택한다.

```sh
./gradlew assembleDebug assembleDebugAndroidTest -PfirebaseEnvironment=emulator
```

테스트용 별도 서버는 기존 firebaseEmulatorProject / firebaseEmulatorHost 옵션을 함께 사용할 수 있다. 계정/업무 UI 통합 검사는 온라인 환경에서 실행되지 않도록 차단한다.

## 서버 설정 및 배포

1. Firebase 콘솔에서 대상 프로젝트의 Blaze 연결을 완료한다.
2. Authentication의 이메일/비밀번호 제공자를 활성화한다.
3. 기본 Firestore 데이터베이스 상태와 위치를 확인한다. 기존 데이터를 지우거나 DB를 재생성하지 않는다.
4. Storage 기본 버킷을 준비한다. 새 버킷은 지역별 무료 조건을 확인한 뒤 위치를 결정하며 기존 버킷이 있다면 위치와 이름을 유지한다.
5. 버킷 생성 후 Android 설정 파일을 다시 받아 app/google-services.json의 프로젝트/버킷 정보가 맞는지 확인한다. 파일은 Git에 올리지 않는다.
6. Firebase CLI에서 같은 프로젝트에 접근할 수 있는 계정으로 로그인한다. scripts/deploy-online.sh로 Firestore 규칙·인덱스 및 Storage 규칙을 배포한다. 공개 테스트 모드 규칙은 사용하지 않는다.
7. 서로 다른 두 이메일 계정으로 가입/로그인 → 프로젝트 생성·초대 참여 → 업무 배정·조회 → 완료 및 결과 파일 제출 → 상대 계정에서 원본 다운로드를 검증한다.

온라인 계정과 프로젝트는 로컬 에뮬레이터와 별개다. 이전 데모 데이터를 자동으로 이관하지 않는다. 새 계정으로 가입하고 온라인 프로젝트를 만든 뒤 초대코드로 참여한다.

## 팀원 실행

동일한 Firebase Android 설정 파일을 팀원의 app/에 두고 빌드하거나 검증된 동일 APK를 설치한다. 온라인 상태가 확인된 APK는 인터넷만 있으면 사용할 수 있으며 노트북의 로컬 서버를 켜둘 필요가 없다.

## 완료 확인 기록

Blaze/결제 연결, Auth 제공자, 기본 DB/버킷, 규칙/인덱스 배포, 온라인 두 계정·실제 파일 교환은 각각 실제 확인 뒤 기록한다. 코드 빌드 성공만으로 온라인 연결 완료라고 판단하지 않는다.

2026-11-08 완료: Blaze 및 이메일/비밀번호 인증 활성화를 확인했다. 기존 Firestore (default)는 asia-northeast3이며 기존 데이터를 보존했다. 기본 버킷 magamyojung-7f7a4.firebasestorage.app은 사용자 승인으로 ASIA-NORTHEAST3/STANDARD에 생성했다. 최신 Android 설정 파일을 받았으며 Firestore 규칙·인덱스와 Storage 규칙 배포를 완료했다.

사용자 승인으로 Storage 서비스 계정 service-401356819263@gcp-sa-firebasestorage.iam.gserviceaccount.com에 roles/firebaserules.firestoreServiceAgent를 부여하고 실제 적용을 확인했다. 공식 역할은 datastore.entities.get만 포함하며 파일 규칙에서 프로젝트 소속과 담당자를 확인하는 데 사용한다. 일반 사용자의 전체 DB 접근을 허용하지 않는다.

온라인 SDK 통합검사 1개를 통과했다: 서로 다른 이메일 계정 가입/로그인, 팀장 프로젝트 생성, 팀원 초대코드 참여, 역할 확인, 팀장 업무 배정, 담당자 진행 시작, 실제 Storage 파일 업로드와 완료 기록, 팀장 원본 다운로드 및 바이트 일치 확인, 로그아웃 후 업무 조회 거절. IAM 적용 직후 첫 업로드는 403이었으며 권한 전파 후 재검증은 19.461초에 통과했다. 콘솔에는 이름에 ‘온라인 연결 확인’이 붙은 검증 프로젝트와 검증 계정·작은 텍스트 파일이 남는다. 기존 사용자 데이터는 변경하지 않았다.

일반 온라인 debug 앱/테스트 앱 빌드·단위검사 21개·lintDebug가 통과했다. 명시적 로컬 빌드도 확인했다. 일반 UI 검사는 온라인 데이터에 실행되지 않으며 OnlineFirebaseSmokeTest만 onlineSmoke=true를 직접 지정할 때 온라인에서 실행한다.

Android Studio에서 일반 debug를 실행하면 온라인으로 연결된다. 로컬 서버는 필요 없다. 이전 로컬 계정/데이터는 온라인으로 이관하지 않으므로 새 계정으로 가입해야 한다. 팀원은 같은 온라인 APK를 설치하거나 같은 Firebase Android 설정 파일로 빌드한다.
