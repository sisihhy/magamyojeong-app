package com.jsh.magamyojeong.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.jsh.magamyojeong.data.TaskStatus
import com.jsh.magamyojeong.data.WorkPolicy
import com.jsh.magamyojeong.databinding.ItemMemberBinding

class MemberAdapter(private val vm: AppViewModel) : RecyclerView.Adapter<MemberAdapter.Holder>() {
    var items: List<com.jsh.magamyojeong.data.Member> = emptyList()
    class Holder(val binding: ItemMemberBinding) : RecyclerView.ViewHolder(binding.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Holder(ItemMemberBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    override fun getItemCount() = items.size
    override fun onBindViewHolder(holder: Holder, position: Int) = with(holder.binding) {
        val m = items[position]
        memberName.text = m.name
        role.text = if (m.role == "LEADER") "  팀장" else if (m.userId == vm.user?.id) "  나" else "  팀원"
        val assigned = vm.currentTasks.filter { it.isAssigned(m.userId) }
        remaining.text = TaskStatus.entries.joinToString(" · ") { state -> "${state.label} ${assigned.count { it.status == state }}" } +
            "\n기한 초과 ${assigned.count { it.status != TaskStatus.DONE && WorkPolicy.daysLeft(it) < 0 }}개"
        memberTasks.showTasks(vm, WorkPolicy.ordered(assigned))
    }
}
