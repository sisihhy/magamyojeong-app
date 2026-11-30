package com.jsh.magamyojeong.ui

import androidx.appcompat.app.AlertDialog
import com.jsh.magamyojeong.MainActivity
import com.jsh.magamyojeong.data.*

class PlannerDialogs(private val activity: MainActivity, private val vm: AppViewModel) {
    fun chooseRegistration() {
        vm.openMeetingChoice()
    }
    fun event(item: CalendarEvent) {
        val builder=AlertDialog.Builder(activity).setTitle(item.title)
            .setMessage("${if(item.eventType=="MEETING") "확정 회의" else "일반 일정"}\n${FeaturePolicy.timeLabel(item.startAt)} ~ ${FeaturePolicy.timeLabel(item.endAt)}\n${if(item.details.mode=="ONLINE") "온라인" else "대면"} · ${item.details.location}\n${item.details.memo}\n참석자: ${vm.currentMembers.filter { item.details.attendeeIds.isEmpty() || it.userId in item.details.attendeeIds }.joinToString(", ") { it.name }}")
            .setPositiveButton("닫기",null)
        if(vm.isLeader || (item.createdBy==vm.user?.id && item.sourcePollId.isBlank())) {
            builder.setNeutralButton("수정") { _,_ -> vm.openMeetingEvent(item) }
            builder.setNegativeButton("삭제") { _,_ -> AlertDialog.Builder(activity).setTitle("일정 삭제")
                .setMessage(if(item.sourcePollId.isBlank()) "이 일정을 삭제할까요?" else "확정 회의를 삭제하고 연결된 투표를 종료할까요?")
                .setNegativeButton("취소",null).setPositiveButton("삭제") { _,_ -> vm.deleteEvent(item) }.show() }
        }
        builder.show()
    }
    fun polls() {
        val items=vm.currentPolls
        val builder=AlertDialog.Builder(activity).setTitle("회의 시간 투표")
        if(items.isEmpty()) builder.setMessage("등록된 회의 투표가 없어요.")
        else builder.setItems(items.map { "[${pollState(it)}] ${it.title}" }.toTypedArray()) { _,i -> poll(items[i]) }
        builder.setNegativeButton("닫기",null)
        if(vm.isLeader) builder.setPositiveButton("투표 만들기") { _,_ -> vm.openMeetingChoice() }
        builder.show()
    }
    private fun pollState(item: MeetingPoll) = when {
        item.status=="CONFIRMED" -> "확정"
        item.status=="CLOSED" -> "종료"
        !item.isOpen() -> "응답 마감"
        else -> "진행 중"
    }
    fun poll(item: MeetingPoll) { vm.openMeetingPoll(item) }
    fun notifications() { vm.openInbox() }

    fun openNotification(item: InboxItem) {
        vm.markRead(listOf(item)) {
            vm.selectProject(item.projectId, navigate = false, onReady = {
                when(item.referenceType) {
                    "TASK" -> vm.tasks[item.projectId].orEmpty().find { it.id==item.referenceId }?.let { vm.openTask(it) } ?: missing()
                    "ANNOUNCEMENT" -> vm.announcements[item.projectId].orEmpty().find { it.id==item.referenceId }?.let { activity.showAnnouncement(it) } ?: missing()
                    "POLL" -> vm.currentPolls.find { it.id==item.referenceId }?.let { poll(it) } ?: missing()
                    "EVENT" -> vm.currentEvents.find { it.id==item.referenceId }?.let { event(it) } ?: missing()
                }
            })
        }
    }
    private fun missing() { AlertDialog.Builder(activity).setMessage("삭제되었거나 더 이상 접근할 수 없는 항목이에요.").setPositiveButton("확인",null).show() }
}
