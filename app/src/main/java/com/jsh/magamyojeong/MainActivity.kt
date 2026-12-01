package com.jsh.magamyojeong

import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.jsh.magamyojeong.data.Announcement
import com.jsh.magamyojeong.data.Attachment
import com.jsh.magamyojeong.data.FeaturePolicy
import com.jsh.magamyojeong.data.KOREA_ZONE
import com.jsh.magamyojeong.data.MAX_FILE_BYTES
import com.jsh.magamyojeong.data.Material
import com.jsh.magamyojeong.data.MeetingStep
import com.jsh.magamyojeong.data.TaskPriority
import com.jsh.magamyojeong.data.TaskStatus
import com.jsh.magamyojeong.databinding.ActivityMainBinding
import com.jsh.magamyojeong.databinding.DialogItemFormBinding
import com.jsh.magamyojeong.ui.AppViewModel
import com.jsh.magamyojeong.ui.AuthMode
import com.jsh.magamyojeong.ui.FeatureForms
import com.jsh.magamyojeong.ui.Form
import com.jsh.magamyojeong.ui.MeetingFragment
import com.jsh.magamyojeong.ui.Page
import com.jsh.magamyojeong.ui.Palette
import com.jsh.magamyojeong.ui.PlannerDialogs
import com.jsh.magamyojeong.ui.ScreenFragment
import com.jsh.magamyojeong.ui.Tab
import com.jsh.magamyojeong.ui.TaskFormUi
import com.jsh.magamyojeong.ui.dp
import com.jsh.magamyojeong.ui.rounded
import com.jsh.magamyojeong.ui.show
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

class MainActivity : AppCompatActivity() {
    private val vm by lazy { ViewModelProvider(this)[AppViewModel::class.java] }
    private lateinit var binding: ActivityMainBinding
    private lateinit var navHost: NavHostFragment
    private val navController: NavController get() = navHost.navController
    private var dialog: androidx.appcompat.app.AlertDialog? = null
    private var formBinding: DialogItemFormBinding? = null
    private var displayedForm: Form? = null
    private var renderPosted = false
    val planner by lazy { PlannerDialogs(this,vm) }
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) stageFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        navHost = supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            val keyboard = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, keyboard.bottom))
            insets
        }
        // 시스템 바 여백은 루트에서 이미 적용한다. 떠 있는 하단 메뉴에 중복 적용하지 않는다.
        ViewCompat.setOnApplyWindowInsetsListener(binding.nav) { view, insets ->
            view.setPadding(dp(4), dp(4), dp(4), dp(4))
            insets
        }
        binding.back.setOnClickListener { vm.back() }
        binding.formBack.setOnClickListener { if (!vm.busy && !vm.fileImporting) vm.closeForm() }
        binding.bell.setOnClickListener { planner.notifications() }
        binding.account.setOnClickListener {
            MaterialAlertDialogBuilder(this).setTitle("${vm.user?.name}님의 계정")
                .setItems(arrayOf("로그아웃")) { _, _ -> vm.signOut() }
                .setNegativeButton("닫기", null).show()
        }
        binding.addButton.setOnClickListener { setQuickMenuOpen(binding.quickOverlay.visibility != View.VISIBLE) }
        binding.quickOverlay.setOnClickListener { setQuickMenuOpen(false) }
        binding.quickMenu.setOnClickListener { }
        binding.quickClose.background = rounded(Color.WHITE, 24)
        binding.quickClose.setOnClickListener { setQuickMenuOpen(false) }
        binding.quickProject.setOnClickListener { setQuickMenuOpen(false); vm.openForm(Form.PROJECT) }
        binding.quickJoin.setOnClickListener { setQuickMenuOpen(false); vm.openForm(Form.JOIN) }
        binding.quickTask.setOnClickListener { setQuickMenuOpen(false); vm.openForm(Form.TASK) }
        binding.quickMaterial.setOnClickListener { setQuickMenuOpen(false); vm.openForm(Form.MATERIAL) }
        binding.quickAnnouncement.setOnClickListener {
            setQuickMenuOpen(false)
            if (vm.isLeader) vm.openForm(Form.ANNOUNCEMENT)
        }
        binding.quickMeeting.setOnClickListener { setQuickMenuOpen(false); vm.openMeetingChoice() }
        binding.nav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.homeFragment -> vm.switchTab(Tab.HOME)
                R.id.workFragment -> vm.switchTab(Tab.WORK)
                R.id.materialsFragment -> vm.switchTab(Tab.MATERIALS)
                R.id.calendarFragment -> vm.switchTab(Tab.CALENDAR)
                R.id.teamFragment -> vm.switchTab(Tab.TEAM)
            }
            true
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    vm.user == null && vm.authMode == AuthMode.SIGN_UP && !vm.busy -> vm.changeAuthMode(AuthMode.LOGIN)
                    binding.quickOverlay.visibility == View.VISIBLE -> setQuickMenuOpen(false)
                    binding.announcementDetailPage.root.visibility == View.VISIBLE -> binding.announcementDetailPage.root.show(false)
                    vm.page == Page.OVERVIEW && vm.form == null && !vm.busy -> finish()
                    else -> vm.back()
                }
            }
        })
    }
    fun toggleProjectRegistrationMenu() {
        if (vm.page == Page.OVERVIEW) setQuickMenuOpen(binding.quickOverlay.visibility != View.VISIBLE)
    }
    private fun setQuickMenuOpen(open: Boolean) {
        val overview = vm.page == Page.OVERVIEW
        val canRegister = vm.user != null && vm.form == null && (overview || vm.page == Page.PROJECT)
        val expanded = open && canRegister
        binding.quickProject.show(overview)
        binding.quickJoin.show(overview)
        binding.quickTask.show(!overview)
        binding.quickMaterial.show(!overview)
        binding.quickMeeting.show(!overview)
        binding.quickAnnouncement.show(!overview && vm.isLeader)
        (binding.quickMenu.layoutParams as FrameLayout.LayoutParams).apply {
            bottomMargin = dp(if (overview) 88 else 136)
            binding.quickMenu.layoutParams = this
        }
        (binding.quickClose.layoutParams as FrameLayout.LayoutParams).apply {
            bottomMargin = dp(if (overview) 24 else 76)
            binding.quickClose.layoutParams = this
        }
        binding.quickOverlay.show(expanded)
        binding.addButton.show(canRegister && !overview && !expanded)
        binding.root.findViewById<View>(R.id.create_project)?.show(canRegister && overview && !expanded)
    }
    private val reminderRefresh = object : Runnable {
        override fun run() { scheduleRender(); binding.root.postDelayed(this,30_000) }
    }
    override fun onStart() { super.onStart(); binding.root.postDelayed(reminderRefresh,30_000); vm.observer = { scheduleRender() }; scheduleRender() }
    override fun onPostResume() { super.onPostResume(); scheduleRender() }
    override fun onStop() { binding.root.removeCallbacks(reminderRefresh); vm.observer = null; super.onStop() }
    override fun onDestroy() {
        dialog?.setOnCancelListener(null); dialog?.dismiss(); formBinding = null
        super.onDestroy()
    }
    private fun scheduleRender() {
        if (renderPosted) return
        renderPosted = true
        binding.root.post { renderPosted = false; if (!isFinishing && !isDestroyed && !supportFragmentManager.isStateSaved) render() }
    }
    private fun destination(): Int = when {
        vm.user == null -> R.id.accountFragment
        vm.page == Page.OVERVIEW -> R.id.overviewFragment
        vm.page == Page.MEETING -> R.id.meetingFragment
        vm.page == Page.INBOX -> R.id.inboxFragment
        vm.page == Page.TASK -> R.id.task_detailFragment
        vm.page == Page.MATERIAL -> R.id.material_detailFragment
        else -> when (vm.tab) {
            Tab.HOME -> R.id.homeFragment
            Tab.WORK -> R.id.workFragment
            Tab.MATERIALS -> R.id.materialsFragment
            Tab.CALENDAR -> R.id.calendarFragment
            Tab.TEAM -> R.id.teamFragment
        }
    }
    private fun render() {
        renderHeader()
        renderTaskDetailMenu()
        binding.screenContent.show(vm.form == null)
        val target = destination()
        val itemId = when (vm.page) { Page.TASK -> vm.taskId; Page.MATERIAL -> vm.materialId; else -> "" }
        val routeKey = "${vm.user?.id}:$target:${vm.projectId}:$itemId"
        // NavController는 실제 Fragment와 뒤로가기 스택을 관리한다.
        // ViewModel에는 기존 선택 항목/필터/데이터 상태만 유지한다.
        if (vm.returningToPreviousScreen) {
            navController.popBackStack()
            vm.returningToPreviousScreen = false
        }
        if (navController.currentDestination?.id != target || navController.currentBackStackEntry?.arguments?.getString("screenKey") != routeKey) {
            val options = NavOptions.Builder().setLaunchSingleTop(true)
            if (target == R.id.accountFragment || target == R.id.overviewFragment)
                options.setPopUpTo(R.id.mobile_navigation, true)
            else if (vm.page == Page.PROJECT)
                options.setPopUpTo(R.id.overviewFragment, false)
            navController.navigate(target, Bundle().apply {
                putString("projectId", vm.projectId)
                putString("itemId", itemId)
                putString("screenKey", routeKey)
            }, options.build())
        }
        navHost.childFragmentManager.primaryNavigationFragment?.let { screen ->
            if (screen.arguments?.getString("screenKey") == routeKey) {
                when (screen) {
                    is ScreenFragment -> screen.refresh()
                    is MeetingFragment -> screen.refresh()
                }
            }
        }
        binding.loading.show(vm.busy || vm.projectsLoading || (vm.page!=Page.OVERVIEW && vm.page!=Page.INBOX && vm.page!=Page.MEETING && vm.featureLoading))
        val inProject = vm.user != null && vm.page != Page.OVERVIEW && vm.page != Page.INBOX && vm.page != Page.MEETING
        binding.navCard.show(inProject && vm.page != Page.TASK && vm.form == null)
        setQuickMenuOpen(binding.quickOverlay.visibility == View.VISIBLE)
        val tabId = when (vm.tab) {
            Tab.HOME -> R.id.homeFragment; Tab.WORK -> R.id.workFragment
            Tab.MATERIALS -> R.id.materialsFragment; Tab.CALENDAR -> R.id.calendarFragment; Tab.TEAM -> R.id.teamFragment
        }
        binding.nav.select(tabId)
        binding.queryError.show(vm.queryError.isNotBlank())
        binding.errorText.text = vm.queryError
        binding.retry.setOnClickListener { vm.retry() }
        syncForm()
        if (vm.message.isNotEmpty()) { showNotice(vm.message); vm.message = "" }
    }
    private fun renderTaskDetailMenu() = with(binding.taskDetailMenu) {
        val task = vm.currentTask
        val editable = task != null && task.status in listOf(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS) && (vm.isLeader || task.createdBy == vm.user?.id)
        val deletable = task != null && task.status in listOf(TaskStatus.NOT_STARTED, TaskStatus.IN_PROGRESS) && task.completionNote.isBlank() && vm.isLeader
        show(vm.page == Page.TASK && (editable || deletable))
        isEnabled = !vm.busy
        setOnClickListener { anchor ->
            val current = vm.currentTask ?: return@setOnClickListener
            androidx.appcompat.widget.PopupMenu(this@MainActivity, anchor).apply {
                if (editable) menu.add("업무 수정").setOnMenuItemClickListener { vm.editTask(); true }
                if (deletable) menu.add("업무 삭제").setOnMenuItemClickListener {
                    androidx.appcompat.app.AlertDialog.Builder(this@MainActivity)
                        .setTitle("업무 삭제")
                        .setMessage("‘${current.title}’ 업무를 삭제할까요? 삭제한 업무는 복구할 수 없어요.")
                        .setNegativeButton("취소", null)
                        .setPositiveButton("삭제") { _, _ -> vm.deleteTask() }
                        .show()
                    true
                }
                show()
            }
        }
    }
    private fun renderHeader() = with(binding) {
        val overview = vm.user == null || vm.page == Page.OVERVIEW
        back.show(!overview && (vm.page != Page.PROJECT || vm.tab == Tab.HOME)); logo.show(overview)
        headerTitle.text = if (overview) android.text.SpannableString("마감요정").apply {
            setSpan(android.text.style.ForegroundColorSpan(Palette.ink), 2, 4, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        } else when {
            vm.page == Page.MEETING -> when(vm.meetingStep) {
                MeetingStep.CHOICE -> "회의 일정 등록"
                MeetingStep.EVENT -> if(vm.meetingDraft.editing!=null) "일정 수정" else "일정 바로 등록"
                MeetingStep.CREATE_POLL -> "시간 투표 열기"
                MeetingStep.RESPOND -> "회의 시간 투표"
                MeetingStep.STATUS -> "투표 현황"
            }
            vm.page == Page.INBOX -> "알림"
            vm.page == Page.TASK -> "업무 상세"
            vm.page == Page.MATERIAL -> "자료 상세"
            vm.tab == Tab.HOME -> vm.project?.projectName ?: "프로젝트"
            vm.tab == Tab.WORK -> "업무"
            vm.tab == Tab.MATERIALS -> getString(R.string.material_library)
            vm.tab == Tab.CALENDAR -> "일정"
            else -> "팀"
        }
        headerTitle.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        headerTitle.textSize = if (overview) 18f else 20f
        bellContainer.visibility = if (vm.user == null) View.GONE else if (vm.page == Page.INBOX || vm.page == Page.MEETING) View.INVISIBLE else View.VISIBLE
        account.show(overview && vm.user != null)
        taskDetailMenu.show(vm.page == Page.TASK && vm.currentTask != null)
        account.text = vm.user?.name?.take(1).orEmpty()
        unreadBadge.show(vm.user != null && vm.unreadCount>0)
        unreadBadge.text = vm.unreadCount.toString()
        bell.contentDescription = "알림 · 읽지 않음 ${vm.unreadCount}개"
    }
    private fun showNotice(text: String) {
        val bar = Snackbar.make(binding.root, text, Snackbar.LENGTH_LONG)
        if (binding.navCard.visibility == View.VISIBLE) {
            bar.setAnchorView(binding.navCard)
        }
        bar.show()
    }
    fun copyInviteCode() {
        val p = vm.project ?: return
        getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("마감요정 초대코드", p.inviteCode))
        showNotice("초대 코드를 복사했어요.")
    }

    fun showAnnouncements() {
        if (vm.projectId.isBlank()) return
        val items = vm.announcements[vm.projectId].orEmpty()
        val labels = items.map { (if (it.recipientIds.isEmpty()) "[전체] " else "[선택 대상] ") + it.title }.toTypedArray()
        val builder = androidx.appcompat.app.AlertDialog.Builder(this).setTitle("공지사항")
        if (items.isEmpty()) builder.setMessage("등록된 공지가 없어요.")
        else builder.setItems(labels) { _, i ->
            showAnnouncement(items[i])
        }
        builder.setNegativeButton("닫기", null)
        builder.show()
    }

    fun showAnnouncement(item: Announcement) {
        binding.announcementDetailPage.announcementDetailTitle.text = item.title
        binding.announcementDetailPage.announcementDetailDate.text = item.createdAt?.toDate()?.toInstant()?.atZone(KOREA_ZONE)
            ?.format(DateTimeFormatter.ofPattern("yyyy. MM. dd", Locale.KOREAN)) ?: "날짜 정보 없음"
        binding.announcementDetailPage.announcementDetailBody.text = item.body
        binding.announcementDetailPage.announcementDetailActions.show(vm.isLeader)
        binding.announcementDetailPage.announcementDetailBack.setOnClickListener { binding.announcementDetailPage.root.show(false) }
        binding.announcementDetailPage.announcementDetailActions.setOnClickListener { anchor ->
            androidx.appcompat.widget.PopupMenu(this, anchor).apply {
                menu.add("수정").setOnMenuItemClickListener {
                    binding.announcementDetailPage.root.show(false)
                    vm.editAnnouncement(item)
                    true
                }
                menu.add("삭제").setOnMenuItemClickListener {
                    androidx.appcompat.app.AlertDialog.Builder(this@MainActivity).setTitle("공지 삭제").setMessage("이 공지를 삭제할까요?")
                        .setNegativeButton("취소", null).setPositiveButton("삭제") { _, _ ->
                            binding.announcementDetailPage.root.show(false)
                            vm.deleteAnnouncement(item)
                        }.show()
                    true
                }
                show()
            }
        }
        binding.announcementDetailPage.root.show(true)
    }

    private fun syncForm() {
        val kind = vm.form
        if (kind == null) {
            if (formBinding != null) getSystemService(android.view.inputmethod.InputMethodManager::class.java).hideSoftInputFromWindow(binding.formPage.windowToken, 0)
            dialog?.dismiss(); dialog = null; binding.formContent.removeAllViews(); binding.formPage.show(false); formBinding = null; displayedForm = null
            return
        }
        if (formBinding == null || displayedForm != kind) showForm(kind)
        val b = formBinding ?: return
        b.save.isEnabled = !vm.busy && !vm.fileImporting
        b.save.text = if (vm.busy) if (kind == Form.COMPLETE) "결과 제출 중…" else "저장 중…"
            else if (kind == Form.COMPLETE) "검토 요청 제출" else if (kind == Form.JOIN) "참여하기" else "저장"
        b.cancel.isEnabled = !vm.busy && !vm.fileImporting
        b.chooseFile.isEnabled = !vm.busy && !vm.fileImporting
        b.clearFile.isEnabled = !vm.busy && !vm.fileImporting
        dialog?.setCancelable(!vm.busy && !vm.fileImporting)
        b.formError.text = vm.formError
        b.fileName.text = vm.attachment?.let { "${it.name} · ${String.format("%.1f", it.sizeBytes / 1024.0)} KB" } ?: "선택한 파일이 없어요."
    }
    private fun showForm(kind: Form) {
        dialog?.setOnCancelListener(null); dialog?.dismiss()
        displayedForm = kind
        val b = DialogItemFormBinding.inflate(layoutInflater)
        formBinding = b
        b.formTitle.text = when (kind) {
            Form.MATERIAL -> if(vm.editingMaterial==null) "자료 등록" else "자료 수정"
            Form.EVENT -> if(vm.editingEvent==null) "일정 등록" else "일정 수정"
            Form.POLL -> "회의 시간 투표 만들기"
            Form.PROJECT -> if (vm.editingProject != null) "프로젝트 수정" else "프로젝트 만들기"; Form.JOIN -> "초대코드로 참여"
            Form.TASK -> "업무 등록"; Form.EDIT_TASK -> "업무 수정"; Form.COMPLETE -> "완료 검토 요청"
            Form.PROGRESS -> "진행 내용 기록"; Form.ANNOUNCEMENT -> "공지 등록"; Form.REVIEW -> if (vm.fields["approve"] == "true") "완료 승인" else "보완 요청"
        }
        b.instructions.show(kind == Form.JOIN || kind == Form.COMPLETE)
        b.instructions.text = if (kind == Form.JOIN) "팀원이 공유한 8자리 초대코드를 입력하세요." else vm.currentTask?.title.orEmpty() + "\n공동 담당자의 작업이 모두 끝났는지 확인한 뒤 검토를 요청해 주세요."
        val taskForm = kind == Form.TASK || kind == Form.EDIT_TASK
        b.nameGroup.show(kind == Form.PROJECT)
        b.titleGroup.show(taskForm || kind in listOf(Form.ANNOUNCEMENT,Form.MATERIAL,Form.EVENT,Form.POLL))
        b.titleLabel.text = when(kind) { Form.MATERIAL -> "자료 제목 *";Form.EVENT -> "일정 제목 *";Form.POLL -> "투표 제목 *";Form.ANNOUNCEMENT -> "공지 제목 *";else -> "업무 제목 *" }
        b.title.hint=b.titleLabel.text
        b.descriptionGroup.show(kind == Form.PROJECT || taskForm || kind in listOf(Form.ANNOUNCEMENT,Form.MATERIAL,Form.POLL))
        b.descriptionLabel.text = if (kind == Form.PROJECT) "프로젝트 설명" else if (kind == Form.ANNOUNCEMENT) "공지 내용 *" else if(kind==Form.MATERIAL) "자료 설명 (선택)" else if(kind==Form.POLL) "투표 설명 (선택)" else "요청 내용 (선택)"
        b.description.hint = b.descriptionLabel.text
        b.codeGroup.show(kind == Form.JOIN)
        b.completionNoteGroup.show(kind == Form.COMPLETE || kind == Form.REVIEW || kind == Form.PROGRESS)
        b.completionNoteLabel.text = if (kind == Form.REVIEW) "검토 의견 (보완 요청 시 필수)" else if (kind == Form.PROGRESS) "진행 내용·도움이 필요한 사항" else "완료 내용 *"
        b.assigneeGroup.show(taskForm)
        b.assigneeLabel.text = "담당자 *"
        b.fileGroup.show(kind == Form.COMPLETE)
        b.dateGroup.show(kind == Form.PROJECT || taskForm)
        b.dateLabel.text = if (taskForm) "마감일 *" else "프로젝트 마감일 (선택)"
        b.clearDate.show(kind == Form.PROJECT)
        fun input(edit: EditText, key: String) {
            edit.setText(vm.fields[key].orEmpty())
            edit.doAfterTextChanged { vm.fields[key] = it.toString() }
        }
        input(b.name, "name"); input(b.title, "title"); input(b.description, "description")
        input(b.code, "code"); input(b.completionNote, "completionNote")
        b.code.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        b.code.filters = arrayOf(InputFilter.AllCaps(), InputFilter.LengthFilter(8))
        b.date.text = vm.fields["date"] ?: if (taskForm) "날짜 선택" else "프로젝트 마감일 (선택)"
        b.date.setOnClickListener {
            val selected = vm.fields["date"]?.let { LocalDate.parse(it) } ?: LocalDate.now(KOREA_ZONE)
            DatePickerDialog(android.view.ContextThemeWrapper(this, R.style.ThemeOverlay_Magam_Neutral), { _, y, m, d ->
                val value = LocalDate.of(y, m + 1, d).toString()
                vm.fields["date"] = value; b.date.text = value
            }, selected.year, selected.monthValue - 1, selected.dayOfMonth).show()
        }
        b.clearDate.setOnClickListener { vm.fields.remove("date"); b.date.text = "프로젝트 마감일 (선택)" }
        b.assignee.show(false); b.requireAttachment.show(vm.isLeader)
        b.selfAssignee.show(!vm.isLeader); b.selfHint.show(!vm.isLeader)
        b.selfAssignee.text = if (kind == Form.EDIT_TASK) vm.currentTask?.assigneeName else "${vm.user?.name} · 본인에게 등록"
        val people = vm.currentMembers
        b.taskOptions.show(taskForm)
        b.criteriaGroup.show(taskForm)
        b.taskAttachmentGroup.show(taskForm && vm.isLeader)
        b.advancedToggle.show(taskForm)
        b.advancedOptions.show(taskForm && vm.fields["advancedExpanded"] == "true")
        b.advancedToggle.setOnClickListener {
            val expanded = vm.fields["advancedExpanded"] != "true"
            vm.fields["advancedExpanded"] = expanded.toString()
            b.advancedOptions.show(expanded)
            b.advancedToggle.text = if (expanded) "고급 설정 · 대표 담당자·검토자  ⌃" else "고급 설정 · 대표 담당자·검토자  ⌄"
        }
        b.requireAttachment.trackTintList = TaskFormUi.switchTrack()
        b.requireAttachment.thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
        b.selectAssignees.show(vm.isLeader)
        fun spinner(view: android.widget.Spinner, labels: List<String>, index: Int, selected: (Int) -> Unit) {
            view.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
            view.setSelection(index.coerceAtLeast(0))
            view.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: AdapterView<*>?) {}
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) { selected(position) }
            }
        }
        fun assignedPeople() = people.filter { it.userId in vm.fields["assigneeIds"].orEmpty().split(",") }
        fun bindRepresentative() {
            val assigned = assignedPeople()
            b.selectAssignees.text = assigned.joinToString(", ") { it.name }.ifBlank { "담당자 선택" } + "  · ${assigned.size}명  ⌄"
            spinner(b.representative, assigned.map { it.name }, assigned.indexOfFirst { it.userId == vm.fields["assigneeId"] }) { i ->
                assigned.getOrNull(i)?.let { vm.fields["assigneeId"] = it.userId }
            }
        }
        fun selectMembers(key: String, title: String, onSelected: () -> Unit) {
            val selected = vm.fields[key].orEmpty().split(",").filter { it.isNotBlank() }.toMutableSet()
            androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title)
                .setMultiChoiceItems(people.map { it.name }.toTypedArray(), people.map { it.userId in selected }.toBooleanArray()) { _, i, checked ->
                    if (checked) selected.add(people[i].userId) else selected.remove(people[i].userId)
                }.setNegativeButton("취소", null).setPositiveButton("적용") { _, _ ->
                    vm.fields[key] = selected.joinToString(","); onSelected()
                }.show()
        }
        bindRepresentative()
        b.selectAssignees.setOnClickListener { TaskFormUi(this, vm).selectAssignees { bindRepresentative() } }
        b.representative.isEnabled = vm.isLeader
        val priorityOrder = listOf(TaskPriority.LOW, TaskPriority.NORMAL, TaskPriority.HIGH)
        b.priority.setOptions(priorityOrder.map { it.label },listOf(R.id.priority_low,R.id.priority_normal,R.id.priority_high))
        b.priority.select(priorityOrder.indexOf(TaskPriority.valueOf(vm.fields["priority"] ?: "NORMAL")))
        b.priority.onSelectionChanged = { vm.fields["priority"] = priorityOrder[it].name }
        spinner(b.reviewer, people.map { it.name }, people.indexOfFirst { it.userId == vm.fields["reviewerId"] }) { i ->
            people.getOrNull(i)?.let { vm.fields["reviewerId"] = it.userId }
        }
        b.reviewer.isEnabled = vm.isLeader
        input(b.completionCriteria, "completionCriteria")
        b.audienceOptions.show(kind == Form.ANNOUNCEMENT)
        b.selectedAudience.isChecked = vm.fields["audience"] == "SELECTED"
        fun bindRecipients() {
            val selected = vm.fields["recipientIds"].orEmpty().split(",")
            b.selectRecipients.text = "대상: " + people.filter { it.userId in selected }.joinToString(", ") { it.name }.ifBlank { "선택해 주세요" }
            b.selectRecipients.show(b.selectedAudience.isChecked)
        }
        b.selectedAudience.setOnCheckedChangeListener { _, checked -> vm.fields["audience"] = if (checked) "SELECTED" else "ALL"; bindRecipients() }
        b.selectRecipients.setOnClickListener { selectMembers("recipientIds", "공지 대상 선택") { bindRecipients() } }
        bindRecipients()
        b.requireAttachment.isChecked = vm.fields["requireAttachment"] == "true"
        b.requireAttachment.setOnCheckedChangeListener { _, checked -> vm.fields["requireAttachment"] = checked.toString() }
        FeatureForms(this,vm).bind(kind,b)
        b.fileCondition.text = if(kind==Form.MATERIAL) "업로드할 파일 필수 · 최대 20MB" else if (vm.currentTask?.requireAttachment == true) "결과 파일 필수 · 최대 20MB" else "결과 파일 선택 · 최대 20MB"
        b.chooseFile.setOnClickListener { picker.launch(arrayOf("*/*")) }
        b.clearFile.setOnClickListener { vm.replaceAttachment(null); syncForm() }
        // 실습 XML의 버튼을 사용하되 기존 접근성/검사 식별자를 유지한다.
        b.save.id = android.R.id.button1; b.cancel.id = android.R.id.button2
        b.save.setOnClickListener { vm.saveForm() }; b.cancel.setOnClickListener { vm.closeForm() }
        binding.formContent.removeAllViews()
        binding.formPageTitle.text = b.formTitle.text
        binding.registrationMode.show(kind in listOf(Form.EVENT, Form.POLL) && vm.isLeader && vm.editingEvent == null)
        binding.registrationMode.text = if(kind == Form.POLL) "일반 일정으로 등록 ›" else "회의 시간 투표로 등록 ›"
        binding.registrationMode.setOnClickListener {
            vm.openForm(if(kind == Form.POLL) Form.EVENT else Form.POLL, mapOf("title" to vm.fields["title"].orEmpty(), "description" to vm.fields["description"].orEmpty()))
        }
        b.formTitle.text = ""
        b.formTitle.show(false)
        val actions=b.save.parent as LinearLayout
        (actions.parent as android.view.ViewGroup).removeView(actions)
        actions.setPadding(dp(20),dp(12),dp(20),dp(16))
        val formLayout=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            addView(b.root,LinearLayout.LayoutParams(-1,0,1f))
            addView(View(this@MainActivity).apply { setBackgroundColor(Palette.line) },LinearLayout.LayoutParams(-1,dp(1)))
            addView(actions,LinearLayout.LayoutParams(-1,-2))
        }
        binding.formContent.addView(formLayout,FrameLayout.LayoutParams(-1,-1))
        binding.formPage.show(true)
        setQuickMenuOpen(false)
        syncForm()
    }
    private fun stageFile(uri: Uri) {
        val targetForm=vm.form
        if (targetForm !in listOf(Form.COMPLETE,Form.MATERIAL)) return
        vm.fileImporting = true
        syncForm()
        val resolver = applicationContext.contentResolver
        Thread {
                var staged: File? = null
                val result = runCatching {
                    val info =
                        resolver
                            .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                            ?.use { cursor ->
                                if (cursor.moveToFirst()) cursor.getString(0) else null
                            } ?: "result-file"
                    val directory = File(cacheDir, "uploads").apply { mkdirs() }
                    val file = File(directory, UUID.randomUUID().toString())
                    staged = file
                    var total = 0L
                    resolver.openInputStream(uri).use { input ->
                        requireNotNull(input) { "파일을 열 수 없어요." }
                        file.outputStream().use { output ->
                            val buffer = ByteArray(8192)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                total += n
                                require(total <= MAX_FILE_BYTES) { "20MB 이하 파일을 선택해 주세요." }
                                output.write(buffer, 0, n)
                            }
                        }
                    }
                    require(total > 0) { "빈 파일은 제출할 수 없어요." }
                    Attachment(
                        Uri.fromFile(file).toString(),
                        info,
                        resolver.getType(uri) ?: "application/octet-stream",
                        total,
                    )
                }
                runOnUiThread {
                    vm.fileImporting = false
                    result
                        .onSuccess {
                            if (vm.form == targetForm) vm.replaceAttachment(it) else staged?.delete()
                        }
                        .onFailure {
                            staged?.delete()
                            vm.formError = it.message ?: "파일을 읽을 수 없어요."
                        }
                    vm.changed()
                }
            }
            .start()
    }

    private val exportPicker = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val material=vm.exportMaterial
        vm.exportMaterial=null
        if(uri!=null && material!=null) {
            val file=File(cacheDir,"export-${material.id}")
            vm.repo.download(material,file) { result -> result.onSuccess {
                Thread {
                    val saved=runCatching { contentResolver.openOutputStream(uri)?.use { output -> file.inputStream().use { input -> input.copyTo(output) } } ?: error("저장 위치를 열 수 없어요.") }
                    file.delete()
                    runOnUiThread { if(!isFinishing && !isDestroyed) showNotice(saved.exceptionOrNull()?.message ?: "파일을 저장했어요.") }
                }.start()
            }.onFailure { file.delete();showNotice(vm.friendly(it)) } }
        }
    }
    fun saveResult(material: Material) {
        vm.exportMaterial=material
        exportPicker.launch(material.fileName.ifBlank { "download" })
    }

    fun openResult(material: Material) {
        if(material.sourceType=="LINK") {
            if(!FeaturePolicy.validLink(material.linkUrl)) { showNotice("올바른 링크가 아니에요.");return }
            try { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(material.linkUrl))) }
            catch(_: android.content.ActivityNotFoundException) { showNotice("링크를 열 수 있는 앱이 없어요.") }
            return
        }
        val safeName =
            material.fileName.replace(Regex("""[^\p{L}\p{N}._ -]"""), "_").takeLast(120).ifBlank {
                "result"
            }
        val target = File(File(cacheDir, "results/${material.id}").apply { mkdirs() }, safeName)
        showNotice("결과 파일을 다운로드하고 있어요…")
        vm.repo.download(material, target) { result ->
            if (!isFinishing && !isDestroyed)
                result
                    .onSuccess { file ->
                        val uri = FileProvider.getUriForFile(this, "$packageName.files", file)
                        val intent =
                            Intent(Intent.ACTION_VIEW)
                                .setDataAndType(uri, material.mimeType)
                                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        try {
                            startActivity(intent)
                        } catch (_: android.content.ActivityNotFoundException) {
                            startActivity(
                                Intent.createChooser(
                                    Intent(Intent.ACTION_SEND)
                                        .setType(material.mimeType)
                                        .putExtra(Intent.EXTRA_STREAM, uri)
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                                    "결과 파일 저장 · 공유",
                                )
                            )
                        }
                    }
                    .onFailure { showNotice(vm.friendly(it)) }
        }
    }
}
