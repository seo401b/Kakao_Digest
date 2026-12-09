package com.techdigest.app
import java.time.ZonedDateTime
class CoreTest {
 @org.junit.Test fun verifyPolicies(){
 val room=Core.SOURCE_ROOM
 val good="$room 카카오톡 대화\n2026년 12월 8일 오후 5:29, A : Kotlin 질문"
 check(Core.isAllowedRoom(room));check(!Core.isAllowedRoom("$room 2"));check(!Core.isAllowedRoom("다른방"))
 check(Core.parseAllowedExport(good).single().room==room)
 check(Core.acceptsExport("$room 님과 카카오톡 대화\n"))
 check(!Core.acceptsExport(good.replace(room,"다른방")))
 check(!Core.acceptsExport(good.replace(room,"$room 2")))
 check(!Core.acceptsExport("다른방 카카오톡 대화\n$good"))
 check(!Core.acceptsExport("$room 카카오톡 대화 백업\n"))
 check(Core.parseAllowedExport("다른방 카카오톡 대화\n2026년 12월 8일 오후 5:29, A : 메시지").isEmpty())

 val sample="""개발방 카카오톡 대화
2026년 12월 8일 오후 5:29, A : 첫 메시지
2026년 12월 8일 오후 5:30, B : C++ 질문
다중 줄 코드
2026년 12월 8일 오후 5:30, B : 같은 메시지
2026년 12월 8일 오후 5:30, B : 같은 메시지"""
 check(Core.roomMatches(sample,"개발방"));check(!Core.roomMatches(sample,"다른방"));val m=Core.parse(sample,"개발방");check(m.size==4){m.toString()};check(m[1].body.contains("다중 줄 코드"));check(m[2].id!=m[3].id);check(m==Core.parse(sample,"개발방"));check(Core.stamp(m[1].at)=="2026-12-08 17:30");val pc="""--------------- 2026년 12월 9일 수요일 ---------------
[A] [오전 9:30] 테스트
[B] [오후 1:00] 테스트 2""";check(Core.parse(pc,"개발방").size==2);check(Core.redact("전화 010-1234-5678 / test@test.com / sk-abcdef123456789").contains("[전화번호 제거]"));val now=ZonedDateTime.parse("2026-12-09T12:00:00+09:00[Asia/Seoul]");check(Core.next("daily",now).hour==17);check(Core.next("daily",now).minute==30);check(Core.next("weekly",now).dayOfWeek.name=="SATURDAY");check(Core.next("weekly",now).hour==8);println("PASS: single source policy, parser, room matching, multiline, duplicate IDs, redaction, KST schedule")
}
}
