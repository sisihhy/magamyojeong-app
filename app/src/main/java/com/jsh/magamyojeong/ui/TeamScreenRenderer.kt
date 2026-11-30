package com.jsh.magamyojeong.ui

import android.view.View
import com.jsh.magamyojeong.R
import com.jsh.magamyojeong.databinding.FragmentTeamBinding

/** 팀 화면: 팀원 필터와 팀원별 업무 진행 현황을 표시한다. */
fun ScreenRenderer.team(b: FragmentTeamBinding) = with(b) {
    teamFilterGroup.setOnCheckedStateChangeListener(null)
    teamFilterGroup.removeAllViews()
    val choices = listOf(null to "전체") + vm.currentMembers.map { it.userId to it.name }
    choices.forEach { (memberId, label) ->
        val chip = activity.layoutInflater.inflate(R.layout.item_team_filter, teamFilterGroup, false)
            as com.google.android.material.chip.Chip
        chip.apply {
            id = View.generateViewId()
            text = label
            isChecked = memberId == vm.teamMemberFilter
            setOnCheckedChangeListener { _, checked ->
                if (checked && vm.teamMemberFilter != memberId) {
                    vm.teamMemberFilter = memberId
                    vm.changed()
                }
            }
        }
        teamFilterGroup.addView(chip)
    }
    if (memberList.adapter == null) { memberList.prepareList(); memberList.adapter = MemberAdapter(vm) }
    (memberList.adapter as MemberAdapter).apply {
        items = vm.currentMembers.filter { vm.teamMemberFilter == null || it.userId == vm.teamMemberFilter }
        notifyDataSetChanged()
    }
    inviteCode.text = vm.project?.inviteCode.orEmpty()
    shareInvite.show(vm.isLeader)
    inviteCode.show(vm.isLeader);inviteLabel.show(vm.isLeader)
    shareInvite.setOnClickListener { activity.copyInviteCode() }
}
