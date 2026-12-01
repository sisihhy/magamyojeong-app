package com.jsh.magamyojeong.data

import com.google.firebase.Timestamp
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

const val MAX_FILE_BYTES = 20L * 1024 * 1024
const val MAX_COMPLETION_LENGTH = 500
val KOREA_ZONE: ZoneId = ZoneId.of("Asia/Seoul")

enum class TaskStatus(val label: String) {
    NOT_STARTED("진행 전"),
    IN_PROGRESS("진행 중"),
    IN_REVIEW("검토 요청"),
    DONE("완료"),
}

enum class TaskPriority(val label: String) { HIGH("높음"), NORMAL("보통"), LOW("낮음") }

data class Announcement(val id: String, val projectId: String, val title: String, val body: String, val createdBy: String, val recipientIds: List<String>, val createdAt: Timestamp?, val updatedAt: Timestamp? = createdAt)

data class TaskEvent(val type: String, val createdAt: Timestamp?, val actorId: String)

data class User(val id: String, val name: String)

data class Project(
    val id: String,
    val projectName: String,
    val description: String,
    val inviteCode: String,
    val createdBy: String,
    val deadline: Timestamp?,
    val createdAt: Timestamp? = null,
    val status: String = "ACTIVE",
    val completedAt: Timestamp? = null,
) {
    val isCompleted get() = status == "COMPLETED"
    val isDeleted get() = status == "DELETED"
    fun isOverdue(today: LocalDate = LocalDate.now(KOREA_ZONE)) =
        !isCompleted && !isDeleted && deadline?.let { WorkPolicy.localDay(it).isBefore(today) } == true
}

data class Member(val projectId: String, val userId: String, val name: String, val role: String)

data class WorkTask(
    val id: String,
    val projectId: String,
    val title: String,
    val description: String,
    val assigneeId: String,
    val assigneeName: String,
    val dueDate: Timestamp,
    val status: TaskStatus,
    val requireAttachment: Boolean,
    val createdBy: String,
    val createdAt: Timestamp?,
    val completionNote: String = "",
    val completedBy: String = "",
    val completionMaterialId: String = "",
    val assigneeIds: List<String> = listOf(assigneeId),
    val priority: TaskPriority = TaskPriority.NORMAL,
    val reviewerId: String = "",
    val completionCriteria: String = "",
    val reviewNote: String = "",
    val updatedAt: Timestamp? = null,
    val progressNote: String = "",
    val submittedAt: Timestamp? = null,
    val reviewedAt: Timestamp? = null,
    val completedAt: Timestamp? = null,
    val reviewedBy: String = "",
) {
    fun isAssigned(uid: String?) = uid != null && uid in assigneeIds
}

data class Material(
    val id: String,
    val projectId: String,
    val title: String,
    val fileName: String,
    val storagePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val relatedTaskId: String,
    val uploadedBy: String,
    val sourceType: String = "FILE",
    val materialType: String = "TASK_RESULT",
    val description: String = "",
    val linkUrl: String = "",
    val updatedAt: Timestamp? = null,
    val deletionPending: Boolean = false,
)

data class Attachment(val uri: String, val name: String, val mimeType: String, val sizeBytes: Long)

data class TaskDraft(
    val title: String,
    val description: String,
    val dueDate: LocalDate,
    val assigneeId: String,
    val assigneeName: String,
    val requireAttachment: Boolean,
    val assigneeIds: List<String> = listOf(assigneeId),
    val priority: TaskPriority = TaskPriority.NORMAL,
    val reviewerId: String = "",
    val completionCriteria: String = "",
)

object WorkPolicy {
    fun deadlineLabel(days: Long): String = when {
        days < 0 -> "${-days}일 마감 지남"
        days == 0L -> "오늘 마감"
        else -> "${days}일 뒤 마감"
    }

    fun dueDate(day: LocalDate): Timestamp =
        Timestamp(Date.from(day.plusDays(1).atStartOfDay(KOREA_ZONE).toInstant().minusMillis(1)))

    fun localDay(time: Timestamp): LocalDate =
        time.toDate().toInstant().atZone(KOREA_ZONE).toLocalDate()

    fun daysLeft(task: WorkTask, today: LocalDate = LocalDate.now(KOREA_ZONE)): Long =
        java.time.temporal.ChronoUnit.DAYS.between(today, localDay(task.dueDate))

    fun ordered(tasks: List<WorkTask>): List<WorkTask> =
        tasks.sortedWith(
            compareBy<WorkTask> { it.dueDate }
                .thenBy { if (it.status == TaskStatus.IN_PROGRESS) 0 else 1 }
                .thenBy { it.createdAt }
                .thenBy { it.id }
        )

    fun next(tasks: List<WorkTask>, uid: String): WorkTask? =
        ordered(tasks.filter { it.isAssigned(uid) && it.status != TaskStatus.DONE }).firstOrNull()

    fun orderedProjects(projects: Collection<Project>, tasks: Map<String, List<WorkTask>>, uid: String): List<Project> =
        projects.sortedWith(
            compareBy<Project> { next(tasks[it.id].orEmpty(), uid) == null }
                .thenBy { next(tasks[it.id].orEmpty(), uid)?.dueDate }
                .thenBy { it.createdAt }
                .thenBy { it.id }
        )

    fun validateCompletion(
        task: WorkTask,
        uid: String,
        note: String,
        attachment: Attachment?,
    ): String? =
        when {
            !task.isAssigned(uid) -> "담당자만 완료 보고를 제출할 수 있어요."
            task.reviewerId.isBlank() || task.isAssigned(task.reviewerId) -> "완료 요청 전에 담당자가 아닌 검토자를 지정해 주세요. 팀장에게 업무 수정을 요청할 수 있어요."
            task.status != TaskStatus.IN_PROGRESS -> "진행 중인 업무만 완료할 수 있어요. 먼저 업무를 시작해 주세요."
            note.trim().isEmpty() -> "완료 내용을 입력해 주세요."
            note.trim().length > MAX_COMPLETION_LENGTH -> "완료 내용은 500자 이내로 작성해 주세요."
            task.requireAttachment && attachment == null -> "이 업무는 결과 파일이 필수예요."
            attachment != null &&
                (attachment.sizeBytes <= 0 || attachment.sizeBytes > MAX_FILE_BYTES) ->
                "파일 크기는 1바이트 이상 20MB 이하여야 해요."
            else -> null
        }
}
