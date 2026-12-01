package com.jsh.magamyojeong

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.tasks.Tasks
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.ui.*
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.hamcrest.Matchers.allOf
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountFlowTest {
    @org.junit.Before
    fun requireLocalServices() {
        check(BuildConfig.USE_FIREBASE_EMULATORS) {
            "Run UI tests with -PfirebaseEnvironment=emulator. Online data must not be used for fixtures."
        }
    }

    private fun waitText(text: String) {
        val end = System.currentTimeMillis() + 45000
        var last: Throwable? = null
        while (System.currentTimeMillis() < end) {
            try {
                onView(withText(text)).check(matches(isDisplayed()))
                return
            } catch (e: Throwable) {
                last = e
                Thread.sleep(150)
            }
        }
        throw AssertionError("Timed out: $text", last)
    }

    private fun input(label: String, value: String) {
        onView(withContentDescription(label))
            .perform(scrollTo(), replaceText(value), closeSoftKeyboard())
    }

    private fun snapshot(name: String) {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        Thread.sleep(500)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File(context.getExternalFilesDir("accounts"), "$name.png")
        file.parentFile?.mkdirs()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun signup(email: String, name: String) {
        onView(withContentDescription("회원가입 화면으로")).perform(scrollTo(), click())
        snapshot("02-signup")
        input("이름", name)
        input("이메일", email)
        input("비밀번호", "test-pass-123")
        input("비밀번호 확인", "test-pass-123")
        onView(withContentDescription("회원가입 제출")).perform(scrollTo(), click())
        waitText("다시 만나 반가워요,\n로그인해 주세요")
        onView(withContentDescription("이메일")).check(matches(withText(email)))
        login(email)
        waitText("+ 프로젝트 추가")
    }

    private fun login(email: String, password: String = "test-pass-123") {
        input("이메일", email)
        input("비밀번호", password)
        onView(withContentDescription("로그인 제출")).perform(scrollTo(), click())
    }

    private fun logout() {
        onView(withContentDescription("내 계정")).perform(click())
        onView(withText("로그아웃")).perform(click())
        onView(withContentDescription("로그인 제출")).check(matches(isDisplayed()))
    }

    @Test
    fun savedFirebaseLoginCannotBypassFreshLaunchButRotationKeepsExplicitLogin() {
        val backend = FirebaseBackend(ApplicationProvider.getApplicationContext<Context>())
        val repo = MidtermRepository(backend)
        repo.signOut()
        val email = "startup-${System.currentTimeMillis()}@example.com"
        result<User> { repo.signUp("시작 로그인 확인", email, "test-pass-123", it) }
        assertNotNull(backend.auth.currentUser)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            assertNull(backend.auth.currentUser)
            login(email)
            waitText("+ 프로젝트 추가")
            scenario.recreate()
            waitText("+ 프로젝트 추가")
            scenario.onActivity { assertNotNull(ViewModelProvider(it)[AppViewModel::class.java].user) }
        }
        assertNotNull(backend.auth.currentUser)
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            assertNull(backend.auth.currentUser)
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                assertNull(vm.user)
                assertTrue(vm.projects.isEmpty())
            }
        }
    }

    @Test
    fun signupRequiresExplicitLoginEvenAfterRecreationAndRelaunch() {
        val backend = FirebaseBackend(ApplicationProvider.getApplicationContext<Context>())
        backend.auth.signOut()
        val email = "signup-login-${System.currentTimeMillis()}@example.com"
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            onView(withContentDescription("회원가입 화면으로")).perform(scrollTo(), click())
            input("이름", "가입 확인")
            input("이메일", email)
            input("비밀번호", "test-pass-123")
            input("비밀번호 확인", "test-pass-123")
            onView(withContentDescription("회원가입 제출")).perform(scrollTo(), click())
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                assertNull(vm.user)
                assertNull(backend.auth.currentUser)
                assertTrue(vm.projects.isEmpty())
                assertEquals(AuthMode.LOGIN, vm.authMode)
                assertEquals(email, vm.authEmail)
                assertEquals("", vm.authPassword)
                assertEquals("", vm.authConfirm)
            }
            scenario.recreate()
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            onView(withContentDescription("이메일")).check(matches(withText(email)))
            onView(withContentDescription("비밀번호")).check(matches(withText("")))
        }
        ActivityScenario.launch(MainActivity::class.java).use {
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            assertNull(backend.auth.currentUser)
            login(email)
            waitText("+ 프로젝트 추가")
            logout()
        }
    }

    @Test
    fun twoAccountsKeepOwnProjectsAndRolesAcrossLogoutAndRelaunch() {
        val stamp = System.currentTimeMillis()
        val a = "leader-$stamp@example.com"
        val b = "member-$stamp@example.com"
        val project = "계정 분리 프로젝트 $stamp"
        var ownerId = ""
        var invite = ""
        var projectId = ""
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            snapshot("01-login")
            signup(a, "팀장 민지")
            onView(withText("+ 프로젝트 추가")).perform(scrollTo(), click())
            onView(withHint("프로젝트 이름 *")).perform(replaceText(project), closeSoftKeyboard())
            onView(allOf(withId(android.R.id.button1), isDisplayed())).perform(click())
            waitText("공지사항")
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                ownerId = vm.user!!.id
                invite = vm.project!!.inviteCode
                projectId = vm.projectId
            }
            onView(withContentDescription("뒤로가기")).perform(click())
            waitText("+ 프로젝트 추가")
            logout()
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                assertNull(vm.user)
                assertTrue(vm.projects.isEmpty())
                assertTrue(vm.tasks.isEmpty())
                assertTrue(vm.members.isEmpty())
                assertTrue(vm.materials.isEmpty())
                assertEquals("", vm.authPassword)
            }
            login(a, "wrong-password")
            waitText("이메일 또는 비밀번호를 확인해 주세요.")
            scenario.recreate()
            waitText("이메일 또는 비밀번호를 확인해 주세요.")
            onView(withContentDescription("이메일")).check(matches(withText(a)))
            onView(withContentDescription("비밀번호")).check(matches(withText("wrong-password")))
            signup(b, "팀원 지수")
            waitText("참여 중인 프로젝트가 없어요")
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                assertNotEquals(ownerId, vm.user!!.id)
                assertFalse(vm.projects.containsKey(projectId))
            }
            onView(withId(R.id.create_project)).perform(click())
            onView(withText("초대코드로 참여")).perform(click())
            onView(withHint("초대코드 *")).perform(replaceText(invite), closeSoftKeyboard())
            onView(allOf(withId(android.R.id.button1), isDisplayed())).perform(click())
            waitText("공지사항")
            onView(withContentDescription("팀 탭")).perform(click())
            waitText("팀원 지수")
            onView(withId(R.id.invite_label)).check(matches(withEffectiveVisibility(Visibility.GONE)))
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                assertEquals(
                    "MEMBER",
                    vm.currentMembers.first { m -> m.userId == vm.user!!.id }.role,
                )
            }
            // Current design exposes the header back button on Home only.
            // Other tabs still support Android's system back navigation.
            onView(withId(R.id.back)).check(matches(withEffectiveVisibility(Visibility.GONE)))
            androidx.test.espresso.Espresso.pressBack()
            waitText("+ 프로젝트 추가")
            logout()
            login(a)
            waitText("+ 프로젝트 추가")
            waitText(project)
            scenario.onActivity {
                assertEquals(ownerId, ViewModelProvider(it)[AppViewModel::class.java].user!!.id)
            }
            onView(withText(project)).perform(scrollTo(), click())
            waitText("공지사항")
            onView(withContentDescription("팀 탭")).perform(click())
            waitText("프로젝트 초대코드")
            scenario.onActivity {
                assertTrue(ViewModelProvider(it)[AppViewModel::class.java].isLeader)
            }
            androidx.test.espresso.Espresso.pressBack()
            waitText("+ 프로젝트 추가")
            logout()
            onView(withContentDescription("회원가입 화면으로")).perform(scrollTo(), click())
            input("이름", "중복 계정")
            input("이메일", a)
            input("비밀번호", "test-pass-123")
            input("비밀번호 확인", "test-pass-123")
            onView(withContentDescription("회원가입 제출")).perform(scrollTo(), click())
            waitText("이미 가입된 이메일이에요. 로그인해 주세요.")
            onView(withContentDescription("로그인 화면으로")).perform(scrollTo(), click())
            login(a)
            waitText(project)
            scenario.recreate()
            waitText(project)
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                assertEquals(ownerId, vm.user!!.id)
                assertEquals("", vm.authPassword)
            }
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitText("다시 만나 반가워요,\n로그인해 주세요")
            scenario.onActivity {
                val vm = ViewModelProvider(it)[AppViewModel::class.java]
                assertNull(vm.user)
                assertTrue(vm.projects.isEmpty())
            }
            login(a)
            waitText(project)
            scenario.onActivity {
                assertEquals(ownerId, ViewModelProvider(it)[AppViewModel::class.java].user!!.id)
            }
            snapshot("03-restored-account")
            logout()
        }
    }

    private fun <T> result(block: ((Result<T>) -> Unit) -> Unit): T {
        val latch = CountDownLatch(1)
        var outcome: Result<T>? = null
        block {
            outcome = it
            latch.countDown()
        }
        assertTrue(latch.await(45, TimeUnit.SECONDS))
        return outcome!!.getOrThrow()
    }

    @Test
    fun anonymousUpgradeKeepsUidAndProfileEmailIsProtected() {
        val backend = FirebaseBackend(ApplicationProvider.getApplicationContext<Context>())
        backend.auth.signOut()
        val anonymous = Tasks.await(backend.auth.signInAnonymously(), 20, TimeUnit.SECONDS).user!!
        val oldId = anonymous.uid
        val repo = MidtermRepository(backend)
        val email = "upgrade-${System.currentTimeMillis()}@example.com"
        val upgraded = result<User> { repo.signUp("기존 팀원", email, "test-pass-123", it) }
        assertEquals(oldId, upgraded.id)
        assertFalse(backend.auth.currentUser!!.isAnonymous)
        val profile =
            Tasks.await(backend.db.collection("users").document(oldId).get(), 20, TimeUnit.SECONDS)
        assertEquals(email, profile.getString("email"))
        assertFalse(profile.contains("password"))
        val forged =
            backend.db.collection("users").document(oldId).update("email", "other@example.com")
        assertThrows(java.util.concurrent.ExecutionException::class.java) {
            Tasks.await(forged, 20, TimeUnit.SECONDS)
        }
        repo.signOut()
        val signedIn = result<User> { repo.signIn(email, "test-pass-123", it) }
        assertEquals(oldId, signedIn.id)
        repo.signOut()
    }
}
