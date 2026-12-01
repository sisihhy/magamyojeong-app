package com.jsh.magamyojeong

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.*
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.assertion.ViewAssertions.doesNotExist
import androidx.test.espresso.matcher.ViewMatchers.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.Source
import com.jsh.magamyojeong.data.*
import com.jsh.magamyojeong.ui.*
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.hamcrest.Matchers.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MeetingFlowTest {
    private fun <T> result(block: ((Result<T>)->Unit)->Unit): T {
        val latch=CountDownLatch(1);var value: Result<T>?=null
        block { value=it;latch.countDown() };assertTrue(latch.await(45,TimeUnit.SECONDS));return value!!.getOrThrow()
    }
    private fun waitFor(block: ()->Unit) {
        val until=System.currentTimeMillis()+30000;var last:Throwable?=null
        while(System.currentTimeMillis()<until) {try {block();return}catch(e:Throwable){last=e;Thread.sleep(100)}}
        throw AssertionError("Meeting flow wait failed",last)
    }
    private fun text(value:String)=waitFor { onView(allOf(withText(value),isDisplayed())).check(matches(isDisplayed())) }
    private fun capture(name:String) {
        val inst=androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
        val file=File(ApplicationProvider.getApplicationContext<Context>().getExternalFilesDir(null),"$name.png")
        inst.uiAutomation.takeScreenshot().let { bitmap->file.outputStream().use {bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)};bitmap.recycle() }
        android.os.ParcelFileDescriptor.AutoCloseInputStream(inst.uiAutomation.executeShellCommand("cp ${file.absolutePath} /sdcard/Download/magam-$name.png")).use {it.readBytes()}
    }
    private fun login(scenario:ActivityScenario<MainActivity>,email:String) {
        scenario.onActivity { a->val vm=ViewModelProvider(a)[AppViewModel::class.java];assertNull(vm.user);vm.authEmail=email;vm.authPassword="test-pass-123";vm.submitAccount() }
    }
    @Test fun directMeetingPollResponseStatusAndConfirmationUseRealStorage() {
        check(BuildConfig.USE_FIREBASE_EMULATORS)
        val backend=FirebaseBackend(ApplicationProvider.getApplicationContext<Context>());val repo=MidtermRepository(backend)
        repo.signOut();val stamp=System.currentTimeMillis();val ownerMail="meeting-owner-$stamp@example.com";val memberMail="meeting-member-$stamp@example.com"
        val owner=result<User>{repo.signUp("회의 팀장",ownerMail,"test-pass-123",it)}
        val pid=result<String>{repo.createProject("회의 흐름 확인 $stamp","",null,owner,it)}
        fun doc(c:String,id:String)=Tasks.await(backend.db.collection(c).document(id).get(Source.SERVER),20,TimeUnit.SECONDS)
        val code=doc("projects",pid).getString("inviteCode")!!
        repo.signOut();val member=result<User>{repo.signUp("참석 팀원",memberMail,"test-pass-123",it)};result<String>{repo.joinProject(code,member,it)}
        repo.signOut();val excluded=result<User>{repo.signUp("대상 외 팀원","meeting-other-$stamp@example.com","test-pass-123",it)};result<String>{repo.joinProject(code,excluded,it)}
        var pollId=""
        ActivityScenario.launch(MainActivity::class.java).use { scenario->
            login(scenario,ownerMail);text("회의 흐름 확인 $stamp");onView(withText("회의 흐름 확인 $stamp")).perform(scrollTo(),click())
            waitFor { scenario.onActivity { assertEquals(3,ViewModelProvider(it)[AppViewModel::class.java].currentMembers.size) } }
            onView(withId(R.id.add_button)).perform(click());onView(withId(R.id.quick_meeting)).perform(click())
            text("회의 시간을\n어떻게 정할까요?");capture("meeting-choice")
            onView(withId(R.id.meeting_submit)).perform(click())
            onView(withId(R.id.meeting_title)).perform(replaceText("온라인 점검 회의"),closeSoftKeyboard())
            onView(withId(R.id.meeting_date)).perform(scrollTo(),click());onView(withId(android.R.id.button2)).perform(click())
            onView(allOf(withText("온라인"),isDescendantOfA(withId(R.id.meeting_mode)))).perform(scrollTo(),click())
            onView(withId(R.id.meeting_location)).perform(scrollTo(),replaceText("https://example.com/meeting"),closeSoftKeyboard())
            onView(withContentDescription("참석자 대상 외 팀원, 선택됨")).perform(scrollTo(),click())
            onView(withId(R.id.meeting_memo)).perform(scrollTo(),replaceText("중간 결과를 확인해요"),closeSoftKeyboard())
            scenario.onActivity { val d=ViewModelProvider(it)[AppViewModel::class.java].meetingDraft;d.start=LocalDateTime.now(KOREA_ZONE).plusMinutes(5);d.end=d.start.plusHours(1) }
            scenario.recreate()
            text("일정 바로 등록");onView(withId(R.id.nav_card)).check(matches(withEffectiveVisibility(Visibility.GONE)))
            onView(withId(R.id.meeting_location)).perform(scrollTo()).check(matches(withText("https://example.com/meeting")))
            capture("meeting-direct")
            onView(withId(R.id.meeting_submit)).perform(click())
            waitFor {scenario.onActivity {val vm=ViewModelProvider(it)[AppViewModel::class.java];assertEquals(Page.PROJECT,vm.page);assertEquals(1,vm.currentEvents.size);assertTrue(vm.inbox.any {item->item.key.startsWith("EVENT_REMINDER:")})}}
            val direct=Tasks.await(backend.db.collection("calendar_events").whereEqualTo("projectId",pid).get(Source.SERVER),20,TimeUnit.SECONDS).documents.single()
            assertEquals("ONLINE",direct.getString("meetingMode"));assertEquals(10L,direct.getLong("reminderMinutes"));assertEquals("중간 결과를 확인해요",direct.getString("memo"));assertEquals(2,(direct.get("attendeeIds") as List<*>).size)
            // The save notice is anchored above navigation and can cover the registration button.
            waitFor { onView(withId(com.google.android.material.R.id.snackbar_text)).check(doesNotExist()) }
            onView(withId(R.id.add_button)).perform(click());onView(withId(R.id.quick_meeting)).perform(click())
            onView(withId(R.id.choice_poll)).perform(click());onView(withId(R.id.meeting_submit)).perform(click())
            onView(withId(R.id.meeting_title)).perform(replaceText("팀 회의 시간 투표"),closeSoftKeyboard())
            onView(withId(R.id.meeting_add_candidate)).perform(scrollTo(),click())
            onView(withContentDescription("후보 3 삭제")).perform(scrollTo(),click())
            onView(withContentDescription("참석자 대상 외 팀원, 선택됨")).perform(scrollTo(),click())
            scenario.onActivity {val d=ViewModelProvider(it)[AppViewModel::class.java].meetingDraft;val future=LocalDateTime.now(KOREA_ZONE).plusDays(3);d.options.clear();repeat(2){i->val start=future.plusDays(i.toLong());d.options.add(TimeOption(FeaturePolicy.timestamp(start.toString()),FeaturePolicy.timestamp(start.plusHours(1).toString())))};d.closes=LocalDateTime.now(KOREA_ZONE).plusDays(1)}
            scenario.recreate();text("시간 투표 열기");onView(withId(R.id.nav_card)).check(matches(withEffectiveVisibility(Visibility.GONE)));capture("meeting-create-poll")
            onView(withId(R.id.meeting_submit)).perform(click())
            waitFor {scenario.onActivity {val vm=ViewModelProvider(it)[AppViewModel::class.java];assertEquals(MeetingStep.STATUS,vm.meetingStep);pollId=vm.meetingDraft.pollId;assertTrue(pollId.isNotBlank());assertTrue(vm.currentPolls.any {p->p.id==pollId})}}
            onView(withId(R.id.meeting_nudge)).perform(scrollTo(),click())
            waitFor {assertTrue(Tasks.await(backend.db.collection("announcements").whereEqualTo("projectId",pid).whereArrayContains("recipientIds",owner.id).get(Source.SERVER),20,TimeUnit.SECONDS).documents.any {it.getString("title")!!.startsWith("회의 투표 응답 요청")})}
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario->
            login(scenario,memberMail);text("회의 흐름 확인 $stamp");onView(withText("회의 흐름 확인 $stamp")).perform(scrollTo(),click())
            waitFor {scenario.onActivity {val vm=ViewModelProvider(it)[AppViewModel::class.java];assertEquals(3,vm.currentMembers.size);val p=vm.currentPolls.first {p->p.id==pollId};vm.openMeetingPoll(p)}}
            text("응답 제출")
            onView(allOf(withText("가능"),isDescendantOfA(withContentDescription("후보 1 응답")))).perform(scrollTo(),click())
            onView(withId(R.id.meeting_submit)).perform(click())
            waitFor {scenario.onActivity {assertEquals(MeetingStep.STATUS,ViewModelProvider(it)[AppViewModel::class.java].meetingStep)}}
            assertEquals(1,(doc("meeting_poll_responses","$pollId:${member.id}").get("availableOptionIds") as List<*>).size)
        }
        repo.signOut();result<User>{repo.signIn("meeting-other-$stamp@example.com","test-pass-123",it)}
        val pd=doc("meeting_polls",pollId)
        val poll=MeetingPoll(pollId,pid,pd.getString("title")!!,"","OPEN",owner.id,pd.getTimestamp("createdAt"),pd.getTimestamp("updatedAt"),pd.getTimestamp("closesAt"),(pd.get("optionIds") as List<*>).filterIsInstance<String>(),attendeeIds=listOf(owner.id,member.id))
        assertTrue(runCatching {result<Unit>{repo.features.respondPoll(poll,emptyList(),it)}}.isFailure)
        ActivityScenario.launch(MainActivity::class.java).use { scenario->
            login(scenario,ownerMail);text("회의 흐름 확인 $stamp");onView(withText("회의 흐름 확인 $stamp")).perform(scrollTo(),click())
            waitFor {scenario.onActivity {val vm=ViewModelProvider(it)[AppViewModel::class.java];assertEquals(3,vm.currentMembers.size);vm.openMeetingPoll(vm.currentPolls.first {p->p.id==pollId},manage=true)}}
            waitFor {onView(withContentDescription(startsWith("확정 후보 1,"))).check(matches(isDisplayed()))}
            capture("meeting-status")
            onView(withContentDescription(startsWith("확정 후보 1,"))).perform(scrollTo(),click())
            onView(withId(R.id.meeting_submit)).perform(click())
            text("일정 바로 등록")
            onView(withId(R.id.meeting_title)).check(matches(not(isEnabled())))
            onView(withId(R.id.meeting_location)).perform(scrollTo(),replaceText("도서관 회의실"),closeSoftKeyboard())
            onView(withId(R.id.meeting_submit)).perform(click())
            waitFor {assertEquals("CONFIRMED",doc("meeting_polls",pollId).getString("status"))}
            val event=doc("calendar_events",pollId);assertEquals(pollId,event.getString("sourcePollId"));assertEquals("도서관 회의실",event.getString("location"));assertEquals(2,(event.get("attendeeIds") as List<*>).size)
            waitFor {scenario.onActivity {assertEquals(Tab.CALENDAR,ViewModelProvider(it)[AppViewModel::class.java].tab)}}
        }
    }
}
