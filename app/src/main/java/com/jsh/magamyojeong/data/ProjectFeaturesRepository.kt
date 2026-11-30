package com.jsh.magamyojeong.data

import android.net.Uri
import com.google.firebase.Timestamp
import com.google.firebase.firestore.*
import com.google.firebase.storage.StorageMetadata
import java.util.UUID

/** Other project features share the same authenticated backend as MidtermRepository. */
class ProjectFeaturesRepository(private val backend: FirebaseBackend) {
    private val db get() = backend.db
    private val uid get() = backend.auth.currentUser?.uid.orEmpty()
    private fun strings(d: DocumentSnapshot, key: String) = (d.get(key) as? List<*>)?.filterIsInstance<String>().orEmpty()
    private fun <T> watch(collection: String, projectId: String, decode: (DocumentSnapshot) -> T,
        done: (List<T>?, Exception?) -> Unit): ListenerRegistration =
        db.collection(collection).whereEqualTo("projectId",projectId).addSnapshotListener { snap, error ->
            try { done(snap?.documents?.map(decode), error) } catch (e: Exception) { done(null,e) }
        }
    fun watchEvents(p: String, done: (List<CalendarEvent>?, Exception?) -> Unit) = watch("calendar_events", p, { d ->
        CalendarEvent(d.id,p,d.getString("title").orEmpty(),d.getString("eventType") ?: "GENERAL",
            d.getTimestamp("startAt")!!,d.getTimestamp("endAt")!!,d.getString("createdBy").orEmpty(),
            d.getTimestamp("createdAt"),d.getTimestamp("updatedAt"),d.getString("sourcePollId").orEmpty(),
            MeetingDetails(d.getString("meetingMode") ?: "IN_PERSON",d.getString("location").orEmpty(),d.getString("memo").orEmpty(),strings(d,"attendeeIds"),d.getLong("reminderMinutes")?.toInt() ?: -1)) }, done)
    fun watchPolls(p: String, done: (List<MeetingPoll>?, Exception?) -> Unit) = watch("meeting_polls", p, { d ->
        MeetingPoll(d.id,p,d.getString("title").orEmpty(),d.getString("description").orEmpty(),d.getString("status") ?: "OPEN",
            d.getString("createdBy").orEmpty(),d.getTimestamp("createdAt"),d.getTimestamp("updatedAt"),
            d.getTimestamp("closesAt"),strings(d,"optionIds"),d.getString("selectedOptionId").orEmpty(),strings(d,"attendeeIds")) }, done)
    fun watchOptions(p: String, done: (List<PollOption>?, Exception?) -> Unit) = watch("meeting_poll_options",p,{ d ->
        PollOption(d.id,p,d.getString("pollId").orEmpty(),d.getTimestamp("startAt")!!,d.getTimestamp("endAt")!!) },done)
    fun watchResponses(p: String, done: (List<PollResponse>?, Exception?) -> Unit) = watch("meeting_poll_responses",p,{ d ->
        PollResponse(d.id,p,d.getString("pollId").orEmpty(),d.getString("userId").orEmpty(),strings(d,"availableOptionIds")) },done)
    fun watchReads(done: (Map<String,Timestamp>?, Exception?) -> Unit): ListenerRegistration =
        db.collection("notification_reads").whereEqualTo("userId",uid).addSnapshotListener { snap,error ->
            done(snap?.documents?.mapNotNull { d -> d.getTimestamp("readAt")?.let { d.getString("referenceKey").orEmpty() to it } }?.toMap(),error)
        }
    fun markRead(items: List<InboxItem>, done: (Result<Unit>) -> Unit) {
        val chunks=items.chunked(400)
        fun save(index: Int) {
            if(index>=chunks.size) { done(Result.success(Unit));return }
            val batch=db.batch()
            chunks[index].forEach { item -> batch.set(db.collection("notification_reads").document("$uid:${item.key}"),
                mapOf("userId" to uid,"referenceKey" to item.key,"readAt" to FieldValue.serverTimestamp())) }
            batch.commit().addOnSuccessListener { save(index+1) }.addOnFailureListener { done(Result.failure(it)) }
        }
        save(0)
    }

    fun saveMaterial(projectId: String, title: String, description: String, link: String?, attachment: Attachment?,
        editing: Material?, done: (Result<String>) -> Unit) {
        val id=editing?.id ?: UUID.randomUUID().toString()
        val ref=db.collection("materials").document(id)
        val path="projects/$projectId/shared/$uid/$id"
        fun commit() {
            db.runTransaction { tx ->
                val old=if(editing!=null) tx.get(ref) else null
                if(editing!=null) check(old!!.exists() && old.getTimestamp("updatedAt")==editing.updatedAt && old.getString("materialType")=="SHARED" && old.getBoolean("deletionPending")!=true) { "자료가 변경됐어요. 최신 내용을 확인해 주세요." }
                val data=mutableMapOf<String,Any>("title" to title.trim(),"description" to description.trim(),"updatedAt" to FieldValue.serverTimestamp())
                if(editing==null) {
                    data.putAll(mapOf("projectId" to projectId,"materialType" to "SHARED","uploadedBy" to uid,"createdAt" to FieldValue.serverTimestamp(),"deletionPending" to false))
                    if(link!=null) data.putAll(mapOf("sourceType" to "LINK","linkUrl" to link.trim()))
                    else {
                        val file=requireNotNull(attachment) { "파일을 선택해 주세요." }
                        data.putAll(mapOf("sourceType" to "FILE","fileName" to file.name,"storagePath" to path,"mimeType" to file.mimeType,"sizeBytes" to file.sizeBytes))
                    }
                    tx.set(ref,data)
                } else {
                    if(editing.sourceType=="LINK") data["linkUrl"]=link.orEmpty().trim()
                    tx.update(ref,data)
                }
                id
            }.addOnSuccessListener { done(Result.success(it)) }.addOnFailureListener { error ->
                if(editing==null && attachment!=null) backend.storage.reference.child(path).delete()
                done(Result.failure(error))
            }
        }
        if(editing==null && link==null && attachment!=null) backend.storage.reference.child(path)
            .putFile(Uri.parse(attachment.uri),StorageMetadata.Builder().setContentType(attachment.mimeType).build())
            .addOnSuccessListener { commit() }.addOnFailureListener { done(Result.failure(it)) }
        else commit()
    }
    fun deleteMaterial(item: Material, done: (Result<Unit>) -> Unit) {
        val ref=db.collection("materials").document(item.id)
        db.runTransaction { tx ->
            val latest=tx.get(ref)
            check(latest.exists() && latest.getString("materialType")=="SHARED") { "공유 자료만 삭제할 수 있어요." }
            check(latest.getBoolean("deletionPending")==true || latest.getTimestamp("updatedAt")==item.updatedAt) { "자료가 변경됐어요. 최신 내용을 확인해 주세요." }
            tx.update(ref,mapOf("deletionPending" to true,"updatedAt" to FieldValue.serverTimestamp()))
        }.addOnSuccessListener {
            fun removeMetadata() { ref.delete().addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) } }
            if(item.sourceType=="LINK") removeMetadata()
            else backend.storage.reference.child(item.storagePath).delete().addOnSuccessListener { removeMetadata() }.addOnFailureListener { error ->
                if((error as? com.google.firebase.storage.StorageException)?.errorCode==com.google.firebase.storage.StorageException.ERROR_OBJECT_NOT_FOUND) removeMetadata()
                else done(Result.failure(Exception("파일 삭제를 마치지 못했어요. 자료 상세에서 삭제를 다시 눌러 주세요.",error)))
            }
        }.addOnFailureListener { done(Result.failure(it)) }
    }
    fun saveEvent(projectId: String, title: String, start: Timestamp, end: Timestamp, editing: CalendarEvent?, done: (Result<String>) -> Unit) =
        saveEventWithDetails(projectId,title,start,end,editing,editing?.details,done)
    fun saveEventWithDetails(projectId: String, title: String, start: Timestamp, end: Timestamp, editing: CalendarEvent?, details: MeetingDetails?, done: (Result<String>) -> Unit) {
        val ref=db.collection("calendar_events").document(editing?.id ?: UUID.randomUUID().toString())
        db.runTransaction { tx ->
            if(editing!=null) check(tx.get(ref).getTimestamp("updatedAt")==editing.updatedAt) { "일정이 변경됐어요. 최신 내용을 확인해 주세요." }
            val data=mutableMapOf<String,Any>("title" to title.trim(),"startAt" to start,"endAt" to end,"updatedAt" to FieldValue.serverTimestamp())
            (details ?: editing?.details)?.let { data.putAll(it.fields()) }
            if(editing==null) { data.putAll(mapOf("projectId" to projectId,"eventType" to "GENERAL","createdBy" to uid,"createdAt" to FieldValue.serverTimestamp()));tx.set(ref,data) }
            else tx.update(ref,data)
            ref.id
        }.addOnSuccessListener { done(Result.success(it)) }.addOnFailureListener { done(Result.failure(it)) }
    }
    fun deleteEvent(event: CalendarEvent, done: (Result<Unit>) -> Unit) {
        val ref=db.collection("calendar_events").document(event.id)
        db.runTransaction { tx ->
            check(tx.get(ref).getTimestamp("updatedAt")==event.updatedAt) { "일정이 변경됐어요. 다시 확인해 주세요." }
            if(event.sourcePollId.isNotBlank()) {
                val poll=db.collection("meeting_polls").document(event.sourcePollId)
                check(tx.get(poll).getString("status")=="CONFIRMED") { "연결된 투표 상태를 확인해 주세요." }
                tx.update(poll,mapOf("status" to "CLOSED","updatedAt" to FieldValue.serverTimestamp()))
            }
            tx.delete(ref)
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }
    fun createPoll(projectId: String, title: String, description: String, options: List<TimeOption>, closes: Timestamp?, done: (Result<String>) -> Unit) =
        createPollForAttendees(projectId,title,description,options,closes,emptyList(),done)
    fun createPollForAttendees(projectId: String, title: String, description: String, options: List<TimeOption>, closes: Timestamp?, attendeeIds: List<String>, done: (Result<String>) -> Unit) {
        val ref=db.collection("meeting_polls").document()
        val refs=options.map { db.collection("meeting_poll_options").document() }
        db.runTransaction { tx ->
            val data=mutableMapOf<String,Any>("projectId" to projectId,"title" to title.trim(),"description" to description.trim(),
                "status" to "OPEN","createdBy" to uid,"createdAt" to FieldValue.serverTimestamp(),"updatedAt" to FieldValue.serverTimestamp(),"optionIds" to refs.map { it.id })
            if(attendeeIds.isNotEmpty()) data["attendeeIds"]=attendeeIds
            if(closes!=null) data["closesAt"]=closes
            tx.set(ref,data)
            refs.forEachIndexed { i, optionRef -> tx.set(optionRef,mapOf("projectId" to projectId,"pollId" to ref.id,"startAt" to options[i].startAt,"endAt" to options[i].endAt)) }
            ref.id
        }.addOnSuccessListener { done(Result.success(it)) }.addOnFailureListener { done(Result.failure(it)) }
    }
    fun respondPoll(poll: MeetingPoll, optionIds: List<String>, done: (Result<Unit>) -> Unit) {
        val ref=db.collection("meeting_polls").document(poll.id)
        db.runTransaction { tx ->
            val latest=tx.get(ref)
            check(latest.getString("status")=="OPEN" && (latest.getTimestamp("closesAt")?.let { it>Timestamp.now() } ?: true)) { "응답이 마감되었어요." }
            check(strings(latest,"attendeeIds").let { it.isEmpty() || uid in it }) { "이 투표의 참석 대상이 아니에요." }
            check(optionIds.distinct().size==optionIds.size && strings(latest,"optionIds").containsAll(optionIds)) { "후보 시간을 확인해 주세요." }
            tx.set(db.collection("meeting_poll_responses").document("${poll.id}:$uid"),mapOf("projectId" to poll.projectId,"pollId" to poll.id,"userId" to uid,"availableOptionIds" to optionIds,"respondedAt" to FieldValue.serverTimestamp()))
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }
    fun confirmPoll(poll: MeetingPoll, option: PollOption, done: (Result<Unit>) -> Unit) = confirmPollWithDetails(poll,option,null,done)
    fun confirmPollWithDetails(poll: MeetingPoll, option: PollOption, details: MeetingDetails?, done: (Result<Unit>) -> Unit) {
        val ref=db.collection("meeting_polls").document(poll.id)
        val event=db.collection("calendar_events").document(poll.id)
        db.runTransaction { tx ->
            val latest=tx.get(ref);val selected=tx.get(db.collection("meeting_poll_options").document(option.id))
            check(latest.getString("status")=="OPEN" && strings(latest,"optionIds").contains(option.id) && selected.getString("pollId")==poll.id) { "투표가 변경되었거나 이미 확정됐어요." }
            tx.update(ref,mapOf("status" to "CONFIRMED","selectedOptionId" to option.id,"updatedAt" to FieldValue.serverTimestamp()))
            val eventData=mutableMapOf<String,Any>("projectId" to poll.projectId,"title" to latest.getString("title").orEmpty(),"eventType" to "MEETING",
                "startAt" to selected.getTimestamp("startAt")!!,"endAt" to selected.getTimestamp("endAt")!!,"createdBy" to uid,"sourcePollId" to poll.id,
                "createdAt" to FieldValue.serverTimestamp(),"updatedAt" to FieldValue.serverTimestamp())
            val metadata=details ?: MeetingDetails(attendeeIds = poll.attendeeIds)
            eventData.putAll(metadata.fields())
            tx.set(event,eventData)
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }
    fun closePoll(poll: MeetingPoll, done: (Result<Unit>) -> Unit) {
        val ref=db.collection("meeting_polls").document(poll.id)
        db.runTransaction { tx ->
            check(tx.get(ref).getString("status")=="OPEN") { "열린 투표만 종료할 수 있어요." }
            tx.update(ref,mapOf("status" to "CLOSED","updatedAt" to FieldValue.serverTimestamp()))
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }
}
