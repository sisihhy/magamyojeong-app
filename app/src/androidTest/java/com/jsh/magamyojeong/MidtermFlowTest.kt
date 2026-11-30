package com.jsh.magamyojeong

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.hamcrest.Matchers.allOf
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Real UI + real local Firebase services; only the external document picker/viewer are stubbed. */
@RunWith(AndroidJUnit4::class)
@org.junit.Ignore("Historical immediate-DONE demo. Replaced by CollaborationFlowTest and file-upload emulator checks.")
class MidtermFlowTest {
    @org.junit.Before
    fun requireLocalServices() {
        check(BuildConfig.USE_FIREBASE_EMULATORS) {
            "Run UI tests with -PfirebaseEnvironment=emulator. Online data must not be used for fixtures."
        }
    }

    private fun waitFor(text: String, timeout: Long = 60_000) {
        val end = System.currentTimeMillis() + timeout
        var last: Throwable? = null
        while (System.currentTimeMillis() < end) {
            try {
                onView(withText(text)).check(matches(isDisplayed()))
                return
            } catch (error: Throwable) {
                last = error
                Thread.sleep(150)
            }
        }
        throw AssertionError("Timed out waiting for: $text", last)
    }

    private fun hasNameInput(): Boolean =
        try {
            onView(withContentDescription("사용자 이름")).check(matches(isDisplayed()))
            true
        } catch (_: Throwable) {
            false
        }

    private fun capture(name: String) {
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Thread.sleep(3300)
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val file = File(context.getExternalFilesDir("design"), "$name.png")
        file.parentFile?.mkdirs()
        val screenshot =
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .uiAutomation
                .takeScreenshot()
        file.outputStream().use {
            screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        screenshot.recycle()
    }

    @Test
    fun projectTaskAndActualResultUpload() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val stamp = System.currentTimeMillis()
        val project = "스마트앱 프로젝트"
        val task = "화면 설계서 수정"
        val fileName = "native-result-$stamp.txt"
        val payload = "Native upload and original download: $stamp"
        val fixture = File(File(context.cacheDir, "results/fixtures").apply { mkdirs() }, fileName)
        fixture.writeText(payload)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", fixture)
        Intents.init()
        try {
            intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
                .respondWith(
                    Instrumentation.ActivityResult(
                        Activity.RESULT_OK,
                        Intent().setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    )
                )
            intending(hasAction(Intent.ACTION_VIEW))
                .respondWith(Instrumentation.ActivityResult(Activity.RESULT_OK, null))
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                // A fresh dedicated test device registers a real email/password account.
                val ready =
                    runCatching { onView(withText("+ 프로젝트 추가")).check(matches(isDisplayed())) }
                        .isSuccess
                if (!ready) {
                    onView(withContentDescription("회원가입 화면으로")).perform(scrollTo(), click())
                    onView(withContentDescription("이름"))
                        .perform(replaceText("UI 팀장"), closeSoftKeyboard())
                    onView(withContentDescription("이메일"))
                        .perform(replaceText("ui-$stamp@example.com"), closeSoftKeyboard())
                    onView(withContentDescription("비밀번호"))
                        .perform(replaceText("test-pass-123"), closeSoftKeyboard())
                    onView(withContentDescription("비밀번호 확인"))
                        .perform(replaceText("test-pass-123"), closeSoftKeyboard())
                    capture("00-signup")
                    onView(withContentDescription("회원가입 제출")).perform(scrollTo(), click())
                }
                waitFor("+ 프로젝트 추가")
                capture("01-overview")
                onView(withText("+ 프로젝트 추가")).perform(scrollTo(), click())
                onView(withHint("프로젝트 이름 *")).perform(replaceText(project), closeSoftKeyboard())
                onView(allOf(withId(android.R.id.button1), isDisplayed())).perform(click())
                waitFor("공지사항")
                onView(withContentDescription("업무 탭")).perform(click())
                waitFor("+ 업무 등록")
                onView(withText("+ 업무 등록")).perform(click())
                capture("03-task-form")
                onView(withHint("업무 제목 *")).perform(replaceText(task), closeSoftKeyboard())
                onView(withText("마감일 선택 *")).perform(scrollTo(), click())
                onView(allOf(withId(android.R.id.button1), isDisplayed())).perform(click())
                onView(withText("완료 시 결과 파일 제출 필수")).perform(scrollTo(), click())
                onView(allOf(withId(android.R.id.button1), isDisplayed())).perform(click())
                waitFor(task)
                capture("04-work")
                onView(withText("완료 0")).perform(click())
                waitFor("표시할 업무가 없습니다")
                onView(withText("전체 1")).perform(click())
                waitFor(task)
                onView(withContentDescription("홈 탭")).perform(click())
                waitFor("오늘 마감 업무")
                capture("02-project-home")
                onView(withContentDescription("빠른 등록")).perform(click())
                capture("12-quick-menu")
                onView(withContentDescription("등록 메뉴 닫기")).perform(click())
                onView(withContentDescription("캘린더 탭")).perform(click())
                waitFor("우리 팀의 일정")
                capture("05-calendar")
                onView(withContentDescription("다음 달")).perform(click())
                onView(withContentDescription("오늘로 이동")).perform(click())
                onView(withContentDescription("업무 탭")).perform(click())
                waitFor(task)
                onView(withText(task)).perform(click())
                waitFor("업무 시작하기")
                capture("06-task-detail")
                onView(withText("업무 시작하기")).perform(scrollTo(), click())
                waitFor("완료 내용 작성")
                onView(withText("완료 내용 작성")).perform(scrollTo(), click())
                onView(withHint("완료 내용 * (500자 이내)"))
                    .perform(replaceText("요청 내용을 반영하고 원본 파일을 제출했습니다."), closeSoftKeyboard())
                onView(allOf(withId(android.R.id.button1), isDisplayed())).perform(click())
                waitFor("이 업무는 결과 파일이 필수예요.")
                onView(withText("결과 파일 선택")).perform(scrollTo(), click())
                waitFor("$fileName · ${String.format("%.1f", fixture.length()/1024.0)} KB")
                onView(allOf(withId(android.R.id.button1), isDisplayed())).perform(click())
                waitFor("완료 결과")
                capture("07-completed-task")
                onView(withText(fileName)).perform(scrollTo(), click())
                waitFor("다운로드")
                capture("08-material-detail")
                onView(withContentDescription("결과 파일 다운로드 · 열기")).perform(click())
                val end = System.currentTimeMillis() + 20_000
                var downloaded: File? = null
                while (System.currentTimeMillis() < end) {
                    downloaded =
                        File(context.cacheDir, "results").walkTopDown().firstOrNull { f ->
                            f.isFile &&
                                f.name == fileName &&
                                f.parentFile?.name != "fixtures" &&
                                f.length() == fixture.length()
                        }
                    if (downloaded != null) break
                    Thread.sleep(200)
                }
                assertTrue(
                    "Downloaded native result must match original bytes",
                    downloaded?.readText() == payload,
                )
                intended(hasAction(Intent.ACTION_VIEW))
                onView(withContentDescription("자료실 탭")).perform(click())
                waitFor("자료실")
                capture("09-materials")
                onView(withText("이미지")).perform(click())
                waitFor("자료가 없습니다")
                onView(withText("문서")).perform(click())
                waitFor(fileName)
                onView(withContentDescription("자료 검색"))
                    .perform(replaceText("없는 파일"), closeSoftKeyboard())
                waitFor("자료가 없습니다")
                onView(withContentDescription("자료 검색"))
                    .perform(replaceText(""), closeSoftKeyboard())
                waitFor(fileName)
                onView(withContentDescription("팀 탭")).perform(click())
                waitFor("프로젝트 초대코드")
                capture("10-team")
                onView(withContentDescription("뒤로가기")).perform(click())
                waitFor("+ 프로젝트 추가")
                capture("11-overview-with-project")
            }
        } finally {
            Intents.release()
            fixture.delete()
        }
    }
}
