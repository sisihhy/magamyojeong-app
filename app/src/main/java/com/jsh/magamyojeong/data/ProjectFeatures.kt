package com.jsh.magamyojeong.data

import com.google.firebase.Timestamp
import java.net.URI
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

data class CalendarEvent(val id: String, val projectId: String, val title: String, val eventType: String,
    val startAt: Timestamp, val endAt: Timestamp, val createdBy: String, val createdAt: Timestamp?,
    val updatedAt: Timestamp?, val sourcePollId: String = "", val details: MeetingDetails = MeetingDetails())
data class MeetingPoll(val id: String, val projectId: String, val title: String, val description: String,
    val status: String, val createdBy: String, val createdAt: Timestamp?, val updatedAt: Timestamp?,
    val closesAt: Timestamp?, val optionIds: List<String>, val selectedOptionId: String = "", val attendeeIds: List<String> = emptyList()) {
    fun isOpen(now: Timestamp = Timestamp.now()) = status == "OPEN" && (closesAt == null || closesAt > now)
}
data class PollOption(val id: String, val projectId: String, val pollId: String, val startAt: Timestamp, val endAt: Timestamp)
data class PollResponse(val id: String, val projectId: String, val pollId: String, val userId: String, val availableOptionIds: List<String>)
data class TimeOption(val startAt: Timestamp, val endAt: Timestamp)
data class InboxItem(val key: String, val projectId: String, val title: String, val referenceType: String,
    val referenceId: String, val occurredAt: Timestamp?)

object FeaturePolicy {
    private val formatter = DateTimeFormatter.ofPattern("M월 d일 HH:mm")
    fun timestamp(value: String): Timestamp = Timestamp(java.util.Date.from(LocalDateTime.parse(value).atZone(KOREA_ZONE).toInstant()))
    fun localTime(time: Timestamp): String = time.toDate().toInstant().atZone(KOREA_ZONE).toLocalDateTime().toString()
    fun timeLabel(time: Timestamp): String = formatter.format(time.toDate().toInstant().atZone(KOREA_ZONE))
    fun eventOnDay(event: CalendarEvent, day: java.time.LocalDate): Boolean {
        val start=Timestamp(java.util.Date.from(day.atStartOfDay(KOREA_ZONE).toInstant()))
        val end=Timestamp(java.util.Date.from(day.plusDays(1).atStartOfDay(KOREA_ZONE).toInstant()))
        return event.startAt<end && event.endAt>start
    }
    fun validLink(value: String): Boolean = runCatching {
        val uri = URI(value.trim())
        uri.scheme?.lowercase() in listOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)
    fun validateRange(start: Timestamp, end: Timestamp): String? = if (end <= start) "종료 시간은 시작 시간보다 늦어야 해요." else null
    fun validateOptions(options: List<TimeOption>): String? = when {
        options.size !in 2..5 -> "회의 후보는 2~5개를 등록해 주세요."
        options.any { it.endAt <= it.startAt } -> "각 후보의 종료 시간은 시작 시간보다 늦어야 해요."
        options.distinct().size != options.size -> "동일한 후보 시간이 있어요."
        else -> null
    }
    fun materialMatches(item: Material, query: String, filter: String, uid: String): Boolean =
        (item.title.contains(query,true) || item.fileName.contains(query,true) || item.description.contains(query,true)) && when (filter) {
            "문서" -> item.sourceType == "FILE" && !item.mimeType.startsWith("image/")
            "이미지" -> item.sourceType == "FILE" && item.mimeType.startsWith("image/")
            "링크" -> item.sourceType == "LINK"
            "내 자료" -> item.uploadedBy == uid
            "업무 결과" -> item.materialType == "TASK_RESULT"
            else -> true
        }
    fun eligibleMembers(poll: MeetingPoll, members: List<Member>): List<Member> = members.filter { poll.attendeeIds.isEmpty() || it.userId in poll.attendeeIds }
    fun reminderTime(event: CalendarEvent): Timestamp? = if(event.details.reminderMinutes < 0) null else Timestamp(event.startAt.seconds - event.details.reminderMinutes * 60L, event.startAt.nanoseconds)
    fun unread(item: InboxItem, readAt: Timestamp?): Boolean = readAt == null || (item.occurredAt != null && readAt < item.occurredAt)
}


data class MeetingDetails(
    val mode: String = "IN_PERSON",
    val location: String = "",
    val memo: String = "",
    val attendeeIds: List<String> = emptyList(),
    val reminderMinutes: Int = -1,
) {
    fun fields(): Map<String,Any> = mapOf("meetingMode" to mode,"location" to location.trim(),"memo" to memo.trim(),"attendeeIds" to attendeeIds,"reminderMinutes" to reminderMinutes)
}

enum class MeetingStep { CHOICE, EVENT, CREATE_POLL, RESPOND, STATUS }
class MeetingDraft {
    var choice = 0
    var title = ""
    var mode = "IN_PERSON"
    var location = ""
    var memo = ""
    var attendeeIds = emptyList<String>()
    var reminderMinutes = 10
    var start = LocalDateTime.now(KOREA_ZONE).plusHours(1).withMinute(0).withSecond(0).withNano(0)
    var end = start.plusHours(1)
    var closes = LocalDateTime.now(KOREA_ZONE).plusDays(1).withHour(18).withMinute(0).withSecond(0).withNano(0)
    val options = mutableListOf<TimeOption>()
    var editing: CalendarEvent? = null
    var pollId = ""
    var selectedOptionId = ""
    var confirming = false
    fun details() = MeetingDetails(mode,location,memo,attendeeIds,reminderMinutes)
}
