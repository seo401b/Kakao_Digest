package com.techdigest.app

import android.app.*
import android.content.*
import android.os.Build
import androidx.work.*
import java.time.ZonedDateTime
import java.time.Instant
import java.util.concurrent.TimeUnit

object Schedule {
    fun set(ctx:Context,kind:String,cutoff:Long=Core.next(kind,ZonedDateTime.now(Core.zone)).toInstant().toEpochMilli()) { val am=ctx.getSystemService(AlarmManager::class.java);val p=PendingIntent.getBroadcast(ctx,if(kind=="daily")71 else 72,Intent(ctx,ScheduleReceiver::class.java).setAction("digest.$kind").putExtra("cutoff",cutoff),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE);if(Build.VERSION.SDK_INT<31||am.canScheduleExactAlarms())am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cutoff,p)else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,cutoff,p) }
    fun both(ctx:Context){set(ctx,"daily");set(ctx,"weekly")}
    fun retry(ctx:Context,cutoff:Long){Store(ctx).use{store->if(!store.prefs.getBoolean("enabled",false))return;val key="retry-$cutoff";val n=store.prefs.getInt(key,0);if(n>=3)return;store.prefs.edit().putInt(key,n+1).apply();val am=ctx.getSystemService(AlarmManager::class.java);val p=PendingIntent.getBroadcast(ctx,73,Intent(ctx,ScheduleReceiver::class.java).setAction("digest.retry").putExtra("cutoff",cutoff),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE);val at=System.currentTimeMillis()+600_000;am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at,p)}}
    fun enqueue(ctx:Context,kind:String,cutoff:Long){val work=OneTimeWorkRequestBuilder<PublishWorker>().setInputData(workDataOf("kind" to kind,"cutoff" to cutoff)).setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS).build();WorkManager.getInstance(ctx).enqueueUniqueWork("$kind-$cutoff",ExistingWorkPolicy.KEEP,work)}
}
class ScheduleReceiver:BroadcastReceiver(){override fun onReceive(ctx:Context,i:Intent){val store=Store(ctx);if(i.action?.startsWith("digest.")!=true){if(store.prefs.getBoolean("enabled",false))Schedule.both(ctx);store.close();return};val kind=i.action!!.substringAfter("digest.");val cutoff=i.getLongExtra("cutoff",System.currentTimeMillis());if(store.prefs.getBoolean("enabled",false)){if(kind!="retry")Schedule.set(ctx,kind);if(kind=="weekly")Schedule.enqueue(ctx,kind,cutoff)else if(store.issues("daily",cutoff-1,cutoff).isEmpty()){if(CollectorService.instance?.startRun(cutoff)==true)store.status("일간호 수집 시작")else {store.status("수집 실패: 접근성 서비스 또는 기기 상태 확인");Schedule.retry(ctx,cutoff)}};};store.close()}}
class PublishWorker(ctx:Context,p:WorkerParameters):Worker(ctx,p){override fun doWork():Result {val kind=inputData.getString("kind")?:return Result.failure();val cutoff=inputData.getLong("cutoff",0);Store(applicationContext).use{store-> if(!store.prefs.getBoolean("consent",false))return Result.failure();if(store.issues(kind,cutoff-1,cutoff).isNotEmpty())return Result.success();return try{store.status("${kind} AI 편집 중");val editor=Editor(store);val issue=if(kind=="daily")editor.daily(cutoff)else editor.weekly(cutoff);store.save(kind,cutoff,issue);store.status("${kind} 발행 완료");Result.success()}catch(e:Exception){store.status("편집 실패: ${e.message?.take(140)}");if(runAttemptCount<2)Result.retry()else Result.failure()}}}}
