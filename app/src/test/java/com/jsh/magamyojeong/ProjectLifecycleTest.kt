package com.jsh.magamyojeong

import com.jsh.magamyojeong.data.Project
import com.jsh.magamyojeong.data.WorkPolicy
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ProjectLifecycleTest {
    @Test fun deadlineDoesNotCompleteProjectAutomatically() {
        val day = LocalDate.of(2026, 12, 1)
        val project = Project("p", "프로젝트", "", "code", "leader", WorkPolicy.dueDate(day))
        assertFalse(project.isOverdue(day))
        assertTrue(project.isOverdue(day.plusDays(1)))
        assertFalse(project.isCompleted)
        assertFalse(project.copy(deadline = null).isOverdue(day))
        assertFalse(project.copy(status = "COMPLETED").isOverdue(day.plusDays(1)))
        assertTrue(project.copy(status = "COMPLETED").isCompleted)
        assertTrue(project.copy(status = "DELETED").isDeleted)
        assertFalse(project.copy(status = "ACTIVE").isCompleted)
    }
}
