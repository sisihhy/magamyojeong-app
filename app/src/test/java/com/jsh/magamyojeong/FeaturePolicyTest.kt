package com.jsh.magamyojeong

import com.google.firebase.Timestamp
import com.jsh.magamyojeong.data.*
import org.junit.Assert.*
import org.junit.Test

class FeaturePolicyTest {
    @org.junit.Test fun selectedAttendanceNarrowsExistingMembersOnly() {
        val members=listOf(com.jsh.magamyojeong.data.Member("p","a","A","LEADER"),com.jsh.magamyojeong.data.Member("p","b","B","MEMBER"))
        val poll=com.jsh.magamyojeong.data.MeetingPoll("x","p","投票","","OPEN","a",null,null,null,emptyList(),attendeeIds=listOf("b","outside"))
        org.junit.Assert.assertEquals(listOf("b"),com.jsh.magamyojeong.data.FeaturePolicy.eligibleMembers(poll,members).map {it.userId})
        org.junit.Assert.assertEquals(2,com.jsh.magamyojeong.data.FeaturePolicy.eligibleMembers(poll.copy(attendeeIds=emptyList()),members).size)
    }
    @org.junit.Test fun appReminderUsesSelectedOffsetAndNoneDisablesIt() {
        val start=com.google.firebase.Timestamp(1000,0)
        val event=com.jsh.magamyojeong.data.CalendarEvent("e","p","meeting","GENERAL",start,com.google.firebase.Timestamp(2000,0),"a",null,null,details=com.jsh.magamyojeong.data.MeetingDetails(reminderMinutes=10))
        org.junit.Assert.assertEquals(400L,com.jsh.magamyojeong.data.FeaturePolicy.reminderTime(event)!!.seconds)
        org.junit.Assert.assertNull(com.jsh.magamyojeong.data.FeaturePolicy.reminderTime(event.copy(details=event.details.copy(reminderMinutes=-1))))
    }

    @Test fun linksRequireWebAddressAndRejectExecutableOrCredentialUrls() {
        assertTrue(FeaturePolicy.validLink("https://example.com/docs?q=1#section"))
        assertTrue(FeaturePolicy.validLink("http://example.com"))
        listOf("javascript:alert(1)","file:///etc/passwd","https://","https://user:password@example.com","not a URL").forEach { assertFalse(it,FeaturePolicy.validLink(it)) }
    }
    @Test fun filtersRespectSourceKindAndResultKindWithSearch() {
        val link=Material("l","p","설계 참고","","","",0,"","u",sourceType="LINK",materialType="SHARED",linkUrl="https://example.com")
        val image=link.copy(id="i",sourceType="FILE",mimeType="image/png",fileName="image.png")
        val result=image.copy(materialType="TASK_RESULT",uploadedBy="other")
        assertTrue(FeaturePolicy.materialMatches(link,"참고","링크","u"))
        assertFalse(FeaturePolicy.materialMatches(link,"","문서","u"))
        assertFalse(FeaturePolicy.materialMatches(image,"","업무 결과","u"))
        assertTrue(FeaturePolicy.materialMatches(result,"","업무 결과","u"))
        assertFalse(FeaturePolicy.materialMatches(result,"","내 자료","u"))
        assertTrue(FeaturePolicy.materialMatches(image,"image","이미지","u"))
    }
    @Test fun dateTimesRoundTripInKoreaAndRejectReverseRangeOrDuplicateCandidates() {
        val start=FeaturePolicy.timestamp("2026-11-20T10:00")
        val end=FeaturePolicy.timestamp("2026-11-20T11:00")
        assertEquals("2026-11-20T10:00",FeaturePolicy.localTime(start))
        assertEquals("2026-11-20T01:00:00Z",start.toDate().toInstant().toString())
        assertNotNull(FeaturePolicy.validateRange(end,start))
        assertNotNull(FeaturePolicy.validateOptions(listOf(TimeOption(start,end))))
        assertNotNull(FeaturePolicy.validateOptions(listOf(TimeOption(start,end),TimeOption(start,end))))
        assertNull(FeaturePolicy.validateOptions(listOf(TimeOption(start,end),TimeOption(end,Timestamp(end.seconds+3600,0)))))
    }
    @Test fun pollDeadlineAndReadReceiptsAreVersionAware() {
        val time=Timestamp(100,0)
        val poll=MeetingPoll("poll","p","회의","","OPEN","u",time,time,Timestamp(200,0),listOf("a","b"))
        assertTrue(poll.isOpen(Timestamp(199,0)))
        assertFalse(poll.isOpen(Timestamp(200,0)))
        assertFalse(poll.copy(status="CONFIRMED").isOpen(time))
        val item=InboxItem("event:e","p","회의","EVENT","e",time)
        assertTrue(FeaturePolicy.unread(item,null))
        assertFalse(FeaturePolicy.unread(item,Timestamp(101,0)))
        assertTrue(FeaturePolicy.unread(item.copy(occurredAt=Timestamp(102,0)),Timestamp(101,0)))
    }
    @Test fun midnightEndDoesNotAddAnExtraCalendarDay() {
        val event=CalendarEvent("e","p","일정","GENERAL",FeaturePolicy.timestamp("2026-11-20T23:00"),FeaturePolicy.timestamp("2026-11-21T00:00"),"u",null,null)
        assertTrue(FeaturePolicy.eventOnDay(event,java.time.LocalDate.of(2026,11,20)))
        assertFalse(FeaturePolicy.eventOnDay(event,java.time.LocalDate.of(2026,11,21)))
    }
}
