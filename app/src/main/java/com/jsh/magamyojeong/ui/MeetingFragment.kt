package com.jsh.magamyojeong.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import android.view.*
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.card.MaterialCardView
import com.jsh.magamyojeong.R
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.databinding.*
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** The meeting wizard, editor, response and live status share persistent ViewModel state. */
class MeetingFragment : Fragment() {
    private val vm by lazy { ViewModelProvider(requireActivity())[AppViewModel::class.java] }
    private var binding: FragmentMeetingBinding? = null
    private var renderedKey = ""
    private val d get() = vm.meetingDraft
    private val timeFormat = DateTimeFormatter.ofPattern("a h:mm", java.util.Locale.KOREAN)
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        val b=FragmentMeetingBinding.inflate(inflater,container,false);binding=b
        b.meetingTitle.doAfterTextChanged { d.title=it.toString() }
        b.meetingLocation.doAfterTextChanged { d.location=it.toString() }
        b.meetingMemo.doAfterTextChanged { d.memo=it.toString() }
        b.meetingSubmit.setOnClickListener { vm.submitMeeting() }
        return b.root
    }
    override fun onViewCreated(view: View, state: Bundle?) { super.onViewCreated(view,state); refresh() }
    override fun onViewStateRestored(savedInstanceState: Bundle?) {
        super.onViewStateRestored(savedInstanceState)
        renderedKey=""
        refresh()
    }
    fun refresh() {
        val b=binding ?: return
        val key="${System.identityHashCode(d)}:${vm.meetingStep}"
        if(key!=renderedKey) { renderedKey=key;renderStep(b) }
        if(vm.meetingStep in listOf(MeetingStep.RESPOND,MeetingStep.STATUS)) renderPoll(b)
        b.meetingError.text=vm.meetingError
        b.meetingError.show(vm.meetingError.isNotBlank())
        val poll=vm.currentPolls.find { it.id==d.pollId }
        b.meetingSubmit.isEnabled=!vm.busy && (vm.meetingStep!=MeetingStep.RESPOND || (poll?.isOpen()==true && poll.optionIds.all { id -> vm.currentOptions.any { it.id==id } }))
        b.meetingSubmit.text=if(vm.busy) "처리 중…" else when(vm.meetingStep) {
            MeetingStep.CHOICE -> "다음"
            MeetingStep.EVENT -> "저장"
            MeetingStep.CREATE_POLL -> "투표 올리기"
            MeetingStep.RESPOND -> "응답 제출"
            MeetingStep.STATUS -> if(vm.isLeader && poll?.status=="OPEN") "이 시간으로 확정" else "닫기"
        }
    }
    private fun renderStep(b: FragmentMeetingBinding) = with(b) {
        val editor=vm.meetingStep==MeetingStep.EVENT
        val create=vm.meetingStep==MeetingStep.CREATE_POLL
        val pollView=vm.meetingStep in listOf(MeetingStep.RESPOND,MeetingStep.STATUS)
        meetingChoice.show(vm.meetingStep==MeetingStep.CHOICE)
        meetingTitleGroup.show(editor||create);meetingTimeGroup.show(editor)
        meetingModeGroup.show(editor);meetingReminderGroup.show(editor)
        meetingCandidatesGroup.show(create);meetingAttendeesGroup.show(editor||create)
        meetingPollTitle.show(pollView);meetingPollInfo.show(pollView);meetingPollRows.show(pollView)
        meetingSwitchView.show(pollView);meetingResponseHint.show(vm.meetingStep==MeetingStep.RESPOND)
        meetingPending.show(vm.meetingStep==MeetingStep.STATUS);meetingNudge.show(false);meetingClosePoll.show(false)
        meetingProgress.show(!pollView);meetingProgress.progress=if(vm.meetingStep==MeetingStep.CHOICE) 50 else 100
        choicePoll.isEnabled=vm.isLeader;choicePoll.alpha=if(vm.isLeader) 1f else 0.4f;pollPermissionHint.show(!vm.isLeader)
        fun choices() {
            listOf(choiceDirect,choicePoll).forEachIndexed { i,card ->
                card.setCardBackgroundColor(if(d.choice==i) 0xFFF8F8FA.toInt() else android.graphics.Color.WHITE)
                card.setStrokeColor(if(d.choice==i) 0xFF171719.toInt() else 0xFFEAEBEC.toInt())
                card.isSelected=d.choice==i
            }
        }
        choiceDirect.setOnClickListener { d.choice=0;choices() }
        choicePoll.setOnClickListener { if(vm.isLeader) {d.choice=1;choices()} }
        choices()
        meetingTitle.setText(d.title);meetingTitle.isEnabled=!d.confirming
        meetingLocation.setText(d.location);meetingMemo.setText(d.memo)
        meetingMode.setOptions(listOf("대면","온라인"));meetingMode.select(if(d.mode=="ONLINE") 1 else 0)
        fun locationLabel() {
            meetingLocationLabel.text=if(d.mode=="ONLINE") "회의 링크 · 접속 정보" else "장소"
            meetingLocation.hint=if(d.mode=="ONLINE") "회의 링크 또는 접속 정보를 입력해 주세요 (선택)" else "장소를 입력해 주세요 (선택)"
        }
        meetingMode.onSelectionChanged={ d.mode=if(it==0) "IN_PERSON" else "ONLINE";locationLabel() };locationLabel()
        fun timeLabels() {
            meetingDate.text=d.start.format(DateTimeFormatter.ofPattern("M월 d일 (E)",java.util.Locale.KOREAN))+"  ⌄"
            meetingStart.text=d.start.format(timeFormat)+"  ⌄";meetingEnd.text=d.end.format(timeFormat)+"  ⌄"
            val minutes=java.time.Duration.between(d.start,d.end).toMinutes()
            meetingDuration.text=if(minutes%60==0L) "${minutes/60}시간" else "${minutes}분"
            meetingRangeHint.text=if(d.start.toLocalDate()!=d.end.toLocalDate()) "종료 날짜: ${d.end.toLocalDate()}" else ""
            meetingRangeHint.show(meetingRangeHint.text.isNotBlank())
        }
        meetingDate.isEnabled=!d.confirming;meetingStart.isEnabled=!d.confirming;meetingEnd.isEnabled=!d.confirming
        meetingDate.setOnClickListener { pickDate(d.start) { value -> val shift=java.time.temporal.ChronoUnit.DAYS.between(d.start.toLocalDate(),value.toLocalDate());d.start=d.start.plusDays(shift);d.end=d.end.plusDays(shift);timeLabels() } }
        meetingStart.setOnClickListener { pickTime(d.start) { value -> d.start=value;if(d.end<=value)d.end=value.plusHours(1);timeLabels() } }
        meetingEnd.setOnClickListener { pickTime(d.end) { value -> d.end=if(value<=d.start)value.plusDays(1) else value;timeLabels() } }
        timeLabels()
        meetingSelectAll.isEnabled=!d.confirming
        meetingSelectAll.setOnClickListener { d.attendeeIds=vm.currentMembers.take(10).map { it.userId };renderAttendees(b) }
        renderAttendees(b)
        fun reminderLabel() { meetingReminder.text=when(d.reminderMinutes) {-1->"없음";0->"시작할 때";else->"${d.reminderMinutes}분 전"} }
        reminderLabel()
        meetingReminder.setOnClickListener {
            val minutes=listOf(-1,0,5,10,30,60)
            AlertDialog.Builder(requireContext()).setTitle("앱 내 알림").setSingleChoiceItems(arrayOf("없음","시작할 때","5분 전","10분 전","30분 전","1시간 전"),minutes.indexOf(d.reminderMinutes)) { dialog,i ->d.reminderMinutes=minutes[i];reminderLabel();dialog.dismiss() }.setNegativeButton("취소",null).show()
        }
        meetingAddCandidate.setOnClickListener {
            if(d.options.size<5) { val start=d.options.lastOrNull()?.let { LocalDateTime.parse(FeaturePolicy.localTime(it.startAt)).plusDays(1) } ?: d.start;d.options.add(TimeOption(FeaturePolicy.timestamp(start.toString()),FeaturePolicy.timestamp(start.plusHours(1).toString())));renderCandidates(b) }
        }
        meetingCloses.setOnClickListener { pickDate(d.closes) { date -> pickTime(date) { d.closes=it;renderCandidates(b) } } }
        renderCandidates(b)
    }
    private fun renderAttendees(b: FragmentMeetingBinding) {
        b.meetingSelectAll.text="${d.attendeeIds.size}명 선택 · 전체 선택"
        b.meetingAttendees.removeAllViews()
        vm.currentMembers.forEach { person ->
            val selected=person.userId in d.attendeeIds
            val label=TextView(requireContext()).apply {
                text=person.name;textSize=13f;gravity=Gravity.CENTER;minHeight=context.dp(44);setPadding(context.dp(6),0,context.dp(6),0)
                setTextColor(if(selected) android.graphics.Color.WHITE else Palette.ink)
                background=context.rounded(if(selected) Palette.ink else android.graphics.Color.WHITE,9,if(selected) Palette.ink else Palette.line)
                isSelected=selected;isClickable=!d.confirming;isFocusable=true;contentDescription="참석자 ${person.name}, ${if(selected) "선택됨" else "선택 안 됨"}"
                setOnClickListener {
                    if(!d.confirming) { d.attendeeIds=if(selected)d.attendeeIds-person.userId else if(d.attendeeIds.size<10)d.attendeeIds+person.userId else d.attendeeIds;renderAttendees(b) }
                }
            }
            b.meetingAttendees.addView(label,GridLayout.LayoutParams().apply {width=0;height=ViewGroup.LayoutParams.WRAP_CONTENT;columnSpec=GridLayout.spec(GridLayout.UNDEFINED,1f);setMargins(0,0,requireContext().dp(6),requireContext().dp(6))})
        }
    }
    private fun renderCandidates(b: FragmentMeetingBinding) {
        b.candidateCount.text="후보 시간 * · ${d.options.size}/5"
        b.meetingCandidates.removeAllViews()
        d.options.forEachIndexed { i,option ->
            val row=ItemMeetingCandidateBinding.inflate(layoutInflater,b.meetingCandidates,false)
            row.candidateTime.text="${FeaturePolicy.timeLabel(option.startAt)} ~ ${FeaturePolicy.timeLabel(option.endAt)}"
            row.candidateTime.contentDescription="후보 ${i+1} 시간 변경"
            row.candidateTime.setOnClickListener { editCandidate(i,b) }
            row.candidateRemove.contentDescription="후보 ${i+1} 삭제";row.candidateRemove.isEnabled=d.options.size>2;row.candidateRemove.alpha=if(d.options.size>2) 1f else 0.3f
            row.candidateRemove.setOnClickListener { if(d.options.size>2){d.options.removeAt(i);renderCandidates(b)} }
            b.meetingCandidates.addView(row.root)
        }
        b.meetingAddCandidate.isEnabled=d.options.size<5
        b.meetingCloses.text=d.closes.format(DateTimeFormatter.ofPattern("M월 d일 (E) a h:mm",java.util.Locale.KOREAN))+"  ⌄"
    }
    private fun editCandidate(index: Int,b: FragmentMeetingBinding) {
        val original=d.options[index]
        var start=LocalDateTime.parse(FeaturePolicy.localTime(original.startAt));var end=LocalDateTime.parse(FeaturePolicy.localTime(original.endAt))
        pickDate(start) { date ->
            start=date
            pickTime(start) { first ->
                start=first
                pickTime(LocalDateTime.of(start.toLocalDate(),end.toLocalTime())) { last ->
                    end=if(last<=start)last.plusDays(1) else last
                    d.options[index]=TimeOption(FeaturePolicy.timestamp(start.toString()),FeaturePolicy.timestamp(end.toString()));renderCandidates(b)
                }
            }
        }
    }
    private fun renderPoll(b: FragmentMeetingBinding) {
        val poll=vm.currentPolls.find { it.id==d.pollId }
        if(poll==null) { b.meetingPollTitle.text="투표를 불러오는 중이에요.";b.meetingPollRows.removeAllViews();return }
        val options=poll.optionIds.mapNotNull { id ->vm.currentOptions.find { it.id==id } }
        val people=FeaturePolicy.eligibleMembers(poll,vm.currentMembers)
        val responses=vm.currentResponses.filter { it.pollId==poll.id && people.any { p ->p.userId==it.userId } }
        val pending=people.filter { person ->responses.none { it.userId==person.userId } }
        val responseMode=vm.meetingStep==MeetingStep.RESPOND
        val eligible=poll.attendeeIds.isEmpty() || vm.user?.id in poll.attendeeIds
        b.meetingPollTitle.text=poll.title
        b.meetingPollInfo.text="${vm.currentMembers.find { it.userId==poll.createdBy }?.name ?: "팀장"}님이 올렸어요 · ${poll.closesAt?.let { FeaturePolicy.timeLabel(it)+" 마감" } ?: "마감 미설정"}\n${people.size}명 중 ${responses.size}명 응답 · ${when(poll.status){"CONFIRMED"->"확정됨";"CLOSED"->"종료됨";else->if(poll.isOpen()) "응답 가능" else "응답 마감"}}"
        b.meetingSwitchView.text=if(responseMode) "투표 현황" else "응답하기"
        b.meetingSwitchView.show(responseMode || (poll.isOpen() && eligible))
        b.meetingSwitchView.setOnClickListener { vm.changeMeetingStep(if(responseMode) MeetingStep.STATUS else MeetingStep.RESPOND) }
        b.meetingPollRows.removeAllViews()
        val highest=options.maxOfOrNull { option ->responses.count { option.id in it.availableOptionIds } } ?: 0
        options.forEach { option ->
            val row=ItemMeetingVoteBinding.inflate(layoutInflater,b.meetingPollRows,false)
            val yes=responses.filter { option.id in it.availableOptionIds }
            row.voteTime.text="${FeaturePolicy.timeLabel(option.startAt)} ~ ${FeaturePolicy.timeLabel(option.endAt)}"
            row.voteBest.show(!responseMode && yes.size==highest && highest>0)
            row.voteResponse.show(responseMode);row.voteProgress.show(!responseMode);row.voteNames.show(!responseMode)
            if(responseMode) {
                row.voteResponse.contentDescription="후보 ${poll.optionIds.indexOf(option.id)+1} 응답"
                row.voteResponse.setOptions(listOf("가능","어려움"))
                row.voteResponse.select(if(option.id in vm.pollDrafts[poll.id].orEmpty()) 0 else 1)
                row.voteResponse.isEnabled=poll.isOpen() && eligible
                row.voteResponse.onSelectionChanged={ index -> if(poll.isOpen() && eligible) { val ids=vm.pollDrafts[poll.id].orEmpty();vm.pollDrafts[poll.id]=if(index==0)ids+option.id else ids-option.id } }
            } else {
                row.voteProgress.max=people.size.coerceAtLeast(1);row.voteProgress.progress=yes.size
                row.voteNames.text="가능 ${yes.size}/${people.size} · "+yes.joinToString(" · ") { vote ->people.find { it.userId==vote.userId }?.name.orEmpty() }
                val selected=d.selectedOptionId==option.id || (poll.status=="CONFIRMED" && poll.selectedOptionId==option.id)
                row.root.setStrokeColor(if(selected)Palette.ink else Palette.line)
                row.root.setCardBackgroundColor(if(selected)Palette.panel else android.graphics.Color.WHITE)
                row.root.isClickable=vm.isLeader && poll.status=="OPEN";row.root.isFocusable=row.root.isClickable
                row.root.contentDescription="확정 후보 ${poll.optionIds.indexOf(option.id)+1}, ${yes.size}명 가능${if(selected) ", 선택됨" else ""}"
                row.root.setOnClickListener { if(vm.isLeader && poll.status=="OPEN"){d.selectedOptionId=option.id;renderPoll(b)} }
            }
            b.meetingPollRows.addView(row.root)
        }
        b.meetingPending.text="응답 대기 ${pending.size}명\n"+pending.joinToString(" · ") { it.name }
        b.meetingNudge.show(!responseMode && vm.isLeader && pending.isNotEmpty() && poll.status=="OPEN")
        b.meetingNudge.isEnabled=!vm.busy;b.meetingNudge.setOnClickListener { vm.remindMeetingRespondents() }
        b.meetingClosePoll.show(!responseMode && vm.isLeader && poll.status=="OPEN")
        b.meetingClosePoll.setOnClickListener { AlertDialog.Builder(requireContext()).setTitle("투표 종료").setMessage("일정을 확정하지 않고 종료할까요?").setNegativeButton("취소",null).setPositiveButton("종료") { _,_ ->vm.closePoll(poll) }.show() }
    }
    private fun themed()=android.view.ContextThemeWrapper(requireContext(),R.style.ThemeOverlay_Magam_Neutral)
    private fun pickDate(value: LocalDateTime,done: (LocalDateTime)->Unit) {
        DatePickerDialog(themed(),{ _,year,month,day ->done(LocalDateTime.of(java.time.LocalDate.of(year,month+1,day),value.toLocalTime())) },value.year,value.monthValue-1,value.dayOfMonth).show()
    }
    private fun pickTime(value: LocalDateTime,done: (LocalDateTime)->Unit) {
        TimePickerDialog(themed(),{ _,hour,minute ->done(value.withHour(hour).withMinute(minute).withSecond(0).withNano(0)) },value.hour,value.minute,false).show()
    }
    override fun onDestroyView() { super.onDestroyView();binding=null;renderedKey="" }
}
