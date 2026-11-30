package com.jsh.magamyojeong.ui

import androidx.core.widget.doAfterTextChanged
import com.jsh.magamyojeong.R
import com.jsh.magamyojeong.data.FeaturePolicy
import com.jsh.magamyojeong.databinding.FragmentMaterialDetailBinding
import com.jsh.magamyojeong.databinding.FragmentMaterialsBinding

/** 자료 화면의 표시와 입력 반응은 자료 기능 담당 코드로 분리한다. */
fun ScreenRenderer.connectMaterialSearch(b: FragmentMaterialsBinding) {
    b.search.setValue(vm.materialQuery)
    b.search.doAfterTextChanged { vm.materialQuery = it.toString(); materials(b) }
}

fun ScreenRenderer.materials(b: FragmentMaterialsBinding) = with(b) {
    addMaterial.setOnClickListener { vm.openForm(Form.MATERIAL) }
    summary.text = "프로젝트에서 공유한 자료 ${vm.currentMaterials.size}개"
    materialScopeGroup.setOnCheckedStateChangeListener(null)
    materialScopeGroup.check(if(vm.materialScopeMine) R.id.filter_mine else R.id.material_scope_all)
    materialScopeGroup.setOnCheckedStateChangeListener { _, ids ->
        vm.materialScopeMine = R.id.filter_mine in ids; vm.changed()
    }
    val chips = listOf(filterAll, filterDocument, filterImage, filterLink, filterResult)
    val labels = listOf("전체", "문서", "이미지", "링크", "업무 결과")
    filterGroup.setOnCheckedStateChangeListener(null)
    filterGroup.check(chips[labels.indexOf(vm.materialFilter).coerceAtLeast(0)].id)
    filterGroup.setOnCheckedStateChangeListener { _, ids ->
        vm.materialFilter = labels[chips.indexOfFirst { it.id in ids }.coerceAtLeast(0)]
        vm.changed()
    }
    val items = vm.currentMaterials.filter { (!vm.materialScopeMine || it.uploadedBy == uid) && FeaturePolicy.materialMatches(it,vm.materialQuery,vm.materialFilter,uid) }
    emptyMaterials.display(if(vm.featureLoading) "자료를 불러오는 중이에요" else "자료가 없습니다", if(vm.featureLoading) "잠시만 기다려 주세요." else "다른 필터를 선택하거나 자료를 등록해 보세요.", items.isEmpty())
    materialList.showMaterials(vm, items)
}

fun ScreenRenderer.materialDetail(b: FragmentMaterialDetailBinding) = with(b) {
    back.setOnClickListener { vm.back() }
    val item = vm.currentMaterial
    missing.display("자료를 찾을 수 없어요", "목록에서 다시 확인해 주세요.", item == null)
    listOf(kind, fileName, fileMeta, fileType.parent as android.view.View,
        description.parent.parent as android.view.View, preview, download, relatedTask, editMaterial, deleteMaterial).forEach { it.show(item != null) }
    if (item == null) return@with
    fileName.text = item.title
    fileMeta.text = "등록자 ${vm.currentMembers.find { it.userId == item.uploadedBy }?.name ?: "팀원"}\n" + if(item.sourceType=="LINK") item.linkUrl else "${item.fileName} · ${String.format("%.1f",item.sizeBytes/1024.0)} KB"
    kind.text = if(item.materialType=="TASK_RESULT") "업무 결과" else "공유 자료"
    fileType.text = if(item.sourceType=="LINK") "LINK" else item.fileName.substringAfterLast('.', "FILE").uppercase()
    description.text = item.description.ifBlank { item.title } + if(item.deletionPending) "\n삭제 대기 중이에요. 삭제를 다시 누르면 파일 정리를 재시도해요." else ""
    preview.setOnClickListener { activity.openResult(item) }
    preview.text = if(item.sourceType=="LINK") "링크 열기" else "미리보기"
    preview.show(!item.deletionPending)
    download.show(item.sourceType=="FILE" && !item.deletionPending)
    download.setOnClickListener { activity.saveResult(item) }
    val canManage=item.materialType=="SHARED" && (vm.isLeader || item.uploadedBy==uid)
    editMaterial.show(canManage && !item.deletionPending);deleteMaterial.show(canManage)
    editMaterial.isEnabled=!vm.busy;deleteMaterial.isEnabled=!vm.busy
    deleteMaterial.text=if(item.deletionPending) "자료 삭제 재시도" else "자료 삭제"
    editMaterial.setOnClickListener { vm.editMaterial(item) }
    deleteMaterial.setOnClickListener {
        androidx.appcompat.app.AlertDialog.Builder(activity).setTitle("자료 삭제").setMessage("자료와 연결된 파일을 삭제할까요?")
            .setNegativeButton("취소",null).setPositiveButton("삭제") { _,_ -> vm.deleteMaterial(item) }.show()
    }
    val task = vm.currentTasks.find { it.id == item.relatedTaskId }
    relatedTask.show(task != null)
    relatedTask.setOnClickListener { task?.let { vm.openTask(it) } }
}
