package com.techdigest.app

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.*
import android.os.*
import android.view.accessibility.*

/** Exact text/description only; no coordinate guessing, credentials, DB or notification interception. */
class CollectorService:AccessibilityService(){
    companion object {@Volatile var instance:CollectorService?=null;@Volatile var expectedRoom:String?=null;@Volatile var receivedRoom:String?=null}
    private val handler=Handler(Looper.getMainLooper());private lateinit var store:Store;private var running=false;private var cutoff=0L;private var rooms=listOf<String>();private var index=0;private var state="";private var deadline=0L;private var wake:PowerManager.WakeLock?=null
    override fun onServiceConnected(){super.onServiceConnected();store=Store(this);instance=this}
    override fun onAccessibilityEvent(e:AccessibilityEvent?){}
    override fun onInterrupt(){if(running)fail("접근성 중단")}
    override fun onDestroy(){if(running)fail("서비스 종료");instance=null;if(::store.isInitialized)store.close();super.onDestroy()}
    fun startRun(at:Long):Boolean {if(running||!::store.isInitialized||!store.prefs.getBoolean("consent",false)||store.rooms().isEmpty())return false;val km=getSystemService(KeyguardManager::class.java);if(km.isKeyguardLocked){store.status("기기 잠금: 잠금 해제 후 재수집 필요");return false};val launch=packageManager.getLaunchIntentForPackage("com.kakao.talk")?:return false;running=true;cutoff=at;rooms=listOf(Core.SOURCE_ROOM);index=0;expectedRoom=null;receivedRoom=null;try{val pm=getSystemService(PowerManager::class.java);@Suppress("DEPRECATION") val w=pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,"techdigest:collect");wake=w;w.acquire(15*60*1000L);startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));step("home");return true}catch(e:Exception){fail("카카오톡 실행 실패");return false}}
    private fun step(s:String){state=s;deadline=SystemClock.uptimeMillis()+30000;handler.removeCallbacks(tick);handler.postDelayed(tick,1000)}
    private fun stop(){running=false;expectedRoom=null;receivedRoom=null;handler.removeCallbacks(tick);wake?.let{if(it.isHeld)it.release()};wake=null}
    private fun fail(msg:String){store.status("수집 실패 (${rooms.getOrNull(index)?:""}/$state): $msg");val c=cutoff;stop();Schedule.retry(this,c)}
    private fun nodes(root:AccessibilityNodeInfo?):List<AccessibilityNodeInfo>{if(root==null)return emptyList();val out=mutableListOf<AccessibilityNodeInfo>();fun walk(n:AccessibilityNodeInfo){if(n.isVisibleToUser)out+=n;for(i in 0 until n.childCount)n.getChild(i)?.let{walk(it)}};walk(root);return out}
    private fun label(n:AccessibilityNodeInfo)=listOf(n.text?.toString(),n.contentDescription?.toString())
    private fun labels(key:String,default:String)=store.prefs.getString(key,default).orEmpty().split('|').map{it.trim()}.filter{it.isNotBlank()}
    private fun click(ns:List<AccessibilityNodeInfo>,choices:List<String>):Boolean{for(choice in choices){val matching=ns.filter{choice in label(it)};if(matching.size!=1)continue;var n:AccessibilityNodeInfo?=matching.single();while(n!=null){if(n.isClickable&&n.isEnabled)return n.performAction(AccessibilityNodeInfo.ACTION_CLICK);n=n.parent}};return false}
    private val tick=Runnable{advance()}
    private fun advance(){if(!running)return;if(!store.prefs.getBoolean("consent",false)){fail("권한 철회");return};if(SystemClock.uptimeMillis()>deadline){fail("화면 요소 또는 파일 미확인. 설정/수동 내보내기 점검");return};val root=rootInActiveWindow;val pkg=root?.packageName?.toString().orEmpty();val ns=nodes(root);val kakao=pkg=="com.kakao.talk";val room=rooms[index]
        when(state){
            "home"->if(kakao){if(click(ns,labels("tab","채팅|채팅 탭")))step("search")else if(click(ns,labels("search","검색|채팅 검색")))step("input")else {performGlobalAction(GLOBAL_ACTION_BACK);handler.postDelayed(tick,1300);return}}
            "search"->if(kakao&&click(ns,labels("search","검색|채팅 검색")))step("input")
            "input"->if(kakao){val edits=ns.filter{it.isEditable};if(edits.size==1&&edits.single().performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,Bundle().apply{putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,room)}))step("room")}
            "room"->if(kakao){val matching=ns.filter{!it.isEditable&&room in label(it)};if(matching.size>1){fail("동일 이름 후보가 여러 개: 자동 수집 중단");return};if(matching.size==1&&click(matching,listOf(room)))step("menu")}
            "menu"->if(kakao&&ns.any{room in label(it)}&&click(ns,labels("menu","채팅방 서랍|채팅방 메뉴|메뉴|더보기")))step("settings")
            "settings"->if(kakao&&click(ns,labels("settings","설정|채팅방 설정")))step("export")
            "export"->if(kakao&&click(ns,labels("export","대화 내용 내보내기|대화내용 내보내기")))step("text")
            "text"->if(kakao){expectedRoom=room;receivedRoom=null;if(click(ns,labels("text","텍스트 메시지만 보내기|텍스트만 보내기|텍스트 메시지만 저장")))step("share")}
            "share"->if(receivedRoom==room){index++;if(index==rooms.size){val c=cutoff;stop();Schedule.enqueue(this,"daily",c);store.status("수집 완료 · AI 편집 예약");return}else{val launch=packageManager.getLaunchIntentForPackage("com.kakao.talk");if(launch==null){fail("카카오톡 실행 불가");return};startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));step("home")}}else if(pkg=="android"||pkg=="com.android.intentresolver"||pkg=="com.google.android.intentresolver"||pkg=="com.android.systemui"){click(ns,listOf("Tech Digest"))}
        };handler.removeCallbacks(tick);handler.postDelayed(tick,1000)
    }
}
