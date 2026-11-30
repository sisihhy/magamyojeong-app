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
import java.io.File
import java.time.LocalDateTime
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class RemainingFeaturesFlowTest {
    private fun <T> result(block: ((Result<T>) -> Unit) -> Unit): T {
        val latch=CountDownLatch(1);var value: Result<T>?=null
        block { value=it;latch.countDown() };assertTrue(latch.await(45,TimeUnit.SECONDS));return value!!.getOrThrow()
    }
    private fun waitFor(check: () -> Unit) {
        val end=System.currentTimeMillis()+30000;var last: Throwable?=null
        while(System.currentTimeMillis()<end) {
            try { check();return } catch(e: Throwable) { last=e;Thread.sleep(150) }
        }
        throw AssertionError("UI wait timed out",last)
    }
    private fun waitText(text: String) = waitFor {
        try { onView(allOf(withText(text),withEffectiveVisibility(Visibility.VISIBLE))).perform(scrollTo()) } catch(_: Throwable) {}
        onView(allOf(withText(text),withEffectiveVisibility(Visibility.VISIBLE))).check(matches(isDisplayed()))
    }
    private fun settle() {
        val end=System.currentTimeMillis()+6000
        while(System.currentTimeMillis()<end) {
            val showing=runCatching { onView(withId(com.google.android.material.R.id.snackbar_text)).check(matches(isDisplayed())) }.isSuccess
            if(!showing) return
            Thread.sleep(100)
        }
    }
    private fun save() { onView(allOf(withId(android.R.id.button1),withEffectiveVisibility(Visibility.VISIBLE))).perform(click()) }
    private fun capture(name: String) {
        val inst=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();inst.waitForIdleSync()
        val context=ApplicationProvider.getApplicationContext<Context>();val file=File(context.getExternalFilesDir("remaining"),"$name.png");file.parentFile?.mkdirs()
        inst.uiAutomation.takeScreenshot().let { bitmap -> file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle() }
        android.os.ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand("cp ${file.absolutePath} /sdcard/Download/magam-$name.png")).use { it.readBytes() }
    }
    @Test fun materialsAndNotificationScreensPersistAcrossRotation() {
        check(BuildConfig.USE_FIREBASE_EMULATORS)
        val backend=FirebaseBackend(ApplicationProvider.getApplicationContext<Context>())
        val repo=MidtermRepository(backend);repo.signOut();val stamp=System.currentTimeMillis()
        val owner=result<User> { repo.signUp("전체 기능 팀장","all-$stamp@example.com","test-pass-123",it) }
        val project=result<String> { repo.createProject("전체 기능 확인 $stamp","",null,owner,it) }
        result<String> { repo.createTask(project,owner,TaskDraft("알림 검사 업무","",LocalDate.now(KOREA_ZONE),owner.id,owner.name,false),it) }
        result<Unit> { repo.saveAnnouncement(project,"알림 검사 공지","공지 본문",emptyList(),null,it) }
        for (days in listOf(2L, 3L)) result<String> { repo.createTask(project,owner,TaskDraft("${days}일 뒤 업무","",LocalDate.now(KOREA_ZONE).plusDays(days),owner.id,owner.name,false),it) }
        val start=LocalDateTime.now(KOREA_ZONE).plusDays(1).withHour(10).withMinute(0).withSecond(0).withNano(0)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                assertNull(vm.user)
                vm.authEmail = "all-$stamp@example.com"
                vm.authPassword = "test-pass-123"
                vm.submitAccount()
            }
            waitText("전체 기능 확인 $stamp");onView(withText("전체 기능 확인 $stamp")).perform(scrollTo(),click())
            waitText("공지사항")
            waitText("곧 마감돼요 · 3일 이내")
            waitText("알림 검사 업무")
            waitText("2일 뒤 업무")
            waitText("3일 뒤 업무")
            capture("home-unified-deadlines")
            onView(withId(R.id.add_button)).perform(click())
            waitFor { onView(withId(R.id.quick_announcement)).check(matches(isDisplayed())) }
            onView(withId(R.id.quick_announcement)).perform(click())
            waitText("공지 작성·수정")
            onView(withId(R.id.form_back)).perform(click())
            onView(withContentDescription("자료실 탭")).perform(click());waitText("전체 자료")
            onView(withId(R.id.add_button)).perform(click())
            onView(withId(R.id.quick_material)).perform(click())
            onView(withId(R.id.title)).perform(replaceText("검토 참고 링크"),closeSoftKeyboard())
            // Use the actual source dropdown.
            onView(withId(R.id.material_source)).perform(scrollTo(),click())
            onView(withText("링크")).perform(click())
            onView(withId(R.id.link_url)).perform(scrollTo(),replaceText("https://example.com/reference"),closeSoftKeyboard())
            scenario.recreate()
            onView(withId(R.id.link_url)).perform(scrollTo()).check(matches(withText("https://example.com/reference")))
            save();waitText("검토 참고 링크");settle()
            onView(withId(R.id.filter_mine)).perform(click())
            onView(withId(R.id.filter_link)).perform(click())
            scenario.recreate()
            onView(withId(R.id.filter_mine)).check(matches(isChecked()))
            onView(withId(R.id.filter_link)).check(matches(isChecked()))
            onView(withId(R.id.header_title)).check(matches(withText("자료실")))
            onView(withId(R.id.filter_document)).perform(click())
            waitText("자료가 없습니다")
            onView(withId(R.id.filter_link)).perform(click())
            waitText("검토 참고 링크")
            onView(withText("검토 참고 링크")).perform(scrollTo(),click())
            waitText("링크 열기");capture("06-link-detail")
            onView(withId(R.id.edit_material)).perform(scrollTo(),click())
            onView(withId(R.id.title)).perform(replaceText("수정한 참고 링크"),closeSoftKeyboard())
            save();waitText("수정한 참고 링크");settle()
            scenario.onActivity { it.planner.notifications() }
            waitText("모두 읽음")
            onView(withText("공지사항")).perform(click())
            waitText("알림 검사 공지")
            onView(withText("알림 검사 공지")).perform(scrollTo(),click())
            waitFor { onView(withText(org.hamcrest.Matchers.containsString("공지 본문"))).check(matches(isDisplayed())) }
            onView(withText("닫기")).perform(click())
            onView(withText("업무 알림")).perform(click())
            onView(withText("알림 검사 업무")).perform(scrollTo(),click())
            waitText("업무 시작하기")
            androidx.test.espresso.Espresso.pressBack()
            scenario.recreate()
            waitFor { scenario.onActivity { assertEquals(2,ViewModelProvider(it)[AppViewModel::class.java].inboxFilter) } }
            onView(withText("모두 읽음")).perform(click())
            waitFor { scenario.onActivity { assertEquals(0,ViewModelProvider(it)[AppViewModel::class.java].unreadCount) } }
            val stored=Tasks.await(backend.db.collection("materials").whereEqualTo("projectId",project).get(Source.SERVER),20,TimeUnit.SECONDS)
            assertEquals("수정한 참고 링크",stored.documents.single().getString("title"))
            settle()
            androidx.test.espresso.Espresso.pressBack()
            onView(withContentDescription("자료실 탭")).perform(click());waitText("수정한 참고 링크")
            onView(withText("수정한 참고 링크")).perform(scrollTo(),click())
            waitText("링크 열기")
            onView(withId(R.id.delete_material)).perform(scrollTo(),click());onView(withText("삭제")).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click())
            waitText("자료가 없습니다")
            assertTrue(Tasks.await(backend.db.collection("materials").whereEqualTo("projectId",project).get(Source.SERVER),20,TimeUnit.SECONDS).isEmpty)
        }
    }
}
