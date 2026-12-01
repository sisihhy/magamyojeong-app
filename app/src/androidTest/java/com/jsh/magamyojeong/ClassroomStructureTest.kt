package com.jsh.magamyojeong

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.ui.*
import org.hamcrest.Matchers.allOf
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** 실제 Fragment 전환·돌아가기와 XML 폼 회전 복원 회귀 검사. 로컬 전용. */
@RunWith(AndroidJUnit4::class)
class ClassroomStructureTest {
    private fun <T> result(block: ((Result<T>) -> Unit) -> Unit): T {
        val latch = CountDownLatch(1)
        var output: Result<T>? = null
        block { output = it; latch.countDown() }
        assertTrue(latch.await(45, TimeUnit.SECONDS))
        return output!!.getOrThrow()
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
        val target = if (text == "업무") allOf(withId(R.id.header_title), withText(text))
            else allOf(withText(text), withEffectiveVisibility(Visibility.VISIBLE))
        val end = System.currentTimeMillis() + 30000
        var last: Throwable? = null
        while (System.currentTimeMillis() < end) {
            try {
                try { onView(target).check(matches(isDisplayed())); waitTransientMessage(); return } catch (_: Throwable) { }
                try { onView(target).perform(scrollTo()) } catch (_: Throwable) { }
                onView(target).check(matches(isDisplayed())); waitTransientMessage(); return
            }
            catch (e: Throwable) { last = e; Thread.sleep(150) }
        }
        throw AssertionError("Timed out: $text", last)
    }
    private fun destination(scenario: ActivityScenario<MainActivity>, id: Int, type: Class<*>) {
        scenario.onActivity {
            val host = it.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
            assertEquals(id, host.navController.currentDestination!!.id)
            assertTrue(type.isInstance(host.childFragmentManager.primaryNavigationFragment))
        }
    }
    @Test
    fun fragmentsRestoreFilterScrollAndFormAcrossNavigationAndRotation() {
        check(BuildConfig.USE_FIREBASE_EMULATORS)
        val backend = FirebaseBackend(ApplicationProvider.getApplicationContext<Context>())
        val repo = MidtermRepository(backend)
        repo.signOut()
        val stamp = System.currentTimeMillis()
        val owner = result<User> { repo.signUp("구조 검사 팀장", "structure-$stamp@example.com", "test-pass-123", it) }
        val project = result<String> { repo.createProject("화면 구조 검사 $stamp", "", null, owner, it) }
        repeat(10) { index ->
            result<String> { repo.createTask(project, owner,
                TaskDraft("구조 검사 업무 $index", "기존 상태 보존", LocalDate.now(KOREA_ZONE), owner.id, owner.name, false), it) }
        }
        var savedScroll = 0
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                assertNull(vm.user)
                vm.authEmail = "structure-$stamp@example.com"
                vm.authPassword = "test-pass-123"
                vm.submitAccount()
            }
            waitText("+ 프로젝트 추가")
            waitText("화면 구조 검사 $stamp")
            onView(withText("화면 구조 검사 $stamp")).perform(scrollTo(), click())
            waitText("공지사항")
            destination(scenario, R.id.homeFragment, HomeFragment::class.java)
            onView(allOf(withText("홈"), withEffectiveVisibility(Visibility.VISIBLE), isDescendantOfA(withId(R.id.nav))))
                .check(matches(isDisplayed()))
            onView(withContentDescription("업무 탭")).perform(click())
            waitText("업무")
            destination(scenario, R.id.workFragment, WorkFragment::class.java)
            // All ten rows must be measured, and the last row must be reachable through the outer scroll.
            scenario.onActivity {
                val host = it.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
                (host.childFragmentManager.primaryNavigationFragment!!.view as android.widget.ScrollView).apply { isSmoothScrollingEnabled=false; fullScroll(android.view.View.FOCUS_DOWN) }
            }
            onView(withText("구조 검사 업무 9")).perform(scrollTo(), click())
            waitText("업무 시작하기")
            onView(withId(R.id.task_detail_menu)).perform(click())
            onView(withText("업무 수정")).perform(click())
            onView(withHint("업무 제목 *")).check(matches(withText("구조 검사 업무 9")))
            onView(withHint("업무 제목 *")).perform(click(), replaceText("수정된 마지막 업무"), closeSoftKeyboard())
            onView(allOf(withId(android.R.id.button1), withEffectiveVisibility(Visibility.VISIBLE))).perform(click())
            waitText("업무")
            scenario.onActivity {
                val host = it.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
                (host.childFragmentManager.primaryNavigationFragment!!.view as android.widget.ScrollView).apply { isSmoothScrollingEnabled=false; fullScroll(android.view.View.FOCUS_DOWN) }
            }
            onView(withText("수정된 마지막 업무")).perform(scrollTo(), click())
            waitText("업무 시작하기")
            onView(withId(R.id.task_detail_menu)).perform(click())
            onView(withText("업무 삭제")).perform(click())
            onView(allOf(withText("삭제"), isDisplayed())).perform(click())
            waitText("업무")
            onView(withText("내 업무")).perform(scrollTo(), click())
            onView(withText("진행 전 9")).perform(click())
            scenario.onActivity {
                val host = it.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
                val scroll = host.childFragmentManager.primaryNavigationFragment!!.view as android.widget.ScrollView
                scroll.scrollTo(0, 100)
                savedScroll = scroll.scrollY
                assertTrue(savedScroll > 0)
            }
            onView(withText("구조 검사 업무 0")).perform(click())
            waitText("업무 시작하기")
            destination(scenario, R.id.task_detailFragment, TaskDetailFragment::class.java)
            onView(withContentDescription("뒤로가기")).perform(click())
            waitText("업무")
            destination(scenario, R.id.workFragment, WorkFragment::class.java)
            scenario.onActivity {
                val host = it.supportFragmentManager.findFragmentById(R.id.nav_host_fragment) as NavHostFragment
                assertEquals(savedScroll, (host.childFragmentManager.primaryNavigationFragment!!.view as android.widget.ScrollView).scrollY)
            }
            onView(withId(R.id.scope_mine)).check(matches(isChecked()))
            onView(withId(R.id.status_before)).check(matches(isChecked()))
            onView(withId(R.id.add_button)).perform(click())
            onView(withId(R.id.quick_task)).perform(click())
            onView(withHint("업무 제목 *")).perform(click(), replaceText("회전 후에도 유지되는 제목"), closeSoftKeyboard())
            onView(withText("완료 시 결과 파일 제출 필수")).perform(scrollTo(), click())
            scenario.recreate()
            onView(withHint("업무 제목 *")).check(matches(withText("회전 후에도 유지되는 제목")))
            onView(withText("완료 시 결과 파일 제출 필수")).check(matches(isChecked()))
            onView(allOf(withId(android.R.id.button2), withEffectiveVisibility(Visibility.VISIBLE))).perform(click())
            waitText("업무")
            onView(withContentDescription("자료실 탭")).perform(click())
            waitText("전체 자료")
            destination(scenario, R.id.materialsFragment, MaterialsFragment::class.java)
            onView(withContentDescription("자료 검색")).perform(click(), replaceText("유지할 검색어"), closeSoftKeyboard())
            onView(withText("이미지")).perform(click())
            onView(withContentDescription("일정 탭")).perform(click())
            waitText("우리 팀의 일정")
            destination(scenario, R.id.calendarFragment, CalendarFragment::class.java)
            onView(withContentDescription("자료실 탭")).perform(click())
            waitText("전체 자료")
            onView(withContentDescription("자료 검색")).check(matches(withText("유지할 검색어")))
            onView(withId(R.id.filter_image)).check(matches(isChecked()))
            onView(withContentDescription("홈 탭")).perform(click())
            onView(withContentDescription("뒤로가기")).perform(click())
            waitText("+ 프로젝트 추가")
            destination(scenario, R.id.overviewFragment, OverviewFragment::class.java)
            scenario.onActivity { ViewModelProvider(it)[AppViewModel::class.java].signOut() }
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            destination(scenario, R.id.accountFragment, AccountFragment::class.java)
        }
    }
}
