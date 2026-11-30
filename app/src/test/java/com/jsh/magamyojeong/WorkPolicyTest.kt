package com.jsh.magamyojeong

import com.google.firebase.Timestamp
import com.jsh.magamyojeong.data.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class WorkPolicyTest {
    @Test
    fun homeDeadlineLabelsCoverTodayUpcomingAndOverdue() {
        assertEquals("오늘 마감", WorkPolicy.deadlineLabel(0))
        assertEquals("2일 뒤 마감", WorkPolicy.deadlineLabel(2))
        assertEquals("3일 뒤 마감", WorkPolicy.deadlineLabel(3))
        assertEquals("2일 마감 지남", WorkPolicy.deadlineLabel(-2))
    }

    private val day = LocalDate.of(2026, 10, 29)

    private fun task(
        id: String = "t1",
        days: Long = 0,
        status: TaskStatus = TaskStatus.IN_PROGRESS,
        owner: String = "member",
        required: Boolean = false,
    ) =
        WorkTask(
            id,
            "p",
            "업무",
            "",
            owner,
            "팀원",
            WorkPolicy.dueDate(day.plusDays(days)),
            status,
            required,
            "leader",
            Timestamp(100, 0),
            reviewerId = "leader",
        )

    private val file = Attachment("file:///cache/result", "result.txt", "text/plain", 100)

    @Test
    fun projectOrderUsesMyDeadlineThenCreationTimeAndId() {
        fun project(id: String, created: Long) = Project(id, id, "", "", "leader", null, Timestamp(created, 0))
        val projects = listOf(project("a-new", 200), project("z-old", 100), project("empty", 1), project("early", 300))
        val tasks = mapOf(
            "a-new" to listOf(task()),
            "z-old" to listOf(task()),
            "empty" to listOf(task(status = TaskStatus.DONE), task(owner = "other", days = -5)),
            "early" to listOf(task(days = -1)),
        )
        assertEquals(listOf("early", "z-old", "a-new", "empty"), WorkPolicy.orderedProjects(projects, tasks, "member").map { it.id })
        assertEquals(listOf("a", "z"), WorkPolicy.orderedProjects(listOf(project("z", 100), project("a", 100)), emptyMap(), "member").map { it.id })
    }

    @Test
    fun dueDateUsesKoreanEndOfDay() {
        assertEquals(day, WorkPolicy.localDay(WorkPolicy.dueDate(day)))
        assertEquals(
            "2026-10-29T14:59:59.999Z",
            WorkPolicy.dueDate(day).toDate().toInstant().toString(),
        )
    }

    @Test
    fun dDayIsBasedOnKoreanCalendarDay() {
        assertEquals(-1L, WorkPolicy.daysLeft(task(days = -1), day))
        assertEquals(0L, WorkPolicy.daysLeft(task(), day))
        assertEquals(3L, WorkPolicy.daysLeft(task(days = 3), day))
    }

    @Test
    fun nextExcludesDoneAndOtherAssignees() {
        val next =
            WorkPolicy.next(
                listOf(
                    task("done", -2, TaskStatus.DONE),
                    task("other", -3, owner = "other"),
                    task("next", 2),
                ),
                "member",
            )
        assertEquals("next", next?.id)
    }

    @Test
    fun sortingUsesDueDateThenDoingThenCreatedAt() {
        val sorted =
            WorkPolicy.ordered(
                listOf(
                    task("before", 0, TaskStatus.NOT_STARTED),
                    task("future", 2),
                    task("doing", 0),
                    task("overdue", -1),
                )
            )
        assertEquals(listOf("overdue", "doing", "before", "future"), sorted.map { it.id })
    }

    @Test
    fun noActiveTasksHasNoNext() {
        assertNull(WorkPolicy.next(listOf(task(status = TaskStatus.DONE)), "member"))
    }

    @Test
    fun nonAssigneeCannotComplete() {
        assertNotNull(WorkPolicy.validateCompletion(task(), "outsider", "완료", null))
    }

    @Test
    fun mustStartBeforeCompletion() {
        assertNotNull(
            WorkPolicy.validateCompletion(
                task(status = TaskStatus.NOT_STARTED),
                "member",
                "완료",
                null,
            )
        )
    }

    @Test
    fun completedTaskCannotBeSubmittedAgain() {
        assertNotNull(
            WorkPolicy.validateCompletion(task(status = TaskStatus.DONE), "member", "완료", null)
        )
    }

    @Test
    fun emptyOrWhitespaceNoteIsRejected() {
        assertNotNull(WorkPolicy.validateCompletion(task(), "member", " \n ", null))
    }

    @Test
    fun completionNoteIsLimitedTo500() {
        assertNull(WorkPolicy.validateCompletion(task(), "member", "가".repeat(500), null))
        assertNotNull(WorkPolicy.validateCompletion(task(), "member", "가".repeat(501), null))
    }

    @Test
    fun fileRequiredTaskNeedsActualAttachment() {
        assertNotNull(WorkPolicy.validateCompletion(task(required = true), "member", "완료", null))
        assertNull(WorkPolicy.validateCompletion(task(required = true), "member", "완료", file))
    }

    @Test
    fun optionalFileMayBeAbsent() {
        assertNull(WorkPolicy.validateCompletion(task(), "member", "완료", null))
    }

    @Test
    fun emptyAndOversizedFilesAreRejected() {
        assertNotNull(
            WorkPolicy.validateCompletion(task(), "member", "완료", file.copy(sizeBytes = 0))
        )
        assertNotNull(
            WorkPolicy.validateCompletion(
                task(),
                "member",
                "완료",
                file.copy(sizeBytes = MAX_FILE_BYTES + 1),
            )
        )
    }
    @Test
    fun jointAssigneeCanSubmitAndFindOwnTask() {
        val joint = task().copy(assigneeIds = listOf("member", "second"))
        assertNull(WorkPolicy.validateCompletion(joint, "second", "공동 작업 완료", null))
        assertEquals(joint, WorkPolicy.next(listOf(joint), "second"))
    }

    @Test
    fun reviewerCannotBeAnAssigneeAndReviewCannotBeResubmitted() {
        assertNotNull(WorkPolicy.validateCompletion(task().copy(reviewerId = "member"), "member", "완료", null))
        assertNotNull(WorkPolicy.validateCompletion(task().copy(reviewerId = ""), "member", "완료", null))
        assertNotNull(WorkPolicy.validateCompletion(task(status = TaskStatus.IN_REVIEW), "member", "완료", null))
    }
}
