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
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.ui.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ProjectLifecycleFlowTest {
    private fun <T> result(block: ((Result<T>) -> Unit) -> Unit): T {
        val latch = CountDownLatch(1); var result: Result<T>? = null
        block { result = it; latch.countDown() }
        assertTrue(latch.await(30, TimeUnit.SECONDS)); return result!!.getOrThrow()
    }
    private fun waitFor(check: () -> Unit) {
        val end = System.currentTimeMillis() + 25000; var last: Throwable? = null
        while (System.currentTimeMillis() < end) {
            try { check(); return } catch (e: Throwable) { last = e; Thread.sleep(200) }
        }
        throw AssertionError("화면 확인 시간 초과", last)
    }
    private fun capture(name: String) {
        val instrumentation = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = java.io.File(context.getExternalFilesDir("design"), "$name.png")
        file.parentFile?.mkdirs()
        instrumentation.uiAutomation.takeScreenshot().let { bitmap ->
            file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
    }
    @Test fun homeProjectEditArchiveRestoreDeleteAndFloatingAction() {
        check(BuildConfig.USE_FIREBASE_EMULATORS)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = MidtermRepository(FirebaseBackend(context)); repo.signOut()
        val stamp = System.currentTimeMillis(); val email = "lifecycle-$stamp@example.com"
        val owner = result<User> { repo.signUp("홈 검증", email, "test-pass-123", it) }
        val title = "홈 검증 $stamp"
        val pid = result<String> { repo.createProject(title, "", null, owner, it) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                ViewModelProvider(activity)[AppViewModel::class.java].apply {
                    authEmail = email; authPassword = "test-pass-123"; submitAccount()
                }
            }
            waitFor { onView(withText(title)).check(matches(isDisplayed())) }
            onView(withId(R.id.create_project)).check(matches(isCompletelyDisplayed()))
            onView(withId(R.id.create_project)).perform(click())
            onView(withId(R.id.quick_project)).check(matches(isDisplayed()))
            onView(withId(R.id.quick_join)).check(matches(isDisplayed()))
            capture("project-registration-menu")
            onView(withId(R.id.quick_join)).perform(click())
            waitFor { onView(withId(R.id.form_page_title)).check(matches(withText("초대코드로 참여"))) }
            onView(withId(R.id.form_back)).perform(click())
            onView(withId(R.id.create_project)).perform(click())
            onView(withId(R.id.quick_project)).perform(click())
            waitFor { onView(withId(R.id.form_page_title)).check(matches(withText("프로젝트 만들기"))) }
            onView(withId(R.id.form_back)).perform(click())
            onView(withId(R.id.create_project)).perform(click())
            onView(withId(R.id.quick_close)).perform(click())
            onView(withId(R.id.create_project)).check(matches(isCompletelyDisplayed()))
            onView(withId(R.id.active_projects)).check(matches(isSelected()))
            capture("project-home-segments")
            onView(withText(title)).perform(longClick())
            onView(withText("닫기")).check(matches(isDisplayed()))
            capture("project-management-sheet")
            onView(withText("닫기")).perform(click())
            onView(withText(title)).perform(click())
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                assertEquals(Page.PROJECT, vm.page)
                vm.back()
            }
            waitFor { onView(withId(R.id.project_tabs)).check(matches(isDisplayed())) }
            onView(withText(title)).perform(longClick())
            onView(withText("프로젝트 수정")).perform(click())
            waitFor { onView(withId(R.id.form_page_title)).check(matches(withText("프로젝트 수정"))) }
            scenario.onActivity { activity ->
                ViewModelProvider(activity)[AppViewModel::class.java].apply {
                    fields["name"] = "$title 수정"; saveForm()
                }
            }
            waitFor { onView(withText("$title 수정")).check(matches(isDisplayed())) }
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                vm.changeProjectStatus(vm.projects.getValue(pid), "COMPLETED")
            }
            waitFor { onView(withText("완료 · 보관됨")).check(matches(isDisplayed())) }
            onView(withId(R.id.active_projects)).perform(click())
            waitFor { onView(withText("진행 중인 프로젝트가 없어요")).check(matches(isDisplayed())) }
            onView(withId(R.id.completed_projects)).perform(click())
            waitFor { onView(withText("$title 수정")).check(matches(isDisplayed())) }
            onView(withText("$title 수정")).perform(longClick())
            onView(withText("다시 진행하기")).perform(click())
            onView(withText("확인")).perform(click())
            waitFor { onView(withText("진행 중")).check(matches(isDisplayed())) }
            onView(withText("$title 수정")).perform(longClick())
            onView(withText("프로젝트 삭제")).perform(click())
            onView(withText("삭제")).perform(click())
            waitFor { onView(withText("진행 중인 프로젝트가 없어요")).check(matches(isDisplayed())) }
            onView(withId(R.id.create_project)).check(matches(isCompletelyDisplayed()))
        }
    }
}
