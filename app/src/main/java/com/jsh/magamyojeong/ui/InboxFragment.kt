package com.jsh.magamyojeong.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.tabs.TabLayout
import com.jsh.magamyojeong.MainActivity
import com.jsh.magamyojeong.R
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.databinding.FragmentInboxBinding
import com.jsh.magamyojeong.databinding.ItemNotificationBinding
import java.time.LocalDate
import java.time.format.DateTimeFormatter

class InboxFragment : ScreenFragment() {
    private var binding: FragmentInboxBinding? = null
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val b = FragmentInboxBinding.inflate(inflater, container, false)
        binding = b
        b.inboxTabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) { vm.inboxFilter = tab.position; vm.changed() }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        b.inboxList.prepareList()
        b.inboxList.adapter = InboxAdapter(vm) { item -> (requireActivity() as MainActivity).planner.openNotification(item) }
        b.markAllRead.setOnClickListener {
            vm.markRead(vm.inbox.filter { FeaturePolicy.unread(it, vm.notificationReads[it.key]) })
        }
        return b.root
    }
    override fun bindScreen() {
        val b = binding ?: return
        if (b.inboxTabs.selectedTabPosition != vm.inboxFilter) b.inboxTabs.getTabAt(vm.inboxFilter)?.select()
        val items = vm.inbox.filter {
            when(vm.inboxFilter) {
                1 -> it.referenceType == "ANNOUNCEMENT"
                2 -> it.referenceType == "TASK"
                3 -> it.referenceType == "POLL" || it.referenceType == "EVENT"
                else -> true
            }
        }
        (b.inboxList.adapter as InboxAdapter).apply { this.items = items; notifyDataSetChanged() }
        b.emptyInbox.display("알림이 없어요", "새 소식이 있으면 여기에 표시돼요.", items.isEmpty())
        b.markAllRead.isEnabled = !vm.busy && vm.unreadCount > 0
        b.markAllRead.alpha = if (b.markAllRead.isEnabled) 1f else 0.4f
    }
    override fun onDestroyView() { super.onDestroyView(); binding = null }
}

private class InboxAdapter(private val vm: AppViewModel, private val open: (InboxItem) -> Unit) : RecyclerView.Adapter<InboxAdapter.Holder>() {
    var items: List<InboxItem> = emptyList()
    class Holder(val binding: ItemNotificationBinding) : RecyclerView.ViewHolder(binding.root)
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(ItemNotificationBinding.inflate(LayoutInflater.from(parent.context), parent, false))
    override fun getItemCount() = items.size
    override fun onBindViewHolder(holder: Holder, position: Int) = with(holder.binding) {
        val item = items[position]
        val unread = FeaturePolicy.unread(item, vm.notificationReads[item.key])
        root.setBackgroundColor(ContextCompat.getColor(root.context, if(unread) R.color.notification_unread else R.color.white))
        unreadDot.visibility = if(unread) View.VISIBLE else View.INVISIBLE
        val kind = when(item.referenceType) { "ANNOUNCEMENT" -> "공지사항"; "TASK" -> "업무 알림"; else -> "회의 알림" }
        notificationKind.text = "$kind · ${vm.projects[item.projectId]?.projectName.orEmpty()}"
        notificationTitle.text = item.title.substringAfter(": ", item.title)
        val time = item.occurredAt?.toDate()?.toInstant()?.atZone(KOREA_ZONE)
        notificationTime.text = time?.format(DateTimeFormatter.ofPattern(if(time.toLocalDate() == LocalDate.now(KOREA_ZONE)) "a h:mm" else "M/d HH:mm", java.util.Locale.KOREAN)).orEmpty()
        root.contentDescription = "${if(unread) "읽지 않음, " else ""}${notificationKind.text}, ${notificationTitle.text}, ${notificationTime.text}"
        root.setOnClickListener { if(!vm.busy) open(item) }
    }
}
