package com.jsh.magamyojeong

import android.content.Context
import android.view.View
import android.widget.TextView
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
import org.hamcrest.Matchers.allOf
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class DesignRevisionTest {
    private fun <T> result(block: ((Result<T>) -> Unit) -> Unit): T {
        val latch=CountDownLatch(1);var value: Result<T>?=null
        block { value=it;latch.countDown() };assertTrue(latch.await(45,TimeUnit.SECONDS));return value!!.getOrThrow()
    }
    private fun waitFor(check: () -> Unit) {
        val end=System.currentTimeMillis()+30000;var last: Throwable?=null
        while(System.currentTimeMillis()<end) { try { check();return } catch(e: Throwable) { last=e;Thread.sleep(150) } }
        throw AssertionError("UI timeout",last)
    }
    private fun capture(name: String) {
        val inst=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation();inst.waitForIdleSync()
        val context=ApplicationProvider.getApplicationContext<Context>();val file=File(context.getExternalFilesDir("design"),"$name.png");file.parentFile?.mkdirs()
        inst.uiAutomation.takeScreenshot().let { bitmap -> file.outputStream().use { bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it) };bitmap.recycle() }
        android.os.ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand("cp ${file.absolutePath} /sdcard/Download/magam-$name.png")).use { it.readBytes() }
    }
    @Test fun projectHeaderCompactNavigationFullPagesAndTimeChips() {
        check(BuildConfig.USE_FIREBASE_EMULATORS)
        val backend=FirebaseBackend(ApplicationProvider.getApplicationContext<Context>())
        val repo=MidtermRepository(backend);repo.signOut();val stamp=System.currentTimeMillis()
        val owner=result<User> { repo.signUp("디자인 팀장","design-$stamp@example.com","test-pass-123",it) }
        val title="디자인 검증 $stamp"
        val project=result<String> { repo.createProject(title,"",null,owner,it) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val vm = ViewModelProvider(activity)[AppViewModel::class.java]
                assertNull(vm.user)
                vm.authEmail = "design-$stamp@example.com"
                vm.authPassword = "test-pass-123"
                vm.submitAccount()
            }
            waitFor { onView(withText(title)).check(matches(isDisplayed())) }
            onView(withText(title)).perform(scrollTo(),click())
            waitFor { onView(withId(R.id.header_title)).check(matches(withText(title))) }
            onView(withId(R.id.back)).check(matches(isDisplayed()))
            onView(withContentDescription("업무 탭")).perform(click())
            waitFor { onView(withId(R.id.header_title)).check(matches(withText("업무"))) }
            onView(withId(R.id.back)).check(matches(withEffectiveVisibility(Visibility.GONE)))
            scenario.onActivity { activity ->
                val density=activity.resources.displayMetrics.density
                assertEquals(48f,activity.findViewById<View>(R.id.header).height/density,.5f)
                assertEquals(52f,activity.findViewById<View>(R.id.nav_card).height/density,.5f)
                assertEquals(320f,activity.findViewById<View>(R.id.nav_card).width/density,.5f)
            }
            onView(withId(R.id.add_button)).perform(click())
            onView(withId(R.id.quick_task)).perform(click())
            waitFor { onView(withId(R.id.form_page)).check(matches(isDisplayed())) }
            onView(withId(R.id.nav_card)).check(matches(withEffectiveVisibility(Visibility.GONE)))
            onView(withId(R.id.title)).perform(replaceText("화면 반영 업무"),closeSoftKeyboard())
            onView(withId(R.id.date)).perform(scrollTo(),click())
            onView(withId(android.R.id.button1)).inRoot(androidx.test.espresso.matcher.RootMatchers.isDialog()).perform(click())
            scenario.recreate()
            onView(withId(R.id.title)).check(matches(withText("화면 반영 업무")))
            capture("design-task-form")
            onView(allOf(withId(android.R.id.button1),withEffectiveVisibility(Visibility.VISIBLE))).perform(click())
            // The save button may be below the viewport, so use effective visibility.
            waitFor { scenario.onActivity { assertEquals(1,ViewModelProvider(it)[AppViewModel::class.java].currentTasks.size) } }
            waitFor { onView(withId(R.id.form_page)).check(matches(withEffectiveVisibility(Visibility.GONE))) }
            capture("design-work")
            onView(withId(R.id.search)).perform(replaceText("없는 업무"),closeSoftKeyboard())
            waitFor { onView(withText("표시할 업무가 없습니다")).check(matches(isDisplayed())) }
            onView(withId(R.id.search)).perform(replaceText(""),closeSoftKeyboard())
            // All registration types use the same full-page surface.
            for(kind in listOf(Form.MATERIAL,Form.EVENT,Form.POLL)) {
                scenario.onActivity { ViewModelProvider(it)[AppViewModel::class.java].openForm(kind) }
                waitFor { onView(withId(R.id.form_page)).check(matches(isDisplayed())) }
                if(kind==Form.EVENT) {
                    scenario.onActivity { activity ->
                        val vm=ViewModelProvider(activity)[AppViewModel::class.java]
                        val group=activity.findViewById<View>(R.id.form_page).findViewWithTag<android.widget.LinearLayout>("time-chips-startAt")
                        val chips=(group.getChildAt(1) as android.widget.HorizontalScrollView).getChildAt(0) as com.google.android.material.chip.ChipGroup
                        val chip=(0 until chips.childCount).map { chips.getChildAt(it) as com.google.android.material.chip.Chip }.first { it.text=="14:30" }
                        chip.performClick();assertTrue(vm.fields["startAt"]!!.endsWith("14:30"))
                    }
                    capture("design-time-chips")
                    scenario.recreate()
                    scenario.onActivity { assertTrue(ViewModelProvider(it)[AppViewModel::class.java].fields["startAt"]!!.endsWith("14:30")) }
                }
                onView(withId(R.id.form_back)).perform(click())
                waitFor { onView(withId(R.id.form_page)).check(matches(withEffectiveVisibility(Visibility.GONE))) }
            }
            onView(withContentDescription("홈 탭")).perform(click())
            onView(withId(R.id.back)).perform(click())
            waitFor { scenario.onActivity { assertEquals(Page.OVERVIEW,ViewModelProvider(it)[AppViewModel::class.java].page) } }
        }
    }
}
