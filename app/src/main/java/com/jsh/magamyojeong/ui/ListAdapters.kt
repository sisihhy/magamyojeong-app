package com.jsh.magamyojeong.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.jsh.magamyojeong.R
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.databinding.*

// 실습과 같이 항목 XML → ViewHolder → Adapter 순서로 목록을 구성한다.
class ProjectAdapter(private val vm: AppViewModel) : RecyclerView.Adapter<ProjectAdapter.Holder>() {
    var items: List<Project> = emptyList()
    class Holder(val binding: ItemProjectBinding) : RecyclerView.ViewHolder(binding.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemProjectBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    override fun getItemCount() = items.size
    override fun onBindViewHolder(holder: Holder, position: Int) = with(holder.binding) {
        val p = items[position]
        val uid = vm.user?.id.orEmpty()
        val tasks = vm.tasks[p.id].orEmpty()
        val next = WorkPolicy.next(tasks, uid)
        content.setBackgroundResource(R.drawable.bg_panel)
        val ink = Palette.ink
        val muted = Palette.muted
        projectName.text = p.projectName
        projectStatus.text = when { p.isCompleted -> "완료 · 보관됨"; p.isOverdue() -> "마감 지남 · ${p.deadline?.let(WorkPolicy::localDay)}"; p.deadline != null -> "${WorkPolicy.localDay(p.deadline)} 마감"; else -> "진행 중" }
        projectStatus.setTextColor(if (p.isOverdue()) Palette.red else muted)
        projectName.setTextColor(muted)
        chevron.setTextColor(0xFFA8B0BD.toInt())
        nextLabel.text = if (p.isCompleted) "완료 프로젝트" else if (next == null) "" else "내 다음 업무"
        nextLabel.setTextColor(muted)
        nextTask.text = if (p.isCompleted) "보관된 업무와 자료 보기" else next?.title ?: if (p.id in vm.loadedTasks) "내 업무를 모두 마쳤어요" else "업무를 불러오는 중…"
        nextTask.setTextColor(ink)
        due.text = if (p.isCompleted) "" else next?.let { dueText(it) }.orEmpty()
        due.setTextColor(if (next != null && WorkPolicy.daysLeft(next) <= 0) Palette.red else Palette.amber)
        counts.text = if (p.id !in vm.loadedTasks) "업무 현황을 불러오는 중이에요" else
            "프로젝트 남은 작업 ${tasks.count { it.status != TaskStatus.DONE }} · 내 남은 작업 ${tasks.count { it.isAssigned(uid) && it.status != TaskStatus.DONE }}"
        counts.setTextColor(muted)
        root.setOnClickListener { vm.selectProject(p.id) }
        root.setOnLongClickListener(if (p.createdBy == uid) android.view.View.OnLongClickListener {
            if (!vm.busy) showProjectMenu(it, vm, p)
            true
        } else null)
        androidx.core.view.ViewCompat.replaceAccessibilityAction(root,
            androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_LONG_CLICK,
            if (p.createdBy == uid) "프로젝트 관리" else null,
            if (p.createdBy == uid) androidx.core.view.accessibility.AccessibilityViewCommand { view, _ ->
                if (!vm.busy) showProjectMenu(view, vm, p)
                true
            } else null)

    }
}

class TaskAdapter(private val vm: AppViewModel, private val appearance: String = "list") : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    var items: List<WorkTask> = emptyList()
    class Holder(val binding: ItemTaskBinding) : RecyclerView.ViewHolder(binding.root)
    class UrgentHolder(val binding: ItemUrgentTaskBinding) : RecyclerView.ViewHolder(binding.root)
    class UpcomingHolder(val binding: ItemUpcomingTaskBinding) : RecyclerView.ViewHolder(binding.root)
    override fun getItemCount() = items.size
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (appearance) {
            "urgent" -> UrgentHolder(ItemUrgentTaskBinding.inflate(inflater, parent, false))
            "upcoming" -> UpcomingHolder(ItemUpcomingTaskBinding.inflate(inflater, parent, false))
            else -> Holder(ItemTaskBinding.inflate(inflater, parent, false))
        }
    }
    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val task = items[position]
        holder.itemView.setOnClickListener { vm.openTask(task) }
        when (holder) {
            is Holder -> with(holder.binding) {
                taskTitle.text = task.title
                priorityDot.background = priorityDot.context.rounded(when(task.priority) { TaskPriority.HIGH -> 0xFFFF6363.toInt(); TaskPriority.NORMAL -> 0xFFFFC043.toInt(); else -> 0xFFCDD0D5.toInt() },100)
                priorityDot.contentDescription = "우선순위 ${task.priority.label}"
                taskMeta.text = "${WorkPolicy.localDay(task.dueDate)} 마감 | ${task.assigneeName}"
                bindStatus(status, task.status)
            }
            is UrgentHolder -> with(holder.binding) {
                taskTitle.text = task.title
                bindStatus(status, task.status)
                val creator = vm.currentMembers.find { it.userId == task.createdBy }?.name ?: "팀원"
                taskMeta.text = "${task.priority.label} · ${creator}님이 배정했어요"
                due.text = WorkPolicy.deadlineLabel(WorkPolicy.daysLeft(task))
                due.setTextColor(if (WorkPolicy.daysLeft(task) <= 0) Palette.red else Palette.muted)
            }
            is UpcomingHolder -> with(holder.binding) {
                val days = WorkPolicy.daysLeft(task)
                dayCount.text = kotlin.math.abs(days).toString()
                dayLabel.text = if (days < 0) "일 지남" else "일 후"
                taskTitle.text = task.title
                taskMeta.text = "${task.priority.label} · ${dueText(task)}"
            }
        }
    }
}

class MaterialAdapter(private val vm: AppViewModel) : RecyclerView.Adapter<MaterialAdapter.Holder>() {
    var items: List<Material> = emptyList()
    class Holder(val binding: ItemMaterialBinding) : RecyclerView.ViewHolder(binding.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemMaterialBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    override fun getItemCount() = items.size
    override fun onBindViewHolder(holder: Holder, position: Int) = with(holder.binding) {
        val item = items[position]
        fileType.text = if(item.sourceType=="LINK") "LINK" else if (item.mimeType.startsWith("image/")) "IMG" else item.fileName.substringAfterLast('.', "FILE").uppercase().take(4)
        fileType.setTextColor(Palette.muted)
        fileType.background=fileType.context.rounded(0xFFEAEBEC.toInt(),4)
        fileType.contentDescription="자료 유형 ${fileType.text}"
        fileName.text = (if(item.deletionPending) "[삭제 대기] " else "") + item.title
        fileMeta.text = "${vm.currentMembers.find { it.userId == item.uploadedBy }?.name ?: "팀원"} · ${if(item.materialType=="TASK_RESULT") "업무 결과" else if(item.sourceType=="LINK") "링크" else "공유 파일"}"
        root.setOnClickListener { vm.openMaterial(item) }
    }
}

fun RecyclerView.prepareList() {
    layoutManager = LinearLayoutManager(context)
    isNestedScrollingEnabled = false
    itemAnimator = null
}
fun RecyclerView.showTasks(vm: AppViewModel, tasks: List<WorkTask>, appearance: String = "list") {
    if (adapter == null) { prepareList(); adapter = TaskAdapter(vm, appearance) }
    (adapter as TaskAdapter).apply { items = tasks; notifyDataSetChanged() }
}
fun RecyclerView.showMaterials(vm: AppViewModel, files: List<Material>) {
    if (adapter == null) { prepareList(); adapter = MaterialAdapter(vm) }
    (adapter as MaterialAdapter).apply { items = files; notifyDataSetChanged() }
}
