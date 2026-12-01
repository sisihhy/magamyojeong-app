package com.jsh.magamyojeong.ui

import android.view.View
import com.jsh.magamyojeong.MainActivity
import com.jsh.magamyojeong.R
import com.jsh.magamyojeong.data.TaskPriority
import com.jsh.magamyojeong.data.TaskStatus
import com.jsh.magamyojeong.data.WorkPolicy
import com.jsh.magamyojeong.databinding.FragmentHomeBinding
import com.jsh.magamyojeong.databinding.FragmentOverviewBinding
import com.jsh.magamyojeong.databinding.FragmentTaskDetailBinding
import com.jsh.magamyojeong.databinding.FragmentWorkBinding

/** 기존 파일명을 유지하며, 뷰 생성 대신 화면 XML에 데이터와 이벤트를 연결한다. */
class ScreenRenderer(internal val activity: MainActivity, internal val vm: AppViewModel) {
    internal val uid get() = vm.user?.id.orEmpty()

    fun overview(b: FragmentOverviewBinding) = with(b) {
        val today = vm.projects.values.filter { !it.isCompleted }.flatMap { vm.tasks[it.id].orEmpty() }.count { it.isAssigned(uid) && it.status != TaskStatus.DONE && WorkPolicy.daysLeft(it) == 0L }
        greeting.text = "${vm.user?.name}님,\n${if (today > 0) "오늘 마감이 ${today}건 있어요" else "오늘의 업무를 확인해요"}"
        loadingProjects.show(vm.projectsLoading)
        val visible = vm.projects.values.filter { it.isCompleted == vm.completedProjectsSelected }
        emptyProjects.display(if (vm.completedProjectsSelected) "완료한 프로젝트가 없어요" else "진행 중인 프로젝트가 없어요",
            if (vm.completedProjectsSelected) "팀장이 완료 처리한 프로젝트를 여기서 확인할 수 있어요." else "프로젝트를 만들거나 초대코드로 참여해 보세요.", visible.isEmpty() && !vm.projectsLoading)
        projectTabs.onSelectionChanged = null
        projectTabs.setOptions(listOf(
            "진행 중 ${vm.projects.values.count { !it.isCompleted }}",
            "완료 ${vm.projects.values.count { it.isCompleted }}",
        ), listOf(R.id.active_projects, R.id.completed_projects))
        projectTabs.select(if (vm.completedProjectsSelected) 1 else 0)
        projectTabs.onSelectionChanged = { index ->
            vm.completedProjectsSelected = index == 1
            vm.overviewExpanded = false
            vm.changed()
        }
        sort.text = if (vm.completedProjectsSelected) "최근 완료 순" else "가까운 마감 순"
        val sorted = if (vm.completedProjectsSelected) visible.sortedByDescending { it.completedAt ?: it.createdAt }
            else WorkPolicy.orderedProjects(visible, vm.tasks, uid)
        if (projectList.adapter == null) { projectList.prepareList(); projectList.adapter = ProjectAdapter(vm) }
        (projectList.adapter as ProjectAdapter).apply {
            items = if (vm.overviewExpanded) sorted else sorted.take(3)
            notifyDataSetChanged()
        }
        showMore.show(sorted.size > 3 && !vm.overviewExpanded)
        showMore.text = "프로젝트 ${sorted.size - 3}개 더 보기⌄"
        showMore.setOnClickListener { vm.overviewExpanded = true; vm.changed() }
        createProject.setOnClickListener { activity.toggleProjectRegistrationMenu() }
    }

    fun home(b: FragmentHomeBinding) = with(b) {
        val notice = vm.announcements[vm.projectId].orEmpty().firstOrNull()
        noticeTitle.text = if (notice?.recipientIds?.isNotEmpty() == true) "나에게 온 공지" else "공지사항"
        noticeState.text = "전체 보기 ›"
        noticeBody.text = notice?.title ?: "등록된 공지가 없어요."
        noticeBody.setOnClickListener {
            vm.inboxFilter = 1
            vm.openInbox()
        }

        noticeState.setOnClickListener {
            vm.inboxFilter = 1
            vm.openInbox()
        }
        val tasks = vm.currentTasks
        val mine = WorkPolicy.ordered(tasks.filter { it.isAssigned(uid) && it.status != TaskStatus.DONE })
        projectCount.text = tasks.count { it.status != TaskStatus.DONE }.toString()
        myCount.text = mine.size.toString()
        val soon = mine.filter { WorkPolicy.daysLeft(it) in 1..3 }
        val other = mine.filterNot { it in soon }
        soonEmpty.show(soon.isEmpty())
        soonList.showTasks(vm,soon)
        remainingTitle.text = "내 업무 · ${other.size}개"
        remainingTitle.show(other.isNotEmpty());remainingHint.show(other.isNotEmpty())
        remainingEmpty.display("내 업무를 모두 마쳤어요", "새 업무가 배정되면 여기에 표시돼요.", mine.isEmpty())
        remainingList.showTasks(vm, other)
        createTask.show(tasks.isEmpty())
        createTask.setOnClickListener { vm.openForm(Form.TASK) }
    }

    fun work(b: FragmentWorkBinding) = with(b) {
        summary.text = "${if (vm.scopeMine) "내가 맡은 업무" else "프로젝트 업무"} · 미완료 ${vm.currentTasks.count { it.status != TaskStatus.DONE && (!vm.scopeMine || it.isAssigned(uid)) }}개"
        createTask.setOnClickListener { vm.openForm(Form.TASK) }
        // check()는 기존 리스너를 잠시 해제한 상태에서 적용해 반복 호출을 막는다.
        scopeGroup.setOnCheckedStateChangeListener(null)
        scopeGroup.check(if (vm.scopeMine) R.id.scope_mine else R.id.scope_all)
        scopeGroup.setOnCheckedStateChangeListener { _, ids ->
            vm.scopeMine = R.id.scope_mine in ids; vm.changed()
        }
        val scope = vm.currentTasks.filter { !vm.scopeMine || it.isAssigned(uid) }
        statusAll.text = "전체 ${scope.size}"
        listOf(statusBefore, statusDoing, statusReview, statusDone).forEachIndexed { index, chip ->
            val status = TaskStatus.entries[index]
            chip.text = "${status.label} ${scope.count { it.status == status }}"
        }
        val ids = listOf(R.id.status_all, R.id.status_before, R.id.status_doing, R.id.status_review, R.id.status_done)
        statusGroup.setOnCheckedStateChangeListener(null)
        statusGroup.check(ids[vm.statusFilter?.ordinal?.plus(1) ?: 0])
        statusGroup.setOnCheckedStateChangeListener { _, checked ->
            vm.statusFilter = TaskStatus.entries.getOrNull(ids.indexOf(checked.firstOrNull()) - 1)
            vm.changed()
        }
        priorityFilter.onItemSelectedListener = null
        priorityFilter.adapter = android.widget.ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item,
            listOf("모든 우선순위") + TaskPriority.entries.map { it.label })
        priorityFilter.setSelection(vm.priorityFilter?.ordinal?.plus(1) ?: 0)
        priorityFilter.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
            override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                val value = TaskPriority.entries.getOrNull(position - 1)
                if (value != vm.priorityFilter) { vm.priorityFilter = value; vm.changed() }
            }
        }
        priorityFirst.setOnCheckedChangeListener(null)
        priorityFirst.isChecked = vm.priorityFirst
        priorityFirst.setOnCheckedChangeListener { _, checked -> vm.priorityFirst = checked; vm.changed() }
        val ordered = WorkPolicy.ordered(scope.filter { (vm.statusFilter == null || it.status == vm.statusFilter) &&
            (vm.priorityFilter == null || it.priority == vm.priorityFilter) &&
            (vm.workQuery.isBlank() || it.title.contains(vm.workQuery,true) || it.assigneeName.contains(vm.workQuery,true)) })
        val tasks = if (vm.priorityFirst) ordered.sortedBy { it.priority.ordinal } else ordered
        emptyTasks.display("표시할 업무가 없습니다", "다른 상태를 선택하거나 새 업무를 등록해보세요.", tasks.isEmpty())
        taskList.showTasks(vm, tasks)
    }

    fun taskDetail(b: FragmentTaskDetailBinding) = with(b) {
        val task = vm.currentTask
        missing.display("업무를 찾을 수 없어요", "업무 목록으로 돌아가 확인해 주세요.", task == null)
        listOf(taskSummary, taskTabs, taskTabLine, taskFooter,
            resultTitle, resultCard, resultFiles, taskAction, relatedMaterials, readonlyHint,
            approveTask, requestChanges, reopenTask, shareProgress, remindTask).forEach { it.show(task != null) }
        taskDetailsContent.show(task != null && !vm.taskHistoryTabSelected)
        taskHistoryContent.show(task != null && vm.taskHistoryTabSelected)
        if (task == null) return@with
        val daysLeft = WorkPolicy.daysLeft(task)
        priorityBadge.text = "우선순위 ${task.priority.label}"
        dueBadge.text = if (daysLeft < 0) "지연 ${-daysLeft}일" else "오늘 마감"
        dueBadge.show(daysLeft <= 0)
        taskTitle.text = task.title
        taskStage.text = task.status.label
        taskStageCount.text = "${task.status.ordinal + 1} / 4"
        taskProgressSegments.removeAllViews()
        repeat(4) { index ->
            val segment = android.view.View(root.context).apply {
                background = root.context.rounded(if (index <= task.status.ordinal) Palette.primary else 0xFFE2E4E9.toInt(), 8)
            }
            taskProgressSegments.addView(segment, android.widget.LinearLayout.LayoutParams(0, root.context.dp(5), 1f).apply {
                if (index < 3) marginEnd = root.context.dp(4)
            })
        }
        val detailVisible = !vm.taskHistoryTabSelected
        fun switchTaskTab(showDetails: Boolean) {
            vm.taskHistoryTabSelected = !showDetails
            taskDetailsContent.show(showDetails)
            taskHistoryContent.show(!showDetails)
            taskTabDetails.setTextColor(if (showDetails) Palette.primary else Palette.muted)
            taskTabDetails.setTypeface(null, if (showDetails) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            taskTabHistory.setTextColor(if (showDetails) Palette.muted else Palette.primary)
            taskTabHistory.setTypeface(null, if (showDetails) android.graphics.Typeface.NORMAL else android.graphics.Typeface.BOLD)
            taskTabLine.setBackgroundColor(Palette.line)
        }
        taskTabDetails.setOnClickListener { switchTaskTab(true) }
        taskTabHistory.setOnClickListener { switchTaskTab(false) }
        switchTaskTab(detailVisible)
        taskDue.text = WorkPolicy.localDay(task.dueDate).format(java.time.format.DateTimeFormatter.ofPattern("MM.dd (E)", java.util.Locale.KOREAN))
        taskDue.setTextColor(if (daysLeft <= 0) Palette.red else Palette.ink)
        taskReviewer.text = vm.currentMembers.find { it.userId == task.reviewerId }?.name ?: "미지정"
        val assignees = vm.currentMembers.filter { it.userId in task.assigneeIds }
        val primary = assignees.find { it.userId == task.assigneeId }?.name ?: task.assigneeName
        val others = assignees.filterNot { it.userId == task.assigneeId }.joinToString(" · ") { it.name }
        taskAssignees.text = if (others.isBlank()) "$primary  ·  대표" else "$primary  ·  대표  ·  $others"
        requestContent.text = task.description.ifBlank { "요청 내용이 없어요." }
        criteriaContent.text = task.completionCriteria.ifBlank { "요청 내용을 충족하는 결과를 제출해 주세요." }
        fileCondition.text = if (task.requireAttachment) "결과 파일 제출 필수" else "결과 파일 첨부는 선택이에요"
        progressNote.text = task.progressNote.takeIf { it.isNotBlank() }?.let { "진행 상황  ·  $it" }.orEmpty()
        progressNote.show(task.progressNote.isNotBlank())
        vm.watchTaskHistory(task)
        val history = buildList {
            fun eventLabel(type: String) = when(type) {
                "SUBMITTED" -> "완료 보고를 제출하고 검토를 요청했어요"
                "APPROVED" -> "검토자가 완료를 승인했어요"
                "CHANGES_REQUESTED" -> "검토자가 보완을 요청했어요"
                "REOPENED" -> "팀장이 업무를 다시 열었어요"
                else -> "업무 상태가 변경되었어요"
            }
            vm.taskEvents.forEach { event -> event.createdAt?.let { add(it to eventLabel(event.type)) } }
            // Older tasks already have server timestamps, even without event documents.
            task.submittedAt?.takeIf { time -> vm.taskEvents.none { it.type == "SUBMITTED" && it.createdAt == time } }
                ?.let { add(it to eventLabel("SUBMITTED")) }
            task.reviewedAt?.takeIf { time -> vm.taskEvents.none { it.createdAt == time && it.type in listOf("APPROVED", "CHANGES_REQUESTED") } }
                ?.let { add(it to if (task.completedAt == it) eventLabel("APPROVED") else "검토자가 검토 결과를 남겼어요") }
            task.completedAt?.takeIf { it != task.reviewedAt }?.let { add(it to eventLabel("APPROVED")) }
            task.createdAt?.let { add(it to "${vm.currentMembers.find { m -> m.userId == task.createdBy }?.name ?: "팀원"}님이 업무를 등록했어요") }
            task.updatedAt?.takeIf { updated -> updated != task.createdAt && updated != task.submittedAt && updated != task.reviewedAt && updated != task.completedAt && vm.taskEvents.none { it.createdAt == updated } }
                ?.let { add(it to "업무 정보가 수정되었어요") }
        }.sortedByDescending { it.first }
        taskTabHistory.text = "기록 ${history.size}"
        taskHistoryList.removeAllViews()
        history.forEachIndexed { index, (timestamp, label) ->
            val row = android.widget.LinearLayout(root.context).apply { orientation = android.widget.LinearLayout.HORIZONTAL }
            val markerColumn = android.widget.LinearLayout(root.context).apply { orientation = android.widget.LinearLayout.VERTICAL; gravity = android.view.Gravity.CENTER_HORIZONTAL }
            val marker = android.view.View(root.context).apply { background = root.context.rounded(Palette.primary, 6) }
            markerColumn.addView(marker, android.widget.LinearLayout.LayoutParams(root.context.dp(10), root.context.dp(10)))
            if (index < history.lastIndex) markerColumn.addView(android.view.View(root.context).apply { setBackgroundColor(Palette.line) }, android.widget.LinearLayout.LayoutParams(root.context.dp(2), root.context.dp(48)))
            val textColumn = android.widget.LinearLayout(root.context).apply { orientation = android.widget.LinearLayout.VERTICAL; setPadding(root.context.dp(12), 0, 0, root.context.dp(18)) }
            textColumn.addView(android.widget.TextView(root.context).apply { text = label; setTextColor(Palette.ink); textSize = 14f })
            textColumn.addView(android.widget.TextView(root.context).apply {
                text = timestamp.toDate().toInstant().atZone(com.jsh.magamyojeong.data.KOREA_ZONE).format(java.time.format.DateTimeFormatter.ofPattern("yyyy.MM.dd a h:mm:ss", java.util.Locale.KOREAN))
                setTextColor(Palette.muted); textSize = 12f; setPadding(0, root.context.dp(5), 0, 0)
            })
            row.addView(markerColumn, android.widget.LinearLayout.LayoutParams(root.context.dp(12), android.widget.LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(textColumn, android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            taskHistoryList.addView(row)
        }
        taskHistoryHint.show(false)
        val done = task.status == TaskStatus.DONE
        val submitted = task.completionNote.isNotBlank()
        resultTitle.show(submitted); resultCard.show(submitted); resultFiles.show(submitted)
        completionNote.text = task.completionNote
        completedBy.text = "제출자 ${vm.currentMembers.find { it.userId == task.completedBy }?.name ?: "팀원"} · ${task.status.label}"
        resultFiles.showMaterials(vm, vm.currentMaterials.filter { it.id == task.completionMaterialId })
        taskAction.show(task.isAssigned(uid) && task.status in listOf(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS))
        taskAction.text = if (vm.busy) "처리 중…" else if (task.status == TaskStatus.NOT_STARTED) "업무 시작하기" else "완료 내용 작성"
        taskAction.isEnabled = !vm.busy
        taskAction.setOnClickListener { if (task.status == TaskStatus.NOT_STARTED) vm.startTask(task) else vm.openForm(Form.COMPLETE) }
        val canReview = task.status == TaskStatus.IN_REVIEW && task.reviewerId == uid && !task.isAssigned(uid)
        approveTask.show(canReview); requestChanges.show(canReview)
        approveTask.isEnabled = !vm.busy; requestChanges.isEnabled = !vm.busy
        approveTask.setOnClickListener { vm.openForm(Form.REVIEW, mapOf("approve" to "true")) }
        requestChanges.setOnClickListener { vm.openForm(Form.REVIEW, mapOf("approve" to "false")) }
        reopenTask.show(done && vm.isLeader); reopenTask.isEnabled = !vm.busy
        reopenTask.setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(activity).setTitle("업무 다시 열기")
                .setMessage("결과를 수정하면 다시 검토를 받아야 해요. 업무를 다시 열까요?")
                .setNegativeButton("취소", null).setPositiveButton("다시 열기") { _, _ -> vm.reopenTask() }.show()
        }
        shareProgress.show(task.status == TaskStatus.IN_PROGRESS && task.isAssigned(uid))
        shareProgress.isEnabled = !vm.busy
        shareProgress.setOnClickListener { vm.openForm(Form.PROGRESS, mapOf("completionNote" to task.progressNote)) }
        remindTask.show(!done && vm.isLeader)
        remindTask.isEnabled = !vm.busy
        remindTask.setOnClickListener {
            vm.openForm(Form.ANNOUNCEMENT, mapOf("audience" to "SELECTED",
                "recipientIds" to task.assigneeIds.joinToString(","),
                "title" to "업무 확인 요청: ${task.title}".take(120),
                "description" to "‘${task.title}’ 업무의 진행 상황을 공유해 주세요. 마감일: ${WorkPolicy.localDay(task.dueDate)}"))
        }
        relatedMaterials.setOnClickListener { vm.switchTab(Tab.MATERIALS) }
        readonlyHint.show(!task.isAssigned(uid) && !done)
        readonlyHint.text = if (canReview) "완료 기준과 제출 결과를 확인해 주세요." else if (task.status == TaskStatus.IN_REVIEW)
            "지정 검토자의 확인을 기다리고 있어요." else "진행 상태와 결과 제출은 담당자가 변경할 수 있어요."
    }

}
