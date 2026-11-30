package com.jsh.magamyojeong

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.Source
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.ui.*
import org.hamcrest.Matchers.allOf
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.io.File

/** Native screens + real local Firebase. No production fixtures. */
@RunWith(AndroidJUnit4::class)
class CollaborationFlowTest {
    private fun <T> result(block: ((Result<T>) -> Unit) -> Unit): T {
        val latch = CountDownLatch(1)
        var value: Result<T>? = null
        block { value = it; latch.countDown() }
        assertTrue(latch.await(45, TimeUnit.SECONDS))
        return value!!.getOrThrow()
    }
    private fun waitTransientMessage() {
        val end = System.currentTimeMillis() + 6000
        while (System.currentTimeMillis() < end) {
            val showing = runCatching {
                onView(withId(com.google.android.material.R.id.snackbar_text)).check(matches(isDisplayed()))
            }.isSuccess
            if (!showing) return
            Thread.sleep(100)
        }
    }
    private fun waitText(text: String) {
        val end = System.currentTimeMillis() + 30000
        var last: Throwable? = null
        while (System.currentTimeMillis() < end) {
            try {
                try { onView(allOf(withText(text),withEffectiveVisibility(Visibility.VISIBLE))).perform(scrollTo()) } catch (_: Throwable) { }
                onView(allOf(withText(text),withEffectiveVisibility(Visibility.VISIBLE))).check(matches(isDisplayed())); waitTransientMessage(); return
            } catch (e: Throwable) { last = e; Thread.sleep(150) }
        }
        throw AssertionError("Timed out: $text", last)
    }
    private fun capture(name: String) {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.getExternalFilesDir("collaboration"), "$name.png")
        file.parentFile?.mkdirs()
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        // Copy development captures outside the app sandbox before Gradle uninstalls fixtures.
        val descriptor = instrumentation.uiAutomation.executeShellCommand("cp ${file.absolutePath} /sdcard/Download/magam-$name.png")
        android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { it.readBytes() }
    }
    @Test
    fun jointAssignmentReviewChangesPrivateNoticeAndTeamProgress() {
        check(BuildConfig.USE_FIREBASE_EMULATORS)
        val backend = FirebaseBackend(ApplicationProvider.getApplicationContext<Context>())
        val repo = MidtermRepository(backend)
        repo.signOut()
        val stamp = System.currentTimeMillis()
        val password = "test-pass-123"
        val ownerEmail = "review-owner-$stamp@example.com"
        val memberEmail = "review-member-$stamp@example.com"
        val owner = result<User> { repo.signUp("김팀장", ownerEmail, password, it) }
        val pid = result<String> { repo.createProject("협업 기능 확인 $stamp", "", null, owner, it) }
        fun doc(collection: String, id: String) = Tasks.await(backend.db.collection(collection).document(id).get(Source.SERVER), 20, TimeUnit.SECONDS)
        val code = doc("projects", pid).getString("inviteCode")!!
        repo.signOut()
        val member = result<User> { repo.signUp("박개발", memberEmail, password, it) }
        result<String> { repo.joinProject(code, member, it) }
        repo.signOut()
        val second = result<User> { repo.signUp("이디자인", "review-second-$stamp@example.com", password, it) }
        result<String> { repo.joinProject(code, second, it) }
        repo.signOut(); result<User> { repo.signIn(ownerEmail, password, it) }
        val tid = result<String> { repo.createTask(pid, owner,
            TaskDraft("공동 결과물 검토", "개발과 디자인을 함께 확인해 주세요.", LocalDate.now(KOREA_ZONE),
                member.id, "박개발, 이디자인", false, listOf(member.id, second.id), TaskPriority.HIGH,
                owner.id, "화면 구현과 디자인 확인 완료"), it) }
        fun task(): WorkTask {
            val d = doc("tasks", tid)
            return WorkTask(tid, pid, d.getString("title")!!, d.getString("description").orEmpty(), member.id,
                "박개발, 이디자인", d.getTimestamp("dueDate")!!, TaskStatus.valueOf(d.getString("status")!!),
                false, owner.id, d.getTimestamp("createdAt"), completionNote = d.getString("completionNote").orEmpty(),
                completedBy = d.getString("completedBy").orEmpty(), assigneeIds = listOf(member.id, second.id),
                priority = TaskPriority.HIGH, reviewerId = owner.id, updatedAt = d.getTimestamp("updatedAt"))
        }
        repo.signOut(); result<User> { repo.signIn(memberEmail, password, it) }
        result<Unit> { repo.startTask(task(), it) }
        result<Unit> { repo.saveProgress(task(), "API 연결 완료 · 디자인 확인 중", it) }
        result<Unit> { repo.completeTask(task(), member, "공동 작업을 마치고 결과 검토를 요청합니다.", null, it) }
        repo.signOut(); result<User> { repo.signIn(ownerEmail, password, it) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                assertNull(vm.user)
                vm.authEmail = ownerEmail
                vm.authPassword = "test-pass-123"
                vm.submitAccount()
            }
            waitText("협업 기능 확인 $stamp")
            onView(withText("협업 기능 확인 $stamp")).perform(scrollTo(), click())
            onView(withContentDescription("팀 탭")).perform(click())
            waitText("박개발")
            waitText("이디자인")
            capture("01-team-progress")
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                vm.taskId = tid; vm.editTask() // review requests are locked
                assertNull(vm.form)
                vm.openForm(Form.TASK)
            }
            waitText("업무 등록")
            onView(withId(R.id.select_assignees)).perform(scrollTo(), click())
            onView(withId(R.id.member_search)).perform(replaceText("박"), closeSoftKeyboard())
            onView(withText("박개발")).perform(click())
            onView(withId(R.id.member_search)).perform(replaceText(""), closeSoftKeyboard())
            onView(withText("이디자인")).perform(click())
            onView(withId(R.id.apply_assignees)).perform(click())
            onView(withId(R.id.priority_high)).perform(scrollTo(), click())
            onView(withId(R.id.advanced_toggle)).perform(scrollTo(), click())
            onView(withId(R.id.reviewer)).perform(scrollTo()).check(matches(isDisplayed()))
            scenario.recreate()
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                assertTrue(vm.fields["assigneeIds"].orEmpty().contains(member.id))
                assertTrue(vm.fields["assigneeIds"].orEmpty().contains(second.id))
                assertEquals("HIGH", vm.fields["priority"])
                assertEquals("true", vm.fields["advancedExpanded"])
            }
            onView(withId(R.id.select_assignees)).perform(scrollTo())
            capture("02-task-options")
            onView(allOf(withId(android.R.id.button2), withEffectiveVisibility(Visibility.VISIBLE))).perform(click())
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                vm.openTask(vm.currentTasks.first { task -> task.id == tid })
            }
            waitText("공동 결과물 검토")
            waitText("보완 요청")
            capture("03-review-request")
            onView(withId(R.id.request_changes)).perform(scrollTo(), click())
            onView(allOf(withId(R.id.completion_note),isDescendantOfA(withId(R.id.form_page)))).perform(replaceText("접근성 검사를 추가해 주세요"), closeSoftKeyboard())
            onView(allOf(withId(android.R.id.button1), withEffectiveVisibility(Visibility.VISIBLE))).perform(click())
            waitText("업무 수정")
            assertEquals("IN_PROGRESS", doc("tasks", tid).getString("status"))
            // Targeted reminder is prefilled and requires an explicit save.
            onView(withId(R.id.remind_task)).perform(scrollTo(), click())
            onView(withId(R.id.selected_audience)).perform(scrollTo()).check(matches(isChecked()))
            onView(allOf(withId(android.R.id.button1), withEffectiveVisibility(Visibility.VISIBLE))).perform(click())
            waitText("업무 수정")
            scenario.onActivity { it.showAnnouncements() }
            waitText("[선택 대상] 업무 확인 요청: 공동 결과물 검토")
            capture("04-private-announcement")
            onView(withText("닫기")).perform(click())
        }
        repo.signOut(); result<User> { repo.signIn(memberEmail, password, it) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                vm.authEmail = memberEmail; vm.authPassword = password; vm.submitAccount()
            }
            waitText("협업 기능 확인 $stamp")
            onView(withText("협업 기능 확인 $stamp")).perform(scrollTo(), click())
            waitText("나에게 온 공지")
            onView(withId(R.id.add_button)).perform(click())
            onView(withId(R.id.quick_announcement)).check(matches(withEffectiveVisibility(Visibility.GONE)))
            onView(withId(R.id.quick_close)).perform(click())
        }
        result<Unit> { repo.completeTask(task(), member, "접근성 검사도 완료했습니다.", null, it) }
        repo.signOut(); result<User> { repo.signIn(ownerEmail, password, it) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                assertNull(vm.user)
                vm.authEmail = ownerEmail
                vm.authPassword = "test-pass-123"
                vm.submitAccount()
            }
            waitText("협업 기능 확인 $stamp")
            onView(withText("협업 기능 확인 $stamp")).perform(scrollTo(), click())
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                vm.openTask(vm.currentTasks.first { task -> task.id == tid })
            }
            waitText("완료 승인")
            onView(withId(R.id.approve_task)).perform(scrollTo(), click())
            onView(allOf(withId(android.R.id.button1), withEffectiveVisibility(Visibility.VISIBLE))).perform(click())
            waitText("결과 수정 · 업무 다시 열기")
            assertEquals("DONE", doc("tasks", tid).getString("status"))
            capture("05-approved")
        }
    }
}
