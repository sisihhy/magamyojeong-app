package com.jsh.magamyojeong.data

import android.net.Uri
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.*
import com.google.firebase.storage.StorageMetadata
import com.jsh.magamyojeong.BuildConfig
import java.security.SecureRandom
import java.time.LocalDate
import java.util.UUID

class MidtermRepository(private val backend: FirebaseBackend) {
    val features = ProjectFeaturesRepository(backend)
    private val db
        get() = backend.db

    val uid
        get() = backend.auth.currentUser?.uid

    val hasAnonymousSession
        get() = backend.auth.currentUser?.isAnonymous == true

    fun signOut() = backend.auth.signOut()

    private fun storeProfile(account: FirebaseUser, name: String, done: (Result<User>) -> Unit) {
        val ref = db.collection("users").document(account.uid)
        db.runTransaction { tx ->
                val old = tx.get(ref)
                val data = mutableMapOf<String, Any>("name" to name)
                account.email?.let { data["email"] = it }
                if (!old.exists()) data["createdAt"] = FieldValue.serverTimestamp()
                tx.set(ref, data, SetOptions.merge())
            }
            .addOnSuccessListener { done(Result.success(User(account.uid, name))) }
            .addOnFailureListener { done(Result.failure(it)) }
    }

    private fun finishAccount(account: FirebaseUser, name: String?, done: (Result<User>) -> Unit) {
        val displayName =
            name
                ?: account.displayName.orEmpty().ifBlank {
                    account.email.orEmpty().substringBefore('@')
                }
        // Linked accounts need the refreshed email claim before writing the profile.
        account
            .getIdToken(true)
            .addOnSuccessListener {
                account
                    .updateProfile(
                        UserProfileChangeRequest.Builder().setDisplayName(displayName).build()
                    )
                    .addOnSuccessListener { storeProfile(account, displayName, done) }
                    .addOnFailureListener { done(Result.failure(it)) }
            }
            .addOnFailureListener { done(Result.failure(it)) }
    }

    fun restoreSession(done: (Result<User?>) -> Unit) {
        val current = backend.auth.currentUser
        if (current == null || current.isAnonymous) {
            done(Result.success(null))
            return
        }
        finishAccount(current, null) { result -> done(result.map { it }) }
    }

    fun signIn(email: String, password: String, done: (Result<User>) -> Unit) {
        backend.auth
            .signInWithEmailAndPassword(email.trim(), password)
            .addOnSuccessListener { result ->
                val account = result.user
                if (account == null) done(Result.failure(Exception("로그인 정보를 확인할 수 없어요.")))
                else finishAccount(account, null, done)
            }
            .addOnFailureListener { done(Result.failure(it)) }
    }

    fun signUp(name: String, email: String, password: String, done: (Result<User>) -> Unit) {
        fun created(account: FirebaseUser?) {
            if (account == null) done(Result.failure(Exception("계정을 만들지 못했어요.")))
            else finishAccount(account, name.trim(), done)
        }
        fun create() {
            backend.auth
                .createUserWithEmailAndPassword(email.trim(), password)
                .addOnSuccessListener { created(it.user) }
                .addOnFailureListener { done(Result.failure(it)) }
        }
        val previous = backend.auth.currentUser
        if (previous?.isAnonymous == true) {
            previous
                .getIdToken(true)
                .addOnSuccessListener {
                    previous
                        .linkWithCredential(EmailAuthProvider.getCredential(email.trim(), password))
                        .addOnSuccessListener { created(it.user) }
                        .addOnFailureListener { done(Result.failure(it)) }
                }
                .addOnFailureListener { error ->
                    val codes =
                        generateSequence<Throwable>(error) { it.cause }
                            .filterIsInstance<FirebaseAuthException>()
                            .map { it.errorCode }
                            .toList()
                    val messages =
                        generateSequence<Throwable>(error) { it.cause }
                            .joinToString(" ") { it.message.orEmpty() }
                    if (
                        EmulatorSessionRecovery.shouldRenew(
                            BuildConfig.USE_FIREBASE_EMULATORS,
                            true,
                            codes,
                            messages,
                        )
                    ) {
                        backend.auth.signOut()
                        create()
                    } else done(Result.failure(error))
                }
        } else create()
    }

    fun watchMemberships(
        userId: String,
        done: (List<String>?, Exception?) -> Unit,
    ): ListenerRegistration =
        db.collection("project_members").whereEqualTo("userId", userId).addSnapshotListener {
            snapshot,
            error ->
            done(snapshot?.documents?.mapNotNull { it.getString("projectId") }, error)
        }

    fun loadProject(id: String, done: (Project?, Exception?) -> Unit) {
        db.collection("projects")
            .document(id)
            .get()
            .addOnSuccessListener { d ->
                done(
                    if (d.exists())
                        Project(
                            d.id,
                            d.getString("projectName").orEmpty(),
                            d.getString("description").orEmpty(),
                            d.getString("inviteCode").orEmpty(),
                            d.getString("createdBy").orEmpty(),
                            d.getTimestamp("deadline"),
                            d.getTimestamp("createdAt"),
                            d.getString("status") ?: "ACTIVE",
                            d.getTimestamp("completedAt"),
                        )
                    else null,
                    null,
                )
            }
            .addOnFailureListener { done(null, it) }
    }

    fun watchProject(id: String, done: (Project?, Exception?) -> Unit): ListenerRegistration =
        db.collection("projects")
            .document(id)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) { done(null, error); return@addSnapshotListener }
                val d = snapshot
                done(
                    if (d.exists())
                        Project(
                            d.id,
                            d.getString("projectName").orEmpty(),
                            d.getString("description").orEmpty(),
                            d.getString("inviteCode").orEmpty(),
                            d.getString("createdBy").orEmpty(),
                            d.getTimestamp("deadline"),
                            d.getTimestamp("createdAt"),
                            d.getString("status") ?: "ACTIVE",
                            d.getTimestamp("completedAt"),
                        )
                    else null,
                    null,
                )
            }


    fun watchTasks(
        projectId: String,
        done: (List<WorkTask>?, Exception?) -> Unit,
    ): ListenerRegistration =
        db.collection("tasks").whereEqualTo("projectId", projectId).addSnapshotListener {
            snap,
            error ->
            try {
                done(
                    snap?.documents?.map { d ->
                        WorkTask(
                            d.id,
                            projectId,
                            d.getString("title").orEmpty(),
                            d.getString("description").orEmpty(),
                            d.getString("assigneeId").orEmpty(),
                            d.getString("assigneeName").orEmpty(),
                            d.getTimestamp("dueDate") ?: error("업무 마감일이 없습니다."),
                            TaskStatus.valueOf(d.getString("status") ?: "NOT_STARTED"),
                            d.getBoolean("requireAttachment") ?: false,
                            d.getString("createdBy").orEmpty(),
                            d.getTimestamp("createdAt"),
                            d.getString("completionNote").orEmpty(),
                            d.getString("completedBy").orEmpty(),
                            d.getString("completionMaterialId").orEmpty(),
                            (d.get("assigneeIds") as? List<*>)?.filterIsInstance<String>() ?: listOf(d.getString("assigneeId").orEmpty()),
                            TaskPriority.valueOf(d.getString("priority") ?: "NORMAL"),
                            d.getString("reviewerId").orEmpty(),
                            d.getString("completionCriteria").orEmpty(),
                            d.getString("reviewNote").orEmpty(),
                            d.getTimestamp("updatedAt"),
                            d.getString("progressNote").orEmpty(),
                            d.getTimestamp("submittedAt"),
                            d.getTimestamp("reviewedAt"),
                            d.getTimestamp("completedAt"),
                            d.getString("reviewedBy").orEmpty(),
                        )
                    },
                    error,
                )
            } catch (e: Exception) {
                done(null, e)
            }
        }

    fun watchMembers(
        projectId: String,
        done: (List<Member>?, Exception?) -> Unit,
    ): ListenerRegistration =
        db.collection("project_members").whereEqualTo("projectId", projectId).addSnapshotListener {
            snap,
            error ->
            done(
                snap?.documents?.map {
                    Member(
                        projectId,
                        it.getString("userId").orEmpty(),
                        it.getString("displayName").orEmpty(),
                        it.getString("role") ?: "MEMBER",
                    )
                },
                error,
            )
        }

    fun watchMaterials(
        projectId: String,
        done: (List<Material>?, Exception?) -> Unit,
    ): ListenerRegistration =
        db.collection("materials").whereEqualTo("projectId", projectId).addSnapshotListener {
            snap,
            error ->
            done(
                snap?.documents?.map {
                    Material(
                        it.id,
                        projectId,
                        it.getString("title").orEmpty(),
                        it.getString("fileName").orEmpty(),
                        it.getString("storagePath").orEmpty(),
                        it.getString("mimeType") ?: "application/octet-stream",
                        it.getLong("sizeBytes") ?: 0,
                        it.getString("relatedTaskId").orEmpty(),
                        it.getString("uploadedBy").orEmpty(),
                        it.getString("sourceType") ?: "FILE", it.getString("materialType") ?: "TASK_RESULT",
                        it.getString("description").orEmpty(), it.getString("linkUrl").orEmpty(),
                        it.getTimestamp("updatedAt"), it.getBoolean("deletionPending") ?: false,
                    )
                },
                error,
            )
        }

    fun updateProject(project: Project, name: String, description: String, deadline: LocalDate?, done: (Result<Unit>) -> Unit) {
        db.collection("projects").document(project.id).update(mapOf(
            "projectName" to name.trim(), "description" to description.trim(),
            "deadline" to (deadline?.let(WorkPolicy::dueDate) ?: FieldValue.delete()),
            "updatedAt" to FieldValue.serverTimestamp(),
        )).addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun setProjectStatus(project: Project, status: String, done: (Result<Unit>) -> Unit) {
        require(status in listOf("ACTIVE", "COMPLETED", "DELETED"))
        val ref = db.collection("projects").document(project.id)
        db.runTransaction { tx ->
            val latest = tx.get(ref)
            check((latest.getString("status") ?: "ACTIVE") == project.status && project.status != "DELETED") { "프로젝트 상태가 변경됐어요. 다시 확인해 주세요." }
            tx.update(ref, mapOf(
                "status" to status, "updatedAt" to FieldValue.serverTimestamp(),
                "completedAt" to if (status == "COMPLETED") FieldValue.serverTimestamp() else FieldValue.delete(),
            ))
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun createProject(
        name: String,
        description: String,
        deadline: LocalDate?,
        user: User,
        done: (Result<String>) -> Unit,
    ) {
        val ref = db.collection("projects").document()
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        val code = (1..8).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
        val invite = db.collection("project_invites").document(code)
        db.runTransaction { tx ->
                check(!tx.get(invite).exists()) { "초대코드가 중복됐어요. 다시 시도해 주세요." }
                val data =
                    mutableMapOf<String, Any>(
                        "projectName" to name.trim(),
                        "description" to description.trim(),
                        "inviteCode" to code,
                        "createdBy" to user.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                if (deadline != null) data["deadline"] = WorkPolicy.dueDate(deadline)
                tx.set(ref, data)
                tx.set(
                    db.collection("project_members").document("${ref.id}:${user.id}"),
                    mapOf(
                        "projectId" to ref.id,
                        "userId" to user.id,
                        "displayName" to user.name,
                        "role" to "LEADER",
                        "joinedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                tx.set(invite, mapOf("projectId" to ref.id, "createdBy" to user.id))
                ref.id
            }
            .addOnSuccessListener { done(Result.success(it)) }
            .addOnFailureListener { done(Result.failure(it)) }
    }

    fun joinProject(code: String, user: User, done: (Result<String>) -> Unit) {
        db.runTransaction { tx ->
                val invitation =
                    tx.get(db.collection("project_invites").document(code.trim().uppercase()))
                val projectId = invitation.getString("projectId") ?: error("초대코드를 확인해 주세요.")
                val member = db.collection("project_members").document("$projectId:${user.id}")
                if (!tx.get(member).exists())
                    tx.set(
                        member,
                        mapOf(
                            "projectId" to projectId,
                            "userId" to user.id,
                            "displayName" to user.name,
                            "role" to "MEMBER",
                            "joinCode" to code.trim().uppercase(),
                            "joinedAt" to FieldValue.serverTimestamp(),
                        ),
                    )
                projectId
            }
            .addOnSuccessListener { done(Result.success(it)) }
            .addOnFailureListener { done(Result.failure(it)) }
    }

    fun createTask(
        projectId: String,
        user: User,
        draft: TaskDraft,
        done: (Result<String>) -> Unit,
    ) {
        val ref = db.collection("tasks").document()
        // Transactions require the server, so offline writes do not sit indefinitely in the queue.
        db.runTransaction { tx ->
                check(
                    tx.get(db.collection("project_members").document("$projectId:${user.id}"))
                        .exists()
                ) {
                    "프로젝트 참여 상태를 확인해 주세요."
                }
                val reviewer = draft.reviewerId.ifBlank {
                    tx.get(db.collection("projects").document(projectId)).getString("createdBy").orEmpty()
                }
                tx.set(
                    ref,
                    mapOf(
                        "projectId" to projectId,
                        "title" to draft.title.trim(),
                        "description" to draft.description.trim(),
                        "assigneeId" to draft.assigneeId,
                        "assigneeName" to draft.assigneeName,
                        "assigneeIds" to draft.assigneeIds,
                        "priority" to draft.priority.name,
                        "reviewerId" to reviewer,
                        "completionCriteria" to draft.completionCriteria,
                        "dueDate" to WorkPolicy.dueDate(draft.dueDate),
                        "status" to "NOT_STARTED",
                        "requireAttachment" to draft.requireAttachment,
                        "createdBy" to user.id,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
                ref.id
            }
            .addOnSuccessListener { done(Result.success(it)) }
            .addOnFailureListener { done(Result.failure(it)) }
    }

    fun updateTask(task: WorkTask, draft: TaskDraft, done: (Result<Unit>) -> Unit) {
        val ref = db.collection("tasks").document(task.id)
        db.runTransaction { tx ->
            val latest = tx.get(ref)
            val member = tx.get(db.collection("project_members").document("${task.projectId}:$uid"))
            val leader = member.getString("role") == "LEADER"
            check(latest.exists() && latest.getString("status") in listOf("NOT_STARTED", "IN_PROGRESS") && member.exists() &&
                (leader || latest.getString("createdBy") == uid)) { "최신 업무 상태와 수정 권한을 확인해 주세요." }
            check(latest.getTimestamp("updatedAt") == task.updatedAt && latest.getString("title") == task.title && latest.getString("description") == task.description &&
                latest.getTimestamp("dueDate") == task.dueDate && latest.getString("assigneeId") == task.assigneeId &&
                latest.getBoolean("requireAttachment") == task.requireAttachment) { "다른 구성원이 수정했어요. 창을 닫고 최신 업무를 확인해 주세요." }
            val changes = mutableMapOf<String, Any>(
                "title" to draft.title.trim(), "description" to draft.description.trim(),
                "priority" to draft.priority.name, "completionCriteria" to draft.completionCriteria,
                "dueDate" to WorkPolicy.dueDate(draft.dueDate), "updatedAt" to FieldValue.serverTimestamp())
            if (leader) {
                changes["assigneeIds"] = draft.assigneeIds
                changes["reviewerId"] = draft.reviewerId
                changes["assigneeId"] = draft.assigneeId
                changes["assigneeName"] = draft.assigneeName
                changes["requireAttachment"] = draft.requireAttachment
            }
            tx.update(ref, changes)
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun deleteTask(task: WorkTask, done: (Result<Unit>) -> Unit) {
        val ref = db.collection("tasks").document(task.id)
        db.runTransaction { tx ->
            val latest = tx.get(ref)
            val member = tx.get(db.collection("project_members").document("${task.projectId}:$uid"))
            check(latest.exists() && latest.getString("status") in listOf("NOT_STARTED", "IN_PROGRESS") && !latest.contains("completionMaterialId") && !latest.contains("completionNote") && member.getString("role") == "LEADER") {
                "팀장만 완료 전 업무를 삭제할 수 있어요. 최신 상태를 확인해 주세요."
            }
            tx.delete(ref)
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun startTask(task: WorkTask, done: (Result<Unit>) -> Unit) {
        val ref = db.collection("tasks").document(task.id)
        db.runTransaction { tx ->
                val latest = tx.get(ref)
                check(
                    (latest.get("assigneeIds") as? List<*> ?: listOf(latest.getString("assigneeId"))).contains(uid) &&
                        latest.getString("status") == "NOT_STARTED"
                ) {
                    "담당자와 최신 업무 상태를 확인해 주세요."
                }
                tx.update(
                    ref,
                    mapOf("status" to "IN_PROGRESS", "updatedAt" to FieldValue.serverTimestamp()),
                )
            }
            .addOnSuccessListener { done(Result.success(Unit)) }
            .addOnFailureListener { done(Result.failure(it)) }
    }

    fun completeTask(
        task: WorkTask,
        user: User,
        note: String,
        attachment: Attachment?,
        done: (Result<Unit>) -> Unit,
    ) {
        val violation = WorkPolicy.validateCompletion(task, user.id, note, attachment)
        if (violation != null) return done(Result.failure(IllegalArgumentException(violation)))
        val materialId = UUID.randomUUID().toString()
        val path = "projects/${task.projectId}/tasks/${task.id}/$materialId"
        fun commit() {
            val ref = db.collection("tasks").document(task.id)
            db.runTransaction { tx ->
                    val latest = tx.get(ref)
                    check(latest.getTimestamp("updatedAt") == task.updatedAt && latest.getString("status") == "IN_PROGRESS") {
                        "업무 상태가 변경됐어요. 최신 업무를 확인해 주세요."
                    }
                    val changes =
                        mutableMapOf<String, Any>(
                            "status" to "IN_REVIEW",
                            "reviewNote" to "",
                            "completionNote" to note.trim(),
                            "completedBy" to user.id,
                            "submittedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    if (!latest.contains("reviewerId")) changes["reviewerId"] = task.reviewerId
                    changes["completionMaterialId"] = FieldValue.delete()
                    if (attachment != null) {
                        changes["completionMaterialId"] = materialId
                        tx.set(
                            db.collection("materials").document(materialId),
                            mapOf(
                                "projectId" to task.projectId,
                                "title" to "${task.title} 결과",
                                "sourceType" to "FILE",
                                "materialType" to "TASK_RESULT",
                                "uploadedBy" to user.id,
                                "fileName" to attachment.name,
                                "storagePath" to path,
                                "mimeType" to attachment.mimeType,
                                "sizeBytes" to attachment.sizeBytes,
                                "relatedTaskId" to task.id,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            ),
                        )
                    }
                    tx.update(ref, changes)
                    recordEvent(tx, task.id, "SUBMITTED")
                }
                .addOnSuccessListener { done(Result.success(Unit)) }
                .addOnFailureListener { e ->
                    if (attachment != null) backend.storage.reference.child(path).delete()
                    done(Result.failure(e))
                }
        }
        if (attachment == null) commit()
        else
            backend.storage.reference
                .child(path)
                .putFile(
                    Uri.parse(attachment.uri),
                    StorageMetadata.Builder().setContentType(attachment.mimeType).build(),
                )
                .addOnSuccessListener { commit() }
                .addOnFailureListener { done(Result.failure(it)) }
    }

    fun watchTaskEvents(taskId: String, done: (List<TaskEvent>?, Exception?) -> Unit): ListenerRegistration =
        db.collection("tasks").document(taskId).collection("events").addSnapshotListener { snapshot, error ->
            done(snapshot?.documents?.map { TaskEvent(it.getString("type").orEmpty(), it.getTimestamp("createdAt"), it.getString("actorId").orEmpty()) }, error)
        }

    private fun recordEvent(tx: com.google.firebase.firestore.Transaction, taskId: String, type: String) {
        tx.set(db.collection("tasks").document(taskId).collection("events").document(), mapOf(
            "type" to type, "actorId" to uid.orEmpty(), "createdAt" to FieldValue.serverTimestamp(),
        ))
    }

    fun saveProgress(task: WorkTask, note: String, done: (Result<Unit>) -> Unit) {
        val ref = db.collection("tasks").document(task.id)
        db.runTransaction { tx ->
            val latest = tx.get(ref)
            check(latest.getTimestamp("updatedAt") == task.updatedAt && latest.getString("status") == "IN_PROGRESS") { "업무가 변경됐어요. 최신 상태를 확인해 주세요." }
            tx.update(ref, mapOf("progressNote" to note.trim(), "updatedAt" to FieldValue.serverTimestamp()))
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun reviewTask(task: WorkTask, approve: Boolean, note: String, done: (Result<Unit>) -> Unit) {
        val ref = db.collection("tasks").document(task.id)
        db.runTransaction { tx ->
            val latest = tx.get(ref)
            val assigned = latest.get("assigneeIds") as? List<*> ?: listOf(latest.getString("assigneeId"))
            check(latest.getString("status") == "IN_REVIEW" && latest.getTimestamp("updatedAt") == task.updatedAt &&
                latest.getString("reviewerId") == uid && uid !in assigned) { "검토 권한과 최신 업무 상태를 확인해 주세요." }
            check(approve || note.trim().isNotEmpty()) { "보완 요청 이유를 입력해 주세요." }
            recordEvent(tx, task.id, if (approve) "APPROVED" else "CHANGES_REQUESTED")
            tx.update(ref, mapOf("status" to if (approve) "DONE" else "IN_PROGRESS",
                "reviewNote" to note.trim(), "reviewedBy" to uid.orEmpty(),
                "reviewedAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
                "completedAt" to if (approve) FieldValue.serverTimestamp() else FieldValue.delete()))
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun reopenTask(task: WorkTask, done: (Result<Unit>) -> Unit) {
        val ref = db.collection("tasks").document(task.id)
        db.runTransaction { tx ->
            val latest = tx.get(ref)
            val membership = tx.get(db.collection("project_members").document("${task.projectId}:$uid"))
            check(membership.getString("role") == "LEADER" && latest.getString("status") == "DONE" &&
                latest.getTimestamp("updatedAt") == task.updatedAt) { "팀장만 완료된 업무를 다시 열 수 있어요." }
            recordEvent(tx, task.id, "REOPENED")
            tx.update(ref, mapOf("status" to "IN_PROGRESS", "completedAt" to FieldValue.delete(),
                "reviewNote" to "결과 수정으로 다시 열린 업무예요. 수정 후 재검토를 요청해 주세요.", "updatedAt" to FieldValue.serverTimestamp()))
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun watchAnnouncements(projectId: String, done: (List<Announcement>?, Exception?) -> Unit): ListenerRegistration {
        val visible = mutableMapOf<String, List<Announcement>>()
        fun listen(query: Query, key: String) = query.addSnapshotListener { snap, error ->
            if (error != null) done(null, error)
            else {
                visible[key] = snap?.documents.orEmpty().map { d -> Announcement(d.id, projectId,
                    d.getString("title").orEmpty(), d.getString("body").orEmpty(), d.getString("createdBy").orEmpty(),
                    (d.get("recipientIds") as? List<*>)?.filterIsInstance<String>().orEmpty(), d.getTimestamp("createdAt"), d.getTimestamp("updatedAt")) }
                if(visible.size==2) done(visible.values.flatten().distinctBy { it.id }.sortedByDescending { it.createdAt }, null)
            }
        }
        val query = db.collection("announcements").whereEqualTo("projectId", projectId)
        val all = listen(query.whereEqualTo("audience", "ALL"), "all")
        val selected = listen(query.whereArrayContains("recipientIds", uid.orEmpty()), "selected")
        return ListenerRegistration { all.remove(); selected.remove() }
    }

    fun saveAnnouncement(projectId: String, title: String, body: String, recipients: List<String>, id: String?, done: (Result<Unit>) -> Unit) {
        val ref = id?.let { db.collection("announcements").document(it) } ?: db.collection("announcements").document()
        db.runTransaction { tx ->
            val data = mutableMapOf<String, Any>("projectId" to projectId, "title" to title.trim(), "body" to body.trim(),
                "audience" to if (recipients.isEmpty()) "ALL" else "SELECTED", "recipientIds" to recipients,
                "createdBy" to uid.orEmpty(), "updatedAt" to FieldValue.serverTimestamp())
            if (id == null) data["createdAt"] = FieldValue.serverTimestamp()
            tx.set(ref, data, SetOptions.merge())
        }.addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun deleteAnnouncement(id: String, done: (Result<Unit>) -> Unit) {
        db.collection("announcements").document(id).delete()
            .addOnSuccessListener { done(Result.success(Unit)) }.addOnFailureListener { done(Result.failure(it)) }
    }

    fun download(material: Material, file: java.io.File, done: (Result<java.io.File>) -> Unit) {
        backend.storage.reference
            .child(material.storagePath)
            .getFile(file)
            .addOnSuccessListener { done(Result.success(file)) }
            .addOnFailureListener { done(Result.failure(it)) }
    }
}
