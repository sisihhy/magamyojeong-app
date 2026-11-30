package com.jsh.magamyojeong

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.jsh.magamyojeong.data.*
import java.io.File
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Explicit online deployment check. Ordinary UI tests never use the production project. */
@RunWith(AndroidJUnit4::class)
class OnlineFirebaseSmokeTest {
    private fun <T> result(block: ((Result<T>) -> Unit) -> Unit): T {
        val latch = CountDownLatch(1)
        var outcome: Result<T>? = null
        block {
            outcome = it
            latch.countDown()
        }
        assertTrue("Online operation must finish", latch.await(90, TimeUnit.SECONDS))
        return outcome!!.getOrThrow()
    }

    @Test
    fun twoOnlineAccountsShareProjectTaskAndOriginalFile() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("onlineSmoke") == "true")
        check(!BuildConfig.USE_FIREBASE_EMULATORS)
        verifyTwoAccountsShareProjectTaskAndOriginalFile("magamyojung-7f7a4")
    }

    @Test
    fun twoLocalAccountsShareProjectTaskAndOriginalFile() {
        assumeTrue(BuildConfig.USE_FIREBASE_EMULATORS)
        verifyTwoAccountsShareProjectTaskAndOriginalFile(BuildConfig.FIREBASE_EMULATOR_PROJECT)
    }

    private fun verifyTwoAccountsShareProjectTaskAndOriginalFile(expectedProject: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val backend = FirebaseBackend(context)
        assertEquals(expectedProject, backend.db.app.options.projectId)
        val repo = MidtermRepository(backend)
        repo.signOut()
        val stamp = System.currentTimeMillis()
        val password = "Check-${UUID.randomUUID()}"
        val ownerEmail = "cloud-owner-$stamp@example.com"
        val memberEmail = "cloud-member-$stamp@example.com"
        val owner = result<User> { repo.signUp("온라인 검증 팀장", ownerEmail, password, it) }
        val projectId =
            result<String> {
                repo.createProject("온라인 연결 확인 $stamp", "두 계정과 실제 파일 교환 자동 검증", null, owner, it)
            }
        fun document(collection: String, id: String) =
            Tasks.await(
                backend.db.collection(collection).document(id).get(Source.SERVER),
                30,
                TimeUnit.SECONDS,
            )
        val invitation = document("projects", projectId).getString("inviteCode")!!
        repo.signOut()
        val member = result<User> { repo.signUp("온라인 검증 팀원", memberEmail, password, it) }
        assertNotEquals(owner.id, member.id)
        assertEquals(projectId, result<String> { repo.joinProject(invitation, member, it) })
        assertEquals(
            "MEMBER",
            document("project_members", "$projectId:${member.id}").getString("role"),
        )
        repo.signOut()
        assertEquals(owner.id, result<User> { repo.signIn(ownerEmail, password, it) }.id)
        assertEquals(
            "LEADER",
            document("project_members", "$projectId:${owner.id}").getString("role"),
        )
        val taskId =
            result<String> {
                repo.createTask(
                    projectId,
                    owner,
                    TaskDraft(
                        "온라인 결과 파일 제출 확인",
                        "실제 업로드와 다른 계정 다운로드 확인",
                        LocalDate.now(KOREA_ZONE),
                        member.id,
                        member.name,
                        true,
                    ),
                    it,
                )
            }
        repo.signOut()
        assertEquals(member.id, result<User> { repo.signIn(memberEmail, password, it) }.id)
        val data = document("tasks", taskId)
        val task =
            WorkTask(
                taskId,
                projectId,
                data.getString("title")!!,
                data.getString("description")!!,
                member.id,
                member.name,
                data.getTimestamp("dueDate")!!,
                TaskStatus.NOT_STARTED,
                true,
                owner.id,
                data.getTimestamp("createdAt"),
                reviewerId = owner.id,
                updatedAt = data.getTimestamp("updatedAt"),
            )
        result<Unit> { repo.startTask(task, it) }
        val payload =
            "Online Firebase upload and original cross-account download check: $stamp".toByteArray()
        val fixture =
            File(context.cacheDir, "online-result-$stamp.txt").apply { writeBytes(payload) }
        val attachment =
            Attachment(
                Uri.fromFile(fixture).toString(),
                fixture.name,
                "text/plain",
                fixture.length(),
            )
        result<Unit> {
            repo.completeTask(
                task.copy(status = TaskStatus.IN_PROGRESS, updatedAt = document("tasks", taskId).getTimestamp("updatedAt")),
                member,
                "온라인 파일 제출 검증 완료",
                attachment,
                it,
            )
        }
        repo.signOut()
        assertEquals(owner.id, result<User> { repo.signIn(ownerEmail, password, it) }.id)
        val submitted = document("tasks", taskId)
        assertEquals("IN_REVIEW", submitted.getString("status"))
        result<Unit> { repo.reviewTask(task.copy(status = TaskStatus.IN_REVIEW,
            updatedAt = submitted.getTimestamp("updatedAt")), true, "결과 파일 확인 완료", it) }
        val completed = document("tasks", taskId)
        assertEquals("DONE", completed.getString("status"))
        val materialId = completed.getString("completionMaterialId")!!
        val file = document("materials", materialId)
        val material =
            Material(
                materialId,
                projectId,
                file.getString("title")!!,
                file.getString("fileName")!!,
                file.getString("storagePath")!!,
                file.getString("mimeType")!!,
                file.getLong("sizeBytes")!!,
                taskId,
                member.id,
            )
        val downloaded = File(context.cacheDir, "downloaded-online-$stamp.txt")
        result<File> { repo.download(material, downloaded, it) }
        assertArrayEquals(payload, downloaded.readBytes())
        repo.signOut()
        val denied = runCatching { document("tasks", taskId) }.exceptionOrNull()
        assertNotNull("Signed-out users cannot read online project tasks", denied)
        assertEquals(
            FirebaseFirestoreException.Code.PERMISSION_DENIED,
            (denied!!.cause as FirebaseFirestoreException).code,
        )
        result<User> { repo.signIn(ownerEmail, password, it) }
        fixture.delete()
        downloaded.delete()
        // Keep the small, clearly labelled verification project in the console for review.
        println(
            "ONLINE_CHECK_OK projectId=$projectId taskId=$taskId materialId=$materialId bytes=${payload.size}"
        )
    }
}
