# Cloud Firestore 데이터 기준 v1.0

## 공통 저장 약속

- 최상위 컬렉션 이름은 아래 이름을 그대로 쓴다. 필드는 camelCase를 사용한다.
- 문서 ID는 Firestore 문서 경로의 ID다. taskId 등은 앱 모델에서 snapshot.id로 만든다. 문서 내부에 같은 ID 필드를 중복 저장하지 않는다.
- 관계 필드 projectId, assigneeId 등은 해당 문서 ID 문자열을 저장한다.
- 필수는 항상 저장한다. 선택 필드는 기본적으로 생략한다. 해제는 필드 삭제로 처리하고 null과 빈 문자열을 혼용하지 않는다.
- 문자열은 저장 전 양끝 공백을 제거한다. 제목·완료 내용처럼 필수 문자열은 공백만으로 저장할 수 없다.
- 필수 Boolean은 false를 기본값으로 저장한다. 배열은 값이 없으면 []다.
- createdAt, updatedAt, completedAt, respondedAt, joinedAt은 신뢰할 수 있는 서버 시각을 사용한다.
- dueDate와 프로젝트 deadline은 사용자가 고른 날짜의 한국 시간 23:59:59.999를 나타내는 Timestamp다. 모든 D-Day와 날짜 범위는 Asia/Seoul 기준으로 계산한다.
- 회의 startAt/endAt은 실제 시간의 Timestamp다. endAt > startAt이어야 한다.
- 상태값은 코드의 공통 상수로 정의한다. UI 문구를 DB 상태값으로 저장하지 않는다.
- assigneeName을 저장하면 당시 표시 이름의 스냅샷으로 취급한다. 권한은 이름으로 판단하지 않는다.

## users/{userId}

- name: String, 필수
- email: String, 이메일 계정인 경우 필수
- createdAt: Timestamp, 필수

userId는 Auth UID다. 비밀번호를 저장하지 않는다. teamId와 role을 users에 저장하지 않는다.

## projects/{projectId}

- projectName: String, 필수
- description: String, 선택
- deadline: Timestamp, 선택 — 미설정 허용
- inviteCode: String, 필수 — 발급·참여 처리 서비스가 유일성을 보장
- createdBy: String, 필수 — users ID
- createdAt: Timestamp, 필수
- updatedAt: Timestamp, 필수

팀과 프로젝트를 별도 개념으로 운영하지 않는다. teams/name/teamName이라는 별칭을 새로 저장하지 않는다. 생성자 등록과 leader 멤버십 생성은 원자적으로 처리한다.

## project_members/{membershipId}

- projectId: String, 필수
- userId: String, 필수
- role: String, 필수 — LEADER 또는 MEMBER
- responsibility: String, 선택
- joinedAt: Timestamp, 필수

동일 projectId+userId는 한 문서다. membershipId는 공통 헬퍼에서 encodeURIComponent(projectId) + ':' + encodeURIComponent(userId)로 만든다. 역할의 기준은 이 컬렉션 한 곳이다. 프로젝트당 팀장은 이 버전에서 한 명이며 팀장 위임·탈퇴는 별도 기능으로 다루지 않는다.

## tasks/{taskId}

- projectId: String, 필수
- title: String, 필수
- description: String, 선택
- assigneeId: String, 필수 — 공동 담당자 중 대표 담당자
- assigneeName: String, 필수 — 공동 담당자 표시 이름 스냅샷
- assigneeIds: String[], 필수 — 같은 프로젝트 구성원 1~8명, 중복 불가, 대표 포함
- priority: String, 필수 — HIGH / NORMAL / LOW, 기본 NORMAL
- reviewerId: String, 필수 — 같은 프로젝트 구성원, 기본 팀장
- completionCriteria: String, 필수 — 완료 기준, 미입력 시 빈 문자열
- progressNote: String, 선택 — 진행 상황 1~500자
- dueDate: Timestamp, 필수
- status: String, 필수 — NOT_STARTED / IN_PROGRESS / IN_REVIEW / DONE
- requireAttachment: Boolean, 필수, 기본 false
- createdBy: String, 필수
- createdAt: Timestamp, 필수
- updatedAt: Timestamp, 필수
- completionNote: String, 제출 후 필수, 1~500자
- completedBy: String, 제출 후 필수 — 실제 제출자
- submittedAt: Timestamp, 제출 후 필수
- reviewedBy: String, 검토 후 기록 — 지정 검토자
- reviewedAt: Timestamp, 검토 후 기록
- reviewNote: String, 검토 의견 — 보완 시 1~500자 필수, 제출 시 초기화
- completedAt: Timestamp, DONE일 때 필수 — 승인 시각, 보완·재개방 시 삭제

신규 등록은 NOT_STARTED, 진행 시작은 IN_PROGRESS, 결과 제출은 IN_REVIEW, 지정 검토자 승인은 DONE이다. 보완 요청·팀장 재개방은 IN_PROGRESS로 돌아간다. 완료 이전 completedAt은 없다. requireAttachment=true이면 제출 시 연결된 TASK_RESULT 파일이 필요하다. 결과 제출과 materials 생성은 원자적 저장이다. 검토 요청 중 일반 수정은 금지한다.

기존 단일 담당자 데이터는 assigneeIds 누락 시 [assigneeId], priority 누락 시 NORMAL, 완료 기준 누락 시 빈 문자열로 읽는다. 기존 reviewerId 누락 업무는 프로젝트 생성자인 팀장으로 표시하고 최초 검토 요청 시 reviewerId를 저장한다. 이 경우 보안 규칙은 실제 LEADER 멤버십을 검증한다. 기존 DONE 기록은 완료 상태를 보존한다. 기존 업무를 팀장이 수정하면 새 배정 필드도 저장한다. 각 수정·제출·검토는 updatedAt을 비교한다.

## materials/{materialId}

- projectId: String, 필수
- title: String, 필수
- description: String, 선택
- sourceType: String, 필수 — FILE / LINK
- materialType: String, 필수 — SHARED / TASK_RESULT
- uploadedBy: String, 필수
- createdAt: Timestamp, 필수
- updatedAt: Timestamp, 필수
- fileName: String, FILE일 때 필수
- storagePath: String, FILE일 때 필수
- mimeType: String, FILE일 때 필수
- sizeBytes: Number, FILE일 때 필수
- linkUrl: String, LINK일 때 필수 — http/https 주소
- relatedTaskId: String, TASK_RESULT일 때 필수

SHARED에는 relatedTaskId가 없다. SHARED는 description(빈 문자열 허용)과 deletionPending(Boolean, 기본 false)을 함께 저장한다. 삭제 시 true로 표시한 뒤 Storage 파일을 정리하고 메타데이터를 삭제한다. 실패 시 목록과 상세에 삭제 대기를 표시해 재시도한다. 일반 FILE의 storagePath는 projects/{projectId}/shared/{uploadedBy}/{materialId}다. LINK에는 파일 필드가 없다. TASK_RESULT는 FILE이며 해당 업무와 같은 projectId여야 한다. 파일 원본은 Storage, 경로와 메타데이터는 Firestore다. 다운로드 URL은 storagePath로 얻는다. 문서/이미지 필터는 MIME으로 분류하고 링크는 sourceType으로 구분한다.

완료 보고 파일은 우선 1개로 제한한다. 일반 자료는 한 등록당 파일 하나 또는 링크 하나다. 지원 형식과 최대 크기는 최초 Storage 설정 PR에서 클라이언트·Storage 규칙·이 문서에 동일하게 확정한다.

## announcements/{announcementId}

- projectId / title / body / createdBy: String, 필수
- audience: String, 필수 — ALL / SELECTED
- recipientIds: String[], 필수 — ALL일 때 [], SELECTED일 때 작성자를 포함한 구성원 1~10명
- createdAt / updatedAt: Timestamp, 필수 — 서버 시각

선택 공지는 수신자만 읽을 수 있다. 팀장은 모든 선택 공지의 작성자이자 수신자다. 홈·목록은 ALL 쿼리와 recipientIds array-contains 현재 UID 쿼리를 합친다. 두 쿼리의 복합 인덱스는 firebase/firestore.indexes.json에 포함한다. 앱 내 공지 수신이며 notifications 문서를 별도로 생성하지 않는다.

## calendar_events/{eventId}

- projectId: String, 필수
- title: String, 필수
- eventType: String, 필수 — MEETING / GENERAL
- startAt: Timestamp, 필수
- endAt: Timestamp, 필수
- createdBy: String, 필수
- createdAt: Timestamp, 필수
- updatedAt: Timestamp, 필수
- sourcePollId: String, 투표에서 확정한 회의일 때 필수

업무 마감은 tasks.dueDate를 함께 조회하여 표시한다. 업무 생성 시 별도 calendar_events 문서를 복제하지 않는다. 투표 확정 일정은 같은 sourcePollId에 대해 하나만 생성한다.

## meeting_polls/{pollId}

- projectId: String, 필수
- title: String, 필수
- description: String, 선택
- status: String, 필수 — OPEN / CONFIRMED / CLOSED
- createdBy: String, 필수
- createdAt: Timestamp, 필수
- updatedAt: Timestamp, 필수
- optionIds: String[], 필수 — meeting_poll_options ID 2~5개, 생성 트랜잭션에서 함께 저장
- closesAt: Timestamp, 선택
- selectedOptionId: String, CONFIRMED일 때 필수

OPEN만 응답 가능하다. 응답 마감 시각이 있으면 지난 뒤 응답을 허용하지 않는다. 팀장은 응답을 보고 후보 하나를 확정하며 status=CONFIRMED와 일정 생성을 원자적으로 처리한다. CLOSED는 일정 확정 없이 투표만 종료한 상태다.

## meeting_poll_options/{optionId}

- pollId: String, 필수
- projectId: String, 필수 — 소속 검증용
- startAt: Timestamp, 필수
- endAt: Timestamp, 필수

후보는 2~5개다. 후보는 등록 후 수정·삭제하지 않는다. 새 투표로 만든다.

## meeting_poll_responses/{responseId}

- pollId: String, 필수
- projectId: String, 필수
- userId: String, 필수
- availableOptionIds: String[], 필수 — 여러 후보 선택 가능, 중복 금지
- respondedAt: Timestamp, 필수

문서 ID는 encodeURIComponent(pollId) + ':' + encodeURIComponent(userId)다. 같은 사용자의 재응답은 같은 문서를 갱신한다. 선택 ID는 해당 투표 후보만 허용한다. []는 참석 가능한 후보가 없다는 응답이다. 응답 인원은 응답 문서 수, 후보별 표 수는 그 후보를 포함한 응답 수다.

## 앱 내 알림과 notification_reads/{receiptId}

알림 항목은 접근 권한이 검증된 원본 tasks/announcements/meeting_polls/calendar_events에서 구성한다. 업무 배정·검토 요청·검토 의견, 전체/선택 공지, 진행 중 투표, 확정 회의를 표시한다. 클라이언트가 타인에게 보낼 메시지 문서를 생성하지 않는다. Functions·새 서버 제품 없이 기존 읽기 권한으로 수신 범위를 보장한다.

- userId: String, 필수 — Auth UID, 본인만 읽고 쓰기 가능
- referenceKey: String, 필수 — TYPE:원본ID
- readAt: Timestamp, 필수 — 서버 시각

receiptId는 userId + ':' + referenceKey다. 원본 발생·변경 시각보다 readAt이 앞서면 다시 읽지 않음으로 표시한다. 알림 선택은 읽음 기록 저장 성공 후 참조 상세로 이동하고, 삭제·권한 상실은 안내한다. 모두 읽음은 400건 단위 배치로 처리한다. 푸시 알림은 범위 밖이다. 이전 계획의 notifications 메시지 컬렉션은 사용하지 않으며 타인 메시지 생성 권한은 열지 않는다.

## 원자성·파일 실패·중복 방지

프로젝트 생성+생성자 멤버십, 완료 보고+결과 자료 메타데이터, 투표 확정+회의 일정은 각각 원자적 저장 단위다. 업무 완료와 결과 자료 연결에는 Firestore batch/transaction 및 보안 검증을 사용한다. Storage 파일 업로드와 Firestore 저장은 한 트랜잭션이 아니므로 업로드 성공 후 메타데이터 저장 실패 시 재시도 또는 고아 파일 정리가 필요하다. 완료 보고 입력과 선택 파일을 보존하고 중복 제출을 막는다.

## 접근 규칙·쿼리·인덱스

클라이언트는 선택 projectId로 조회하고, 보안 규칙은 실제 멤버십을 별도 확인한다. 다른 프로젝트 담당자 배정·자료 연결을 막는다. 사용자는 자기 역할이나 소속을 임의로 쓰지 못한다. 담당자의 상태 변경 요청은 허용 필드만 변경할 수 있으며 담당자·등록자·프로젝트를 바꿀 수 없다.

Firestore 쿼리와 필요한 복합 인덱스는 담당 기능 PR에서 함께 기록한다. 담당자가 쿼리의 where/orderBy 조건을 명시하고 실제 필요한 인덱스를 버전 관리한다. 동일 데이터의 최종 쓰기 함수와 규칙은 한 곳에서 관리한다.

## 중간발표 구현 보충

상세는 docs/midterm-demo.md를 따른다. project_members에는 displayName 스냅샷과 MEMBER 가입 검증용 joinCode를 추가한다. project_invites/{code}에는 projectId/createdBy를 저장해 코드 중복 방지와 가입을 검증한다. tasks.completionMaterialId는 첨부 완료 결과를 materials 문서와 원자적으로 연결하는 선택 필드다. 파일 최대 크기는 20MB로 확정한다. 이번 발표의 보안 규칙은 해당 네 기능만 허용하며 미구현 기능을 위해 포괄 쓰기를 열지 않는다.

## 2026-11-20 회의 등록 확장

calendar_events에는 meetingMode(IN_PERSON/ONLINE), location(최대500자), memo(최대2000자), attendeeIds(중복 없는 최대10명), reminderMinutes(-1/0/5/10/30/60)를 선택 필드로 추가한다. 기존 데이터는 대면/빈문자열/기존 프로젝트 구성원/알림없음 기본값으로 읽는다. 바로 등록은 GENERAL 일정으로 저장하고 투표 확정은 기존 MEETING/sourcePollId 원자 저장을 유지한다.

meeting_polls에는 attendeeIds 선택 필드를 추가한다. 누락/빈 목록인 기존 투표는 기존처럼 프로젝트 구성원 전체가 대상이다. 신규 화면에서는 실제 현재 구성원 중 1~10명을 필수로 선택한다. 이 목록은 투표/일정의 대상만 좁히며 프로젝트 멤버십이나 읽기 권한을 새로 부여하지 않는다. 서버는 목록 형태·길이·중복을 검증하고, 응답은 실제 프로젝트 구성원이며 선택 대상인 본인만 허용한다. 후보 5개+참석자별 문서 조회가 규칙 한도를 초과하지 않도록 대상 선택 자체에 개별 멤버십 조회를 추가하지 않는다. 클라이언트는 저장 직전 현재 구성원 ID와 대조한다.

앱 내 일정 알림은 원본 일정에서 선택한 분 전 시각과 현재 시각을 비교해 목록을 구성한다. 읽음은 기존 notification_reads를 사용한다. 시작 전 시각이 지난 후부터 종료 전까지 앱을 열어 사용하는 동안 확인할 수 있으며 30초 단위로 화면을 새로 계산한다. OS 푸시/백그라운드 전송은 하지 않는다. 미응답 재촉은 팀장이 명시적으로 누르면 기존 선택 공지로 전송한다.
