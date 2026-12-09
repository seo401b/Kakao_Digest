package com.techdigest.app

import java.time.*
import java.time.format.DateTimeFormatter
import java.security.MessageDigest

object Core {
    const val SOURCE_ROOM = "nullnull한 개발자 라운지"
    fun isAllowedRoom(room: String) = room == SOURCE_ROOM
    fun acceptsExport(raw: String): Boolean {
        val header = raw.trimStart('\uFEFF').lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: return false
        return header in setOf("$SOURCE_ROOM 카카오톡 대화", "$SOURCE_ROOM 님과 카카오톡 대화", "${SOURCE_ROOM}님과 카카오톡 대화")
    }
    fun parseAllowedExport(raw: String): List<Message> = if (acceptsExport(raw)) parse(raw, SOURCE_ROOM) else emptyList()
    val zone: ZoneId = ZoneId.of("Asia/Seoul")
    data class Message(val id: String, val room: String, val at: Long, val sender: String, val body: String)
    private val inline = Regex("^(\\d{4})[.년/-]\\s*(\\d{1,2})[.월/-]\\s*(\\d{1,2})[.일]?\\s*,?\\s*(오전|오후|AM|PM)?\\s*(\\d{1,2}):(\\d{2})(?::\\d{2})?\\s*(?:,\\s*|\\s+)(.+?)\\s*:\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val day = Regex("^-*\\s*(\\d{4})[.년/-]\\s*(\\d{1,2})[.월/-]\\s*(\\d{1,2})[.일]?.*?\\s*-*$")
    private val pc = Regex("^\\[(.+?)]\\s*\\[(오전|오후|AM|PM)?\\s*(\\d{1,2}):(\\d{2})]\\s*(.*)$", RegexOption.IGNORE_CASE)
    fun hash(s: String) = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    fun roomMatches(raw: String, room: String): Boolean {
        val header = raw.trimStart('\uFEFF').lineSequence().take(4).map { it.trim() }.firstOrNull { it.contains("카카오톡 대화") } ?: return false
        return header.substringBefore("카카오톡 대화").trim().removeSuffix("님과").trim() == room
    }
    fun parse(raw: String, room: String): List<Message> {
        data class Draft(val at: Long,val name: String,val body: StringBuilder)
        val result = mutableListOf<Message>(); val seen = mutableMapOf<String,Int>(); var date: LocalDate? = null; var current: Draft? = null
        fun flush() { val d = current ?: return; val b = d.body.toString().trimEnd(); if (b.isNotBlank()) { val base = hash("$room\u0000${d.at}\u0000${d.name}\u0000$b"); val i = (seen[base] ?: 0) + 1; seen[base] = i; result += Message("$base-$i", room, d.at, d.name, b) }; current = null }
        fun epoch(d: LocalDate, marker: String, h: Int, m: Int): Long { val hour = when(marker.lowercase()){ "오전","am" -> h % 12; "오후","pm" -> h % 12 + 12; else -> h }; return d.atTime(hour,m).atZone(zone).toInstant().toEpochMilli() }
        for (line in raw.trimStart('\uFEFF').replace("\r\n","\n").lines()) {
            val i = inline.matchEntire(line); val p = pc.matchEntire(line); val d = day.matchEntire(line)
            if (i != null) { flush(); val g=i.groupValues; runCatching { date=LocalDate.of(g[1].toInt(),g[2].toInt(),g[3].toInt()); current=Draft(epoch(date!!,g[4],g[5].toInt(),g[6].toInt()),g[7],StringBuilder(g[8])) } }
            else if (p != null && date != null) { flush(); val g=p.groupValues; runCatching { current=Draft(epoch(date!!,g[2],g[3].toInt(),g[4].toInt()),g[1],StringBuilder(g[5])) } }
            else if (d != null && (line.startsWith("---") || current == null)) { flush(); val g=d.groupValues; date=runCatching { LocalDate.of(g[1].toInt(),g[2].toInt(),g[3].toInt()) }.getOrNull() }
            else current?.body?.append('\n')?.append(line)
        }; flush(); return result
    }
    fun redact(s:String):String = s
        .replace(Regex("(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b"),"[이메일 제거]")
        .replace(Regex("(?<!\\d)01[016789][ -]?\\d{3,4}[ -]?\\d{4}(?!\\d)"),"[전화번호 제거]")
        .replace(Regex("(?<!\\d)\\d{6}-[1-4]\\d{6}(?!\\d)"),"[식별번호 제거]")
        .replace(Regex("(?i)\\b(?:sk-[a-z0-9_-]{12,}|gh[pousr]_[a-z0-9_]{12,}|AKIA[A-Z0-9]{16})\\b"),"[키 제거]")
        .replace(Regex("(?i)(?:password|passwd|api[_ -]?key|token|비밀번호)\\s*[:=]\\s*[^\\s,;]+"),"[비밀값 제거]")
        .replace(Regex("https?://[^\\s]+"),"[링크 제거]")
    fun next(kind:String, now:ZonedDateTime):ZonedDateTime {
        val t=now.withZoneSameInstant(zone); if(kind=="daily") { val a=t.toLocalDate().atTime(17,30).atZone(zone); return if(a.isAfter(t)) a else a.plusDays(1) }
        var a=t.toLocalDate().atTime(8,0).atZone(zone); while(a.dayOfWeek!=DayOfWeek.SATURDAY || !a.isAfter(t)) a=a.plusDays(1); return a
    }
    fun stamp(ms:Long)=Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    fun esc(s:String)=s.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;").replace("'","&#39;")
}
