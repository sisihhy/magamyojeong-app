package com.jsh.magamyojeong.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.google.firebase.firestore.ListenerRegistration
import com.jsh.magamyojeong.data.*
import java.time.LocalDate

enum class AuthMode {
    LOGIN,
    SIGN_UP,
}

enum class Page {
    OVERVIEW,
    PROJECT,
    TASK,
    MATERIAL,
    INBOX,
    MEETING,
}

enum class Tab {
    HOME,
    WORK,
    MATERIALS,
    CALENDAR,
    TEAM,
}

enum class Form {
    PROJECT,
    JOIN,
    TASK,
    COMPLETE,
    EDIT_TASK,
    ANNOUNCEMENT,
    REVIEW,
    PROGRESS,
    MATERIAL,
    EVENT,
    POLL,
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val repo = MidtermRepository(FirebaseBackend(app))
    var observer: (() -> Unit)? = null
    var user: User? = null
        private set

    var authMode = AuthMode.LOGIN
    var authName = ""
    var authEmail = ""
    var authPassword = ""
    var authConfirm = ""
    var authError = ""
    private var authGeneration = 0

    val projects = linkedMapOf<String, Project>()
    val tasks = mutableMapOf<String, List<WorkTask>>()
    val members = mutableMapOf<String, List<Member>>()
    val materials = mutableMapOf<String, List<Material>>()
    val events = mutableMapOf<String,List<CalendarEvent>>()
    val polls = mutableMapOf<String,List<MeetingPoll>>()
    val pollOptions = mutableMapOf<String,List<PollOption>>()
    val pollResponses = mutableMapOf<String,List<PollResponse>>()
    val pollDrafts = mutableMapOf<String,Set<String>>()
    var notificationReads: Map<String,com.google.firebase.Timestamp> = emptyMap()
    var editingMaterial: Material? = null
    var editingEvent: CalendarEvent? = null
    var exportMaterial: Material? = null
    private val loadedFeatures = mutableMapOf<String,MutableSet<String>>()
    private val loadedMaterials = mutableSetOf<String>()
    val featureLoading get() = projectId.isNotBlank() && (loadedFeatures[projectId].orEmpty().size<5 || (tab==Tab.MATERIALS && projectId !in loadedMaterials))
    private val featureListeners = mutableMapOf<String,List<ListenerRegistration>>()
    private var readListener: ListenerRegistration? = null
    val currentEvents get() = events[projectId].orEmpty()
    val currentPolls get() = polls[projectId].orEmpty().sortedByDescending { it.createdAt }
    val currentOptions get() = pollOptions[projectId].orEmpty()
    val currentResponses get() = pollResponses[projectId].orEmpty()
    val inbox: List<InboxItem> get() {
        val uid = user?.id ?: return emptyList()
        val result = mutableListOf<InboxItem>()
        projects.keys.forEach { id ->
            tasks[id].orEmpty().forEach { task ->
                if(task.isAssigned(uid)) result += InboxItem("TASK_ASSIGNED:${task.id}",id,"배정된 업무: ${task.title}","TASK",task.id,task.createdAt)
                if(task.status == TaskStatus.IN_REVIEW && (task.reviewerId.ifBlank { projects[id]?.createdBy.orEmpty() }) == uid && !task.isAssigned(uid))
                    result += InboxItem("TASK_REVIEW:${task.id}",id,"검토 요청: ${task.title}","TASK",task.id,task.updatedAt)
                if(task.isAssigned(uid) && task.reviewNote.isNotBlank())
                    result += InboxItem("TASK_RESULT:${task.id}",id,"${if(task.status==TaskStatus.DONE) "완료 승인" else "검토 의견"}: ${task.title}","TASK",task.id,task.updatedAt)
            }
            announcements[id].orEmpty().forEach { a -> result += InboxItem("ANNOUNCEMENT:${a.id}",id,"공지: ${a.title}","ANNOUNCEMENT",a.id,a.updatedAt) }
            polls[id].orEmpty().filter { it.isOpen() && (it.attendeeIds.isEmpty() || uid in it.attendeeIds || it.createdBy == uid) }.forEach { poll -> result += InboxItem("POLL:${poll.id}",id,"회의 시간 투표: ${poll.title}","POLL",poll.id,poll.createdAt) }
            events[id].orEmpty().filter { (it.eventType=="MEETING" || it.details.attendeeIds.isNotEmpty()) && (it.details.attendeeIds.isEmpty() || uid in it.details.attendeeIds || it.createdBy==uid) }.forEach { event ->
                result += InboxItem("EVENT:${event.id}",id,"${if(event.eventType=="MEETING") "확정 회의" else "일정 안내"}: ${event.title}","EVENT",event.id,event.updatedAt)
                val reminder = FeaturePolicy.reminderTime(event)
                val now = com.google.firebase.Timestamp.now()
                if(reminder!=null && now>=reminder && now<event.endAt && (event.details.attendeeIds.isEmpty() || uid in event.details.attendeeIds))
                    result += InboxItem("EVENT_REMINDER:${event.id}",id,"${if(event.details.reminderMinutes==0) "일정 시작" else "일정 ${event.details.reminderMinutes}분 전"}: ${event.title}","EVENT",event.id, maxOf(reminder,event.updatedAt ?: reminder))
            }
        }
        return result.sortedByDescending { it.occurredAt }
    }
    val unreadCount get() = inbox.count { FeaturePolicy.unread(it, notificationReads[it.key]) }
    val loadedTasks = mutableSetOf<String>()
    var returningToPreviousScreen = false
    var page = Page.OVERVIEW
    var tab = Tab.HOME
    var projectId = ""
    var taskId = ""
    var taskHistoryTabSelected = false
    var taskEvents: List<TaskEvent> = emptyList()
    private var taskEventListener: ListenerRegistration? = null
    private var taskEventId = ""
    var completedProjectsSelected = false
    var editingProject: Project? = null
    var materialId = ""
    var taskOriginTab = Tab.WORK

    private data class Route(
        val page: Page,
        val tab: Tab,
        val taskId: String,
        val materialId: String,
        val projectId: String,
    )

    private val detailHistory = java.util.ArrayDeque<Route>()
    val announcements = mutableMapOf<String, List<Announcement>>()
    var priorityFilter: TaskPriority? = null
    var priorityFirst = false
    var announcementEditingId: String? = null
    var meetingDraft = MeetingDraft()
    var meetingStep = MeetingStep.CHOICE
    var meetingError = ""
    private val meetingHistory = java.util.ArrayDeque<MeetingStep>()
    var inboxFilter = 0
    var workQuery = ""
    var scopeMine = false
    var statusFilter: TaskStatus? = null
    var materialScopeMine = false
    var teamMemberFilter: String? = null
    var materialFilter = "전체"
    var materialQuery = ""
    var overviewExpanded = false
    var calendarMonth = java.time.YearMonth.now(KOREA_ZONE)
    var calendarDay = LocalDate.now(KOREA_ZONE)
    var calendarFilter = "전체"
    var busy = false
        private set

    var projectsLoading = false
        private set

    var message = ""
    var queryError = ""
    private var editingTask: WorkTask? = null
    var form: Form? = null
    val fields = mutableMapOf<String, String>()
    var attachment: Attachment? = null
    var formError = ""
    var fileImporting = false
    val scrollPositions = mutableMapOf<String, Int>()
    private var rootListener: ListenerRegistration? = null
    private val projectListeners = mutableMapOf<String, ListenerRegistration>()
    private val taskListeners = mutableMapOf<String, ListenerRegistration>()
    private var announcementListener: ListenerRegistration? = null
    private var memberListener: ListenerRegistration? = null
    private var materialListener: ListenerRegistration? = null
    private var projectGeneration = 0
    val project
        get() = projects[projectId]

    val currentTasks
        get() = tasks[projectId].orEmpty().map { task ->
            if (task.reviewerId.isBlank()) task.copy(reviewerId = project?.createdBy.orEmpty()) else task
        }

    val currentMembers
        get() = members[projectId].orEmpty()

    val currentMaterials
        get() = materials[projectId].orEmpty()

    val currentTask
        get() = currentTasks.find { it.id == taskId }

    val currentMaterial
        get() = currentMaterials.find { it.id == materialId }

    val isLeader
        get() = currentMembers.any { it.userId == user?.id && it.role == "LEADER" }

    init {
        // A new app session always requires an explicit login. Firebase persists
        // credentials across process restarts; do not turn them into UI access.
        // Activity recreation retains this ViewModel and the active login.
        repo.signOut()
    }

    fun changed() {
        observer?.invoke()
    }

    fun changeAuthMode(mode: AuthMode) {
        if (busy) return
        authMode = mode
        authPassword = ""
        authConfirm = ""
        authError = ""
        changed()
    }

    fun submitAccount() {
        if (busy) return
        val signup = authMode == AuthMode.SIGN_UP
        val error =
            AccountPolicy.validate(
                authEmail,
                authPassword,
                if (signup) authName else null,
                if (signup) authConfirm else null,
            )
        if (error != null) {
            authError = error
            changed()
            return
        }
        busy = true
        authError = ""
        val epoch = ++authGeneration
        val email = authEmail
        val complete: (Result<User>) -> Unit = { result ->
            if (epoch == authGeneration) {
                busy = false
                result
                    .onSuccess {
                        clearProjectState()
                        authPassword = ""
                        authConfirm = ""
                        authName = ""
                        if (signup) {
                            repo.signOut()
                            user = null
                            authMode = AuthMode.LOGIN
                            authEmail = email.trim()
                            message = "회원가입이 완료됐어요. 로그인해 주세요."
                        } else {
                            user = it
                            authEmail = ""
                            watchProjects()
                        }
                    }
                    .onFailure { authError = friendly(it) }
                changed()
            }
        }
        val name = authName
        val password = authPassword
        changed()
        if (signup) repo.signUp(name, email, password, complete)
        else repo.signIn(email, password, complete)
    }

    fun signOut() {
        if (busy || fileImporting) return
        ++authGeneration
        clearProjectState()
        repo.signOut()
        user = null
        authMode = AuthMode.LOGIN
        authName = ""
        authEmail = ""
        authPassword = ""
        authConfirm = ""
        authError = ""
        changed()
    }

    private fun stopListeners() {
        featureListeners.values.flatten().forEach { it.remove() }
        featureListeners.clear()
        readListener?.remove(); readListener = null
        rootListener?.remove()
        rootListener = null
        taskListeners.values.forEach { it.remove() }
        taskListeners.clear()
        taskEventListener?.remove(); taskEventListener = null; taskEvents = emptyList(); taskEventId = ""
        projectListeners.values.forEach { it.remove() }; projectListeners.clear()
        completedProjectsSelected = false; editingProject = null
        announcementListener?.remove()
        announcementListener = null
        memberListener?.remove()
        memberListener = null
        materialListener?.remove()
        materialListener = null
    }

    private fun clearProjectState() {
        stopListeners()
        ++projectGeneration
        meetingDraft = MeetingDraft(); meetingStep = MeetingStep.CHOICE; meetingError = ""; meetingHistory.clear()
        inboxFilter = 0
        pollDrafts.clear()
        loadedFeatures.clear();loadedMaterials.clear()
        events.clear(); polls.clear(); pollOptions.clear(); pollResponses.clear(); notificationReads = emptyMap()
        editingMaterial = null; editingEvent = null; exportMaterial = null
        announcements.clear()
        priorityFilter = null
        priorityFirst = false
        announcementEditingId = null
        projects.clear()
        tasks.clear()
        members.clear()
        materials.clear()
        loadedTasks.clear()
        projectId = ""
        taskId = ""
        materialId = ""
        page = Page.OVERVIEW
        tab = Tab.HOME
        detailHistory.clear()
        returningToPreviousScreen = false
        scopeMine = false
        workQuery = ""
        statusFilter = null
        materialScopeMine = false
        materialFilter = "전체"
        materialQuery = ""
        overviewExpanded = false
        calendarFilter = "전체"
        calendarDay = LocalDate.now(KOREA_ZONE)
        calendarMonth = java.time.YearMonth.from(calendarDay)
        scrollPositions.clear()
        editingTask = null
        editingMaterial = null; editingEvent = null
        form = null
        fields.clear()
        replaceAttachment(null)
        formError = ""
        queryError = ""
        message = ""
        projectsLoading = false
    }

    fun retry() {
        featureListeners.values.flatten().forEach { it.remove() }; featureListeners.clear()
        taskListeners.values.forEach { it.remove() }
        taskListeners.clear()
        taskEventListener?.remove(); taskEventListener = null; taskEvents = emptyList(); taskEventId = ""
        projectListeners.values.forEach { it.remove() }; projectListeners.clear()
        completedProjectsSelected = false; editingProject = null
        queryError = ""
        if (user != null) {
            watchProjects()
            if (projectId.isNotEmpty()) selectProject(projectId, false)
        }
        changed()
    }

    private fun watchProjects() {
        val u = user ?: return
        val accountEpoch = authGeneration
        rootListener?.remove()
        readListener?.remove()
        readListener = repo.features.watchReads { values, error ->
            if(accountEpoch == authGeneration && user?.id == u.id) {
                if(error!=null) queryError = friendly(error) else notificationReads = values.orEmpty()
                changed()
            }
        }
        projectsLoading = true
        rootListener =
            repo.watchMemberships(u.id) { ids, e ->
                if (accountEpoch != authGeneration || user?.id != u.id) return@watchMemberships
                if (e != null) {
                    projectsLoading = false
                    queryError = friendly(e)
                    changed()
                    return@watchMemberships
                }
                val generation = ++projectGeneration
                val valid = ids.orEmpty().toSet()
                featureListeners.keys.toList().filter { it !in valid }.forEach { id ->
                    featureListeners.remove(id)?.forEach { it.remove() }
                    loadedFeatures.remove(id);loadedMaterials.remove(id)
                    announcements.remove(id); events.remove(id); polls.remove(id); pollOptions.remove(id); pollResponses.remove(id)
                }
                projects.keys
                    .toList()
                    .filterNot { it in valid }
                    .forEach {
                        projects.remove(it)
                        projectListeners.remove(it)?.remove()
                        tasks.remove(it)
                        loadedTasks.remove(it)
                        taskListeners.remove(it)?.remove()
                    }
                if (projectId.isNotEmpty() && projectId !in valid) {
                    projectId = ""
                    page = Page.OVERVIEW
                    announcementListener?.remove()
                    announcementListener = null
                    memberListener?.remove()
                    materialListener?.remove()
                }
                projectsLoading = valid.isNotEmpty()
                var pending = valid.size
                valid.forEach { id ->
                    watchFeatures(id, accountEpoch)
                    projectListeners.remove(id)?.remove()
                    var initialProject = true
                    projectListeners[id] = repo.watchProject(id) { p, error ->
                        if (
                            generation != projectGeneration ||
                                accountEpoch != authGeneration ||
                                user?.id != u.id
                        )
                            return@watchProject
                        if (error == null) {
                            if (p != null && !p.isDeleted) projects[id] = p else projects.remove(id)
                        }
                        if (p?.isDeleted == true && projectId == id) { projectId = ""; page = Page.OVERVIEW }
                        if (error != null) queryError = friendly(error)
                        if (initialProject) { pending--; initialProject = false }
                        projectsLoading = pending > 0
                        changed()
                    }
                    if (taskListeners[id] == null)
                        taskListeners[id] =
                            repo.watchTasks(id) { list, error ->
                                if (accountEpoch != authGeneration || user?.id != u.id)
                                    return@watchTasks
                                if (error != null) queryError = friendly(error)
                                else {
                                    tasks[id] = list.orEmpty()
                                    loadedTasks += id
                                }
                                changed()
                            }
                }
                changed()
            }
    }

    private fun watchFeatures(id: String, epoch: Int) {
        if(featureListeners.containsKey(id)) return
        loadedFeatures[id]=mutableSetOf()
        fun valid() = epoch == authGeneration && user != null
        featureListeners[id] = listOf(
            repo.watchAnnouncements(id) { list,error -> if(valid()) { loadedFeatures.getOrPut(id) { mutableSetOf() }.add("announcements"); if(error!=null) queryError=friendly(error) else announcements[id]=list.orEmpty(); changed() } },
            repo.features.watchEvents(id) { list,error -> if(valid()) { loadedFeatures.getOrPut(id) { mutableSetOf() }.add("events"); if(error!=null) queryError=friendly(error) else events[id]=list.orEmpty(); changed() } },
            repo.features.watchPolls(id) { list,error -> if(valid()) { loadedFeatures.getOrPut(id) { mutableSetOf() }.add("polls"); if(error!=null) queryError=friendly(error) else polls[id]=list.orEmpty(); changed() } },
            repo.features.watchOptions(id) { list,error -> if(valid()) { loadedFeatures.getOrPut(id) { mutableSetOf() }.add("options"); if(error!=null) queryError=friendly(error) else pollOptions[id]=list.orEmpty(); changed() } },
            repo.features.watchResponses(id) { list,error -> if(valid()) { loadedFeatures.getOrPut(id) { mutableSetOf() }.add("responses"); if(error!=null) queryError=friendly(error) else pollResponses[id]=list.orEmpty(); changed() } },
        )
    }

    fun selectProject(id: String, navigate: Boolean = true, onReady: (() -> Unit)? = null) {
        val accountEpoch = authGeneration
        projectId = id
        if (navigate) teamMemberFilter = null
        if (navigate) {
            detailHistory.clear()
            page = Page.PROJECT
            tab = Tab.HOME
        }
        announcementListener?.remove()
        announcementListener = null
        memberListener?.remove()
        materialListener?.remove()
        var pendingReady = onReady
        memberListener =
            repo.watchMembers(id) { list, error ->
                if (projectId == id && accountEpoch == authGeneration) {
                    if (error != null) queryError = friendly(error)
                    else {
                        members[id] = list.orEmpty()
                        val ready = pendingReady
                        pendingReady = null
                        ready?.invoke()
                    }
                    changed()
                }
            }
        loadedMaterials.remove(id)
        materialListener =
            repo.watchMaterials(id) { list, error ->
                if (projectId == id && accountEpoch == authGeneration) {
                    if (error != null) queryError = friendly(error)
                    else materials[id] = list.orEmpty()
                    loadedMaterials.add(id)
                    changed()
                }
            }
        changed()
    }

    fun openMeetingChoice() {
        if(busy || user==null || projectId.isBlank()) return
        if(currentMembers.isEmpty()) { message="구성원 정보를 불러온 뒤 다시 시도해 주세요."; changed(); return }
        detailHistory.addLast(Route(page,tab,taskId,materialId,projectId))
        meetingDraft=MeetingDraft().apply { attendeeIds=currentMembers.take(10).map { it.userId } }
        meetingHistory.clear(); meetingStep=MeetingStep.CHOICE; meetingError=""; page=Page.MEETING; changed()
    }
    fun changeMeetingStep(step: MeetingStep) {
        if(busy) return
        meetingHistory.addLast(meetingStep); meetingStep=step; meetingError=""; changed()
    }
    fun openMeetingEvent(event: CalendarEvent) {
        if(busy || (!isLeader && (event.createdBy!=user?.id || event.sourcePollId.isNotBlank()))) return
        detailHistory.addLast(Route(page,tab,taskId,materialId,projectId))
        meetingDraft=MeetingDraft().apply {
            title=event.title; start=java.time.LocalDateTime.parse(FeaturePolicy.localTime(event.startAt)); end=java.time.LocalDateTime.parse(FeaturePolicy.localTime(event.endAt)); editing=event
            mode=event.details.mode; location=event.details.location; memo=event.details.memo
            attendeeIds=event.details.attendeeIds.ifEmpty { currentMembers.take(10).map { it.userId } }; reminderMinutes=event.details.reminderMinutes
        }
        meetingHistory.clear(); meetingStep=MeetingStep.EVENT; meetingError=""; page=Page.MEETING; changed()
    }
    fun openMeetingPoll(poll: MeetingPoll, manage: Boolean = false) {
        if(busy) return
        if(page!=Page.MEETING) detailHistory.addLast(Route(page,tab,taskId,materialId,projectId))
        meetingDraft=MeetingDraft().apply { pollId=poll.id; title=poll.title; attendeeIds=poll.attendeeIds.ifEmpty { currentMembers.map { it.userId } } }
        pollDrafts.putIfAbsent(poll.id,currentResponses.find { it.pollId==poll.id && it.userId==user?.id }?.availableOptionIds.orEmpty().toSet())
        meetingHistory.clear(); meetingError=""; page=Page.MEETING
        meetingStep=if(manage || !poll.isOpen() || (poll.attendeeIds.isNotEmpty() && user?.id !in poll.attendeeIds)) MeetingStep.STATUS else MeetingStep.RESPOND
        changed()
    }
    fun prepareMeetingConfirmation() {
        val poll=currentPolls.find { it.id==meetingDraft.pollId } ?: return
        val option=currentOptions.find { it.id==meetingDraft.selectedOptionId && it.pollId==poll.id }
        if(!isLeader || poll.status!="OPEN" || option==null) { meetingError="확정할 후보를 선택해 주세요."; changed(); return }
        meetingDraft.title=poll.title; meetingDraft.start=java.time.LocalDateTime.parse(FeaturePolicy.localTime(option.startAt));meetingDraft.end=java.time.LocalDateTime.parse(FeaturePolicy.localTime(option.endAt))
        meetingDraft.attendeeIds=poll.attendeeIds.ifEmpty { currentMembers.take(10).map { it.userId } };meetingDraft.confirming=true
        changeMeetingStep(MeetingStep.EVENT)
    }
    private fun meetingOperation(success: String, action: (((Result<Unit>) -> Unit) -> Unit), after: () -> Unit) {
        if(busy) return
        val epoch=authGeneration; busy=true; meetingError="";changed()
        action { result ->
            if(epoch==authGeneration) { busy=false; result.onSuccess { message=success;after() }.onFailure { meetingError=friendly(it) };changed() }
        }
    }
    fun submitMeeting() {
        if(busy) return
        val d=meetingDraft
        if(meetingStep==MeetingStep.CHOICE) {
            if(d.choice==1 && !isLeader) { meetingError="팀장만 시간 투표를 열 수 있어요.";changed();return }
            if(d.choice==1 && d.options.isEmpty()) repeat(2) { i -> val start=d.start.plusDays(i+1L); d.options.add(TimeOption(FeaturePolicy.timestamp(start.toString()),FeaturePolicy.timestamp(start.plusHours(1).toString()))) }
            changeMeetingStep(if(d.choice==0) MeetingStep.EVENT else MeetingStep.CREATE_POLL);return
        }
        fun invalid(text: String) { meetingError=text;changed() }
        if(meetingStep==MeetingStep.EVENT || meetingStep==MeetingStep.CREATE_POLL) {
            if(d.title.trim().length !in 1..120) return invalid("회의 제목은 1~120자로 입력해 주세요.")
            if(d.attendeeIds.isEmpty() || d.attendeeIds.size>10 || d.attendeeIds.distinct().size!=d.attendeeIds.size || d.attendeeIds.any { id -> currentMembers.none { it.userId==id } }) return invalid("참석자는 프로젝트 구성원 중 1~10명을 선택해 주세요.")
        }
        when(meetingStep) {
            MeetingStep.EVENT -> {
                val start=FeaturePolicy.timestamp(d.start.toString());val end=FeaturePolicy.timestamp(d.end.toString())
                FeaturePolicy.validateRange(start,end)?.let { return invalid(it) }
                if(d.location.length>500 || d.memo.length>2000) return invalid("장소는 500자, 메모는 2000자 이하로 작성해 주세요.")
                fun saved() { calendarDay=d.start.toLocalDate();calendarMonth=java.time.YearMonth.from(calendarDay);detailHistory.clear();page=Page.PROJECT;tab=Tab.CALENDAR }
                if(d.confirming) {
                    val poll=currentPolls.find { it.id==d.pollId } ?: return invalid("투표를 찾을 수 없어요.")
                    val option=currentOptions.find { it.id==d.selectedOptionId } ?: return invalid("후보를 찾을 수 없어요.")
                    meetingOperation("회의 일정을 확정했어요.",{ repo.features.confirmPollWithDetails(poll,option,d.details(),it) },::saved)
                } else meetingOperation("일정을 저장했어요.",{ done -> repo.features.saveEventWithDetails(projectId,d.title,start,end,d.editing,d.details()) { result -> done(result.map { Unit }) } },::saved)
            }
            MeetingStep.CREATE_POLL -> {
                if(!isLeader) return invalid("팀장만 시간 투표를 열 수 있어요.")
                FeaturePolicy.validateOptions(d.options)?.let { return invalid(it) }
                val closes=FeaturePolicy.timestamp(d.closes.toString())
                if(closes<=com.google.firebase.Timestamp.now()) return invalid("투표 마감은 현재보다 늦게 설정해 주세요.")
                meetingOperation("시간 투표를 열었어요.",{ done -> repo.features.createPollForAttendees(projectId,d.title,"",d.options.toList(),closes,d.attendeeIds) { result -> result.onSuccess { d.pollId=it };done(result.map { Unit }) } }) {
                    meetingHistory.clear();meetingStep=MeetingStep.STATUS
                }
            }
            MeetingStep.RESPOND -> {
                val poll=currentPolls.find { it.id==d.pollId } ?: return invalid("투표를 찾을 수 없어요.")
                meetingOperation("응답을 제출했어요.",{ repo.features.respondPoll(poll,pollDrafts[poll.id].orEmpty().toList(),it) }) { meetingHistory.clear();meetingStep=MeetingStep.STATUS }
            }
            MeetingStep.STATUS -> if(isLeader && currentPolls.find { it.id==d.pollId }?.status=="OPEN") prepareMeetingConfirmation() else back()
            else -> Unit
        }
    }
    fun remindMeetingRespondents() {
        val poll=currentPolls.find { it.id==meetingDraft.pollId } ?: return
        if(!isLeader || poll.status!="OPEN") return
        val responded=currentResponses.filter { it.pollId==poll.id }.map { it.userId }.toSet()
        val pending=FeaturePolicy.eligibleMembers(poll,currentMembers).map { it.userId }.filterNot { it in responded }
        val targets=(pending+user!!.id).distinct()
        if(pending.isEmpty() || targets.size>10) { meetingError=if(pending.isEmpty()) "모두 응답했어요." else "작성자를 포함해 최대 10명에게 알림을 보낼 수 있어요.";changed();return }
        meetingOperation("미응답 팀원에게 앱 내 공지를 보냈어요.",{ repo.saveAnnouncement(projectId,"회의 투표 응답 요청: ${poll.title}".take(120),"회의 시간 투표에서 가능한 시간을 선택해 주세요.",targets,null,it) }) {}
    }

    fun openInbox() {
        if (user == null || busy || page == Page.INBOX) return
        detailHistory.addLast(Route(page, tab, taskId, materialId, projectId))
        page = Page.INBOX
        changed()
    }

    fun watchTaskHistory(task: WorkTask) {
        if (taskEventId == task.id) return
        taskEventId = task.id
        taskEventListener?.remove(); taskEvents = emptyList()
        val epoch = authGeneration
        taskEventListener = repo.watchTaskEvents(task.id) { events, error ->
            if (epoch == authGeneration && taskId == task.id) {
                if (error != null) queryError = friendly(error) else taskEvents = events.orEmpty()
                changed()
            }
        }
    }

    fun openTask(task: WorkTask) {
        detailHistory.addLast(Route(page, tab, taskId, materialId, projectId))
        taskOriginTab = tab
        taskId = task.id
        watchTaskHistory(task)
        taskHistoryTabSelected = false
        page = Page.TASK
        changed()
    }

    fun openMaterial(item: Material) {
        detailHistory.addLast(Route(page, tab, taskId, materialId, projectId))
        materialId = item.id
        page = Page.MATERIAL
        changed()
    }

    fun back() {
        if (busy || fileImporting) return
        if(page == Page.MEETING && meetingHistory.isNotEmpty()) { meetingStep = meetingHistory.removeLast(); meetingError=""; changed(); return }
        when {
            form != null -> closeForm()
            page == Page.TASK || page == Page.MATERIAL || page == Page.INBOX || page == Page.MEETING -> {
                returningToPreviousScreen = true
                val previous = detailHistory.pollLast()
                if (previous != null && previous.projectId != projectId) {
                    if (previous.projectId.isNotBlank()) selectProject(previous.projectId, false)
                    else projectId = ""
                }
                page = previous?.page ?: Page.PROJECT
                tab = previous?.tab ?: Tab.WORK
                taskId = previous?.taskId.orEmpty()
                materialId = previous?.materialId.orEmpty()
                changed()
            }
            page == Page.PROJECT -> {
                page = Page.OVERVIEW
                changed()
            }
        }
    }

    fun switchTab(value: Tab) {
        detailHistory.clear()
        tab = value
        page = Page.PROJECT
        changed()
    }

    fun editProject(project: Project) {
        if (project.createdBy != user?.id) return
        openForm(Form.PROJECT, mapOf("_projectId" to project.id, "name" to project.projectName, "description" to project.description,
            "date" to (project.deadline?.let { WorkPolicy.localDay(it).toString() } ?: "")))
        editingProject = project
        changed()
    }

    fun changeProjectStatus(project: Project, status: String) {
        if (busy || project.createdBy != user?.id) return
        val epoch = authGeneration
        busy = true; changed()
        repo.setProjectStatus(project, status) { result ->
            if (epoch != authGeneration) return@setProjectStatus
            busy = false
            result.onSuccess {
                if (status == "DELETED") projects.remove(project.id)
                else projects[project.id] = (projects[project.id] ?: project).copy(status = status)
                completedProjectsSelected = status == "COMPLETED"
                overviewExpanded = false
                message = when(status) { "COMPLETED" -> "완료 프로젝트에 보관했어요."; "DELETED" -> "프로젝트를 삭제했어요."; else -> "프로젝트를 다시 열었어요." }
            }.onFailure { queryError = friendly(it) }
            changed()
        }
    }

    fun openForm(value: Form, initial: Map<String, String> = emptyMap()) {
        if (value == Form.TASK && currentMembers.isEmpty()) {
            message = "구성원 정보를 불러온 뒤 다시 등록해 주세요."
            changed()
            return
        }
        editingMaterial = null; editingEvent = null
        editingProject = if (value == Form.PROJECT) projects[initial["_projectId"]] else null
        fields.clear()
        fields.putAll(initial)
        replaceAttachment(null)
        formError = ""
        announcementEditingId = null
        form = value
        if(value == Form.MATERIAL) fields.putIfAbsent("sourceType","FILE")
        if(value == Form.EVENT || value == Form.POLL) {
            val start = java.time.LocalDateTime.of(calendarDay,java.time.LocalTime.of(10,0))
            fields.putIfAbsent("startAt",start.toString()); fields.putIfAbsent("endAt",start.plusHours(1).toString())
            if(value == Form.POLL) {
                fields.putIfAbsent("optionCount","2")
                repeat(2) { i -> fields.putIfAbsent("option${i}Start",start.plusDays(i.toLong()+1).toString()); fields.putIfAbsent("option${i}End",start.plusDays(i.toLong()+1).plusHours(1).toString()) }
            }
        }
        if (value == Form.TASK) {
            fields["assigneeIds"] = user?.id.orEmpty()
            fields["reviewerId"] = currentMembers.find { it.role == "LEADER" }?.userId.orEmpty()
            fields["priority"] = "NORMAL"
            fields["assigneeId"] = user?.id.orEmpty()
            fields["assigneeName"] = user?.name.orEmpty()
        }
        changed()
    }

    fun editTask() {
        val task = currentTask ?: return
        if (busy || task.status in listOf(TaskStatus.DONE, TaskStatus.IN_REVIEW) || (!isLeader && task.createdBy != user?.id)) return
        fields.clear()
        formError = ""
        replaceAttachment(null)
        editingTask = task
        form = Form.EDIT_TASK
        fields["title"] = task.title
        fields["description"] = task.description
        fields["date"] = WorkPolicy.localDay(task.dueDate).toString()
        fields["assigneeIds"] = task.assigneeIds.joinToString(",")
        fields["priority"] = task.priority.name
        fields["reviewerId"] = task.reviewerId
        fields["completionCriteria"] = task.completionCriteria
        fields["assigneeId"] = task.assigneeId
        fields["requireAttachment"] = task.requireAttachment.toString()
        changed()
    }

    fun deleteTask() {
        val task = currentTask ?: return
        if (busy || !isLeader || task.status !in listOf(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS) || task.completionNote.isNotBlank()) return
        busy = true
        changed()
        repo.deleteTask(task) { result ->
            busy = false
            result.onSuccess {
                tasks[task.projectId] = tasks[task.projectId].orEmpty().filterNot { it.id == task.id }
                back()
                message = "업무를 삭제했어요."
            }.onFailure { message = friendly(it) }
            changed()
        }
    }

    fun replaceAttachment(value: Attachment?) {
        val old=attachment
        if(old!=null && old.uri!=value?.uri) runCatching {
            val file=java.io.File(android.net.Uri.parse(old.uri).path.orEmpty())
            if(file.parentFile?.canonicalFile==java.io.File(getApplication<Application>().cacheDir,"uploads").canonicalFile) file.delete()
        }
        attachment=value
    }

    fun closeForm() {
        if (busy || fileImporting) return
        editingTask = null
        editingMaterial = null; editingEvent = null
        form = null
        fields.clear()
        replaceAttachment(null)
        formError = ""
        changed()
    }

    private fun finish(result: Result<*>, success: () -> Unit) {
        busy = false
        result
            .onSuccess {
                editingTask = null
                form = null
                fields.clear()
                replaceAttachment(null)
                formError = ""
                success()
            }
            .onFailure { formError = friendly(it) }
        changed()
    }

    fun saveForm() {
        if (busy || fileImporting) return
        val u = user ?: return
        val f = form ?: return
        fun invalid(text: String) {
            formError = text
            changed()
        }
        when (f) {
            Form.MATERIAL -> {
                val title=fields["title"].orEmpty().trim();val description=fields["description"].orEmpty()
                if(title.length !in 1..120 || description.length>2000) return invalid("자료 제목(1~120자)과 설명(2000자 이하)을 확인해 주세요.")
                val isLink=fields["sourceType"]=="LINK"
                val link=if(isLink) fields["linkUrl"].orEmpty().trim() else null
                if(isLink && !FeaturePolicy.validLink(link.orEmpty())) return invalid("http 또는 https로 시작하는 올바른 링크를 입력해 주세요.")
                if(!isLink && editingMaterial==null && attachment==null) return invalid("업로드할 파일을 선택해 주세요.")
                busy=true;formError="";changed()
                repo.features.saveMaterial(projectId,title,description,link,attachment,editingMaterial) { result -> finish(result) {
                    editingMaterial=null;page=Page.PROJECT;tab=Tab.MATERIALS;materialFilter="전체";materialQuery="";message="자료를 저장했어요."
                } }
            }
            Form.EVENT -> {
                val title=fields["title"].orEmpty().trim()
                if(title.length !in 1..120) return invalid("일정 제목은 1~120자로 입력해 주세요.")
                val start=runCatching { FeaturePolicy.timestamp(fields["startAt"].orEmpty()) }.getOrNull() ?: return invalid("시작 시간을 선택해 주세요.")
                val end=runCatching { FeaturePolicy.timestamp(fields["endAt"].orEmpty()) }.getOrNull() ?: return invalid("종료 시간을 선택해 주세요.")
                FeaturePolicy.validateRange(start,end)?.let { return invalid(it) }
                busy=true;formError="";changed()
                repo.features.saveEvent(projectId,title,start,end,editingEvent) { result -> finish(result) {
                    editingEvent=null;calendarDay=WorkPolicy.localDay(start);calendarMonth=java.time.YearMonth.from(calendarDay);switchTab(Tab.CALENDAR);message="일정을 저장했어요."
                } }
            }
            Form.POLL -> {
                if(!isLeader) return invalid("팀장만 회의 투표를 만들 수 있어요.")
                val title=fields["title"].orEmpty().trim();val description=fields["description"].orEmpty()
                if(title.length !in 1..120 || description.length>2000) return invalid("제목(1~120자)과 설명(2000자 이하)을 확인해 주세요.")
                val options=runCatching { (0 until (fields["optionCount"]?.toIntOrNull() ?: 2)).map { i ->
                    TimeOption(FeaturePolicy.timestamp(fields["option${i}Start"].orEmpty()),FeaturePolicy.timestamp(fields["option${i}End"].orEmpty())) } }.getOrNull() ?: return invalid("후보 시간을 모두 선택해 주세요.")
                FeaturePolicy.validateOptions(options)?.let { return invalid(it) }
                val closes=fields["closesAt"]?.takeIf { it.isNotBlank() }?.let { runCatching { FeaturePolicy.timestamp(it) }.getOrNull() ?: return invalid("응답 마감을 확인해 주세요.") }
                if(closes!=null && closes<=com.google.firebase.Timestamp.now()) return invalid("응답 마감은 현재보다 늦게 설정해 주세요.")
                busy=true;formError="";changed()
                repo.features.createPoll(projectId,title,description,options,closes) { result -> finish(result) { switchTab(Tab.CALENDAR);message="회의 시간 투표를 만들었어요." } }
            }
            Form.PROJECT -> {
                val name = fields["name"].orEmpty().trim()
                if (name.length !in 1..80) return invalid("프로젝트 이름은 1~80자로 입력해 주세요.")
                val description = fields["description"].orEmpty()
                if (description.length > 2000) return invalid("프로젝트 설명은 2000자 이내로 입력해 주세요.")
                val deadline = fields["date"]?.takeIf { it.isNotEmpty() }?.let {
                    runCatching { LocalDate.parse(it) }.getOrNull() ?: return invalid("마감일을 확인해 주세요.")
                }
                busy = true
                formError = ""
                changed()
                val editing = editingProject
                if (editing != null) {
                    repo.updateProject(editing, name, description, deadline) { result ->
                        finish(result) {
                            projects[editing.id] = editing.copy(projectName = name, description = description.trim(), deadline = deadline?.let(WorkPolicy::dueDate))
                            editingProject = null
                            message = "프로젝트를 수정했어요."
                        }
                    }
                    return
                }
                repo.createProject(name, description, deadline, u) { result ->
                    finish(result) {
                        result.getOrNull()?.let { selectProject(it) }
                        message = "프로젝트를 만들었어요. 초대코드를 공유해 보세요."
                    }
                }
            }
            Form.JOIN -> {
                val code = fields["code"].orEmpty().trim().uppercase()
                if (!code.matches(Regex("[A-HJ-NP-Z2-9]{8}"))) return invalid("8자리 초대코드를 확인해 주세요.")
                busy = true
                formError = ""
                changed()
                repo.joinProject(code, u) { result ->
                    finish(result) {
                        result.getOrNull()?.let { selectProject(it) }
                        message = "프로젝트에 참여했어요."
                    }
                }
            }
            Form.TASK, Form.EDIT_TASK -> {
                val title = fields["title"].orEmpty().trim()
                if (title.length !in 1..120) return invalid("업무 제목은 1~120자로 입력해 주세요.")
                val day =
                    fields["date"]?.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) }
                        ?: return invalid("마감일을 선택해 주세요.")
                val editing = if (f == Form.EDIT_TASK) editingTask else null
                if (f == Form.EDIT_TASK && (editing == null || editing.status in listOf(TaskStatus.DONE, TaskStatus.IN_REVIEW) || (!isLeader && editing.createdBy != u.id)))
                    return invalid("최신 업무 상태와 수정 권한을 확인해 주세요.")
                if (fields["description"].orEmpty().length > 2000) return invalid("요청 내용은 2000자 이하로 입력해 주세요.")
                val assigned = if (isLeader) fields["assigneeIds"].orEmpty().split(",").filter { it.isNotBlank() }.distinct()
                    else editing?.assigneeIds ?: listOf(u.id)
                if (assigned.isEmpty() || assigned.size > 8 || assigned.any { id -> currentMembers.none { it.userId == id } })
                    return invalid("담당자는 프로젝트 구성원 중 1~8명을 선택해 주세요.")
                val representative = fields["assigneeId"]?.takeIf { it in assigned } ?: assigned.first()
                val reviewer = if (isLeader) fields["reviewerId"].orEmpty() else editing?.reviewerId ?: currentMembers.find { it.role == "LEADER" }?.userId.orEmpty()
                if (currentMembers.none { it.userId == reviewer }) return invalid("검토자를 선택해 주세요.")
                val criteria = fields["completionCriteria"].orEmpty()
                if (criteria.length > 2000) return invalid("완료 기준은 2000자 이하로 작성해 주세요.")
                val draft = TaskDraft(title, fields["description"].orEmpty(), day, representative,
                    assigned.joinToString(", ") { id -> currentMembers.first { it.userId == id }.name },
                    if (isLeader) fields["requireAttachment"] == "true" else editing?.requireAttachment ?: false,
                    assigned, TaskPriority.valueOf(fields["priority"] ?: "NORMAL"), reviewer, criteria)
                busy = true
                formError = ""
                changed()
                val saved: (Result<String>) -> Unit = { result ->
                    finish(result) {
                        detailHistory.clear()
                        tab = Tab.WORK
                        page = Page.PROJECT
                        scopeMine = false
        workQuery = ""
                        statusFilter = null
                        message = if (editing == null) "업무를 등록했어요." else "업무를 수정했어요."
                    }
                }
                if (editing == null) repo.createTask(projectId, u, draft, saved)
                else repo.updateTask(editing, draft) { result -> saved(result.map { editing.id }) }
            }
            Form.ANNOUNCEMENT -> {
                val title = fields["title"].orEmpty().trim()
                val body = fields["description"].orEmpty().trim()
                val selected = fields["recipientIds"].orEmpty().split(",").filter { it.isNotBlank() }.distinct()
                if (!isLeader) return invalid("팀장만 공지를 작성할 수 있어요.")
                if (title.length !in 1..120 || body.length !in 1..2000) return invalid("제목(1~120자)과 본문(1~2000자)을 입력해 주세요.")
                if (fields["audience"] == "SELECTED" && selected.isEmpty()) return invalid("공지 대상을 선택해 주세요.")
                val recipients = if (fields["audience"] == "SELECTED") (selected + u.id).distinct() else emptyList()
                if (recipients.size > 10) return invalid("선택 공지는 작성자를 포함해 최대 10명에게 보낼 수 있어요.")
                busy = true; formError = ""; changed()
                repo.saveAnnouncement(projectId, title, body, recipients, announcementEditingId) { result ->
                    finish(result) { message = "공지를 저장했어요." }
                }
            }
            Form.PROGRESS -> {
                val task = currentTask ?: return invalid("업무를 찾을 수 없어요.")
                val note = fields["completionNote"].orEmpty().trim()
                if (note.length !in 1..500) return invalid("진행 내용은 1~500자로 작성해 주세요.")
                busy = true; formError = ""; changed()
                repo.saveProgress(task, note) { result -> finish(result) { message = "진행 상황을 공유했어요." } }
            }
            Form.REVIEW -> {
                val task = currentTask ?: return invalid("업무를 찾을 수 없어요.")
                val approve = fields["approve"] == "true"
                val note = fields["completionNote"].orEmpty().trim()
                if ((!approve && note.isEmpty()) || note.length > 500) return invalid("보완 요청 이유는 1~500자로 작성해 주세요.")
                busy = true; formError = ""; changed()
                repo.reviewTask(task, approve, note) { result -> finish(result) { message = if (approve) "완료를 승인했어요." else "보완을 요청했어요." } }
            }
            Form.COMPLETE -> {
                val task = currentTask ?: return invalid("업무가 삭제되었거나 조회되지 않아요.")
                val note = fields["completionNote"].orEmpty()
                val violation = WorkPolicy.validateCompletion(task, u.id, note, attachment)
                if (violation != null) return invalid(violation)
                busy = true
                formError = ""
                changed()
                repo.completeTask(task, u, note, attachment) { result ->
                    finish(result) { message = "결과를 제출하고 검토를 요청했어요." }
                }
            }
        }
    }

    fun startTask(task: WorkTask) {
        if (busy || !task.isAssigned(user?.id)) return
        busy = true
        changed()
        repo.startTask(task) { result ->
            busy = false
            result.onSuccess { message = "업무를 시작했어요." }.onFailure { message = friendly(it) }
            changed()
        }
    }

    fun editAnnouncement(item: Announcement) {
        openForm(Form.ANNOUNCEMENT, mapOf("title" to item.title, "description" to item.body,
            "audience" to if (item.recipientIds.isEmpty()) "ALL" else "SELECTED",
            "recipientIds" to item.recipientIds.joinToString(",")))
        announcementEditingId = item.id
        changed()
    }

    fun deleteAnnouncement(item: Announcement) {
        if (busy || !isLeader) return
        busy = true; changed()
        repo.deleteAnnouncement(item.id) { result ->
            busy = false
            message = result.exceptionOrNull()?.let { friendly(it) } ?: "공지를 삭제했어요."
            changed()
        }
    }

    fun reopenTask() {
        val task = currentTask ?: return
        if (busy || !isLeader) return
        busy = true; changed()
        repo.reopenTask(task) { result ->
            busy = false
            message = result.exceptionOrNull()?.let { friendly(it) } ?: "업무를 다시 열었어요. 수정 후 재검토를 요청해 주세요."
            changed()
        }
    }

    fun editMaterial(item: Material) {
        if(busy || item.materialType!="SHARED" || (!isLeader && item.uploadedBy!=user?.id)) return
        openForm(Form.MATERIAL,mapOf("title" to item.title,"description" to item.description,"sourceType" to item.sourceType,"linkUrl" to item.linkUrl))
        editingMaterial=item;changed()
    }
    fun editEvent(event: CalendarEvent) {
        if(busy || (!isLeader && (event.createdBy!=user?.id || event.sourcePollId.isNotBlank()))) return
        openForm(Form.EVENT,mapOf("title" to event.title,"startAt" to FeaturePolicy.localTime(event.startAt),"endAt" to FeaturePolicy.localTime(event.endAt)))
        editingEvent=event;changed()
    }
    private fun operate(success: String, block: ((Result<Unit>) -> Unit) -> Unit) {
        if(busy) return
        busy=true;changed()
        block { result -> busy=false;message=result.exceptionOrNull()?.let { friendly(it) } ?: success;changed() }
    }
    fun deleteMaterial(item: Material) = operate("자료를 삭제했어요.") { done -> repo.features.deleteMaterial(item) { result ->
        result.onSuccess { materials[item.projectId]=materials[item.projectId].orEmpty().filterNot { it.id==item.id }; if(page==Page.MATERIAL) { page=Page.PROJECT;tab=Tab.MATERIALS } };done(result) } }
    fun deleteEvent(event: CalendarEvent) = operate("일정을 삭제했어요.") { repo.features.deleteEvent(event,it) }
    fun respondPoll(poll: MeetingPoll, ids: List<String>) {
        pollDrafts[poll.id]=ids.toSet()
        operate("투표 응답을 저장했어요.") { done -> repo.features.respondPoll(poll,ids) { result -> result.onSuccess { pollDrafts.remove(poll.id) };done(result) } }
    }
    fun confirmPoll(poll: MeetingPoll, option: PollOption) = operate("회의 시간을 확정하고 캘린더에 추가했어요.") { repo.features.confirmPoll(poll,option,it) }
    fun closePoll(poll: MeetingPoll) = operate("투표를 종료했어요.") { repo.features.closePoll(poll,it) }
    fun markRead(items: List<InboxItem>, onSuccess: () -> Unit = {}) = operate("알림을 읽음 처리했어요.") { done -> repo.features.markRead(items) { result -> result.onSuccess { onSuccess() };done(result) } }

    override fun onCleared() {
        stopListeners()
        authPassword = ""
        authConfirm = ""
    }

    fun friendly(error: Throwable): String {
        val text = error.message.orEmpty()
        val code = (error as? com.google.firebase.auth.FirebaseAuthException)?.errorCode
        return when {
            code == "ERROR_EMAIL_ALREADY_IN_USE" || code == "ERROR_CREDENTIAL_ALREADY_IN_USE" ->
                "이미 가입된 이메일이에요. 로그인해 주세요."
            code in
                listOf(
                    "ERROR_INVALID_CREDENTIAL",
                    "ERROR_WRONG_PASSWORD",
                    "ERROR_USER_NOT_FOUND",
                    "ERROR_INVALID_LOGIN_CREDENTIALS",
                ) -> "이메일 또는 비밀번호를 확인해 주세요."
            code == "ERROR_INVALID_EMAIL" -> "올바른 이메일을 입력해 주세요."
            code == "ERROR_WEAK_PASSWORD" -> "비밀번호는 6자 이상 입력해 주세요."
            code in listOf("ERROR_INVALID_USER_TOKEN", "ERROR_USER_TOKEN_EXPIRED") ||
                text.contains("INVALID_REFRESH_TOKEN") -> "로그인이 만료됐어요. 이메일과 비밀번호로 다시 로그인해 주세요."
            code == "ERROR_USER_DISABLED" -> "사용이 중지된 계정이에요."
            code == "ERROR_TOO_MANY_REQUESTS" -> "시도가 많아요. 잠시 후 다시 시도해 주세요."
            code == "ERROR_OPERATION_NOT_ALLOWED" -> "서버에서 이메일 로그인이 활성화되어 있는지 확인해 주세요."
            text.contains("PERMISSION_DENIED", true) ->
                "접근 권한을 확인할 수 없어요. 프로젝트 참여 상태와 서버 연결을 확인한 뒤 다시 불러와 주세요."
            text.contains("network", true) ||
                text.contains("UNAVAILABLE", true) ||
                text.contains("connect", true) ->
                if (com.jsh.magamyojeong.BuildConfig.USE_FIREBASE_EMULATORS)
                    "서버에 연결하지 못했어요. 에뮬레이터 실행 상태와 네트워크를 확인하고 다시 시도해 주세요."
                else "서버에 연결하지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요."
            text.contains("App Check", true) -> "Firebase 개발 환경 설정을 확인해 주세요."
            else -> text.ifBlank { "처리에 실패했어요. 입력을 확인하고 다시 시도해 주세요." }
        }
    }
}
