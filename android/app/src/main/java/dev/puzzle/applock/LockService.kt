package dev.puzzle.applock
import android.app.*
import android.app.usage.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.util.Log
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*
/*
 * Foreground event query adapted from iammert/AppLocker AppForegroundObservable.kt (Apache-2.0).
 * Replaced RxJava with Android Handler, removed nonessential permissions and system-package locking.
 */
class LockService:Service(){
 private val handler=Handler(Looper.getMainLooper())
 private lateinit var usage:UsageStatsManager
 private lateinit var wm:WindowManager
 private lateinit var overlayContext:Context
 private lateinit var materials:Materials
 private val prefs by lazy{getSharedPreferences("settings",MODE_PRIVATE)}
 private var cursor=0L
 private var lastEventAt=0L
 private val eventsAtLastTime=mutableListOf<Triple<Int,String,String?>>()
 private var foregroundActivity:String?=null
 private var pausedAt=0L
 private var foreground:String?=null
 private var granted:String?=null
 private var shownFor:String?=null
 private var overlay:View?=null
 private var screenOn=true
 private var waking=false
 private var wakeAt=0L
 private var ignoreBackgroundBefore=0L
 private var lastPermissionCheck=0L
 private val screenReceiver=object:BroadcastReceiver(){override fun onReceive(c:Context,i:Intent){when(i.action){
  Intent.ACTION_SCREEN_OFF->{
   screenOn=false;waking=true;pausedAt=0L;hide();handler.removeCallbacks(tick);diagnostic="息屏，暂停监听"
  }
  Intent.ACTION_SCREEN_ON,Intent.ACTION_USER_PRESENT->{
   if(!screenOn){screenOn=true;wakeAt=System.currentTimeMillis();cursor=wakeAt}
   handler.removeCallbacks(tick);handler.post(tick)
  }
 }}}
 private fun resetForeground(){
  cursor=System.currentTimeMillis()-60_000
  lastEventAt=0L;eventsAtLastTime.clear();waking=false;wakeAt=0L;ignoreBackgroundBefore=0L;leaveForeground();hide()
 }
 private fun leaveForeground(){
  foreground=null;foregroundActivity=null;pausedAt=0L;granted=null
 }
 private fun handleUsageEvent(event:UsageEvents.Event){
  val type=event.eventType
  if(type!=UsageEvents.Event.MOVE_TO_FOREGROUND&&type!=UsageEvents.Event.MOVE_TO_BACKGROUND&&type!=UsageEvents.Event.ACTIVITY_STOPPED)return
  val pkg=event.packageName?:return
  val activity=event.className
  val at=event.timeStamp
  if(at<lastEventAt||at<wakeAt)return
  if(type!=UsageEvents.Event.MOVE_TO_FOREGROUND&&at<=ignoreBackgroundBefore)return
  if(at>lastEventAt){lastEventAt=at;eventsAtLastTime.clear()}
  val key=Triple(type,pkg,activity)
  if(key in eventsAtLastTime)return
  eventsAtLastTime.add(key)
  when(type){
   UsageEvents.Event.MOVE_TO_FOREGROUND->{
    // A different package or a resumed paused activity starts a new visit.
    // Switching between activities inside the same app is not a new visit.
    if(pkg!=foreground||(pausedAt!=0L&&activity==foregroundActivity)){granted=null;hide()}
    foreground=pkg;foregroundActivity=activity;pausedAt=0L
   }
   UsageEvents.Event.MOVE_TO_BACKGROUND->{
    if(pkg==foreground&&activity==foregroundActivity)pausedAt=at
   }
   UsageEvents.Event.ACTIVITY_STOPPED->{
    if(pkg==foreground&&activity==foregroundActivity&&pausedAt!=0L){leaveForeground();hide()}
   }
  }
 }
 private fun fail(reason:String,error:Exception?=null){
  diagnostic=reason
  if(error!=null)Log.e("PuzzleAppLock",reason,error)else Log.w("PuzzleAppLock",reason)
  stopSelf()
 }
 private val tick=object:Runnable{override fun run(){
  if(!screenOn)return
  try{
   val now=System.currentTimeMillis()
   if(now-lastPermissionCheck>=5000){
    lastPermissionCheck=now
    if(!hasUsage(this@LockService)){fail("应用使用情况权限已失效");return}
    if(!Settings.canDrawOverlays(this@LockService)){fail("悬浮窗权限已失效");return}
   }
   if((getSystemService(KEYGUARD_SERVICE) as KeyguardManager).isKeyguardLocked){
    hide();diagnostic="系统锁屏中";handler.postDelayed(this,250);return
   }
   if(now<cursor)resetForeground()
   // Keep a short overlap for delayed events; process every transition in order,
   // ignoring events already handled rather than retaining only the last resume.
   val events=usage.queryEvents(maxOf(0L,cursor-3000),now)
   cursor=now
   if(events==null){
    diagnostic="系统暂未返回应用使用记录";handler.postDelayed(this,250);return
   }
   val event=UsageEvents.Event()
   if(waking){
    // Screen suspension is not an app departure. Ignore lockscreen pause/stop
    // events and reconcile with the last resumed app once the device is unlocked.
    var resumed:UsageEvents.Event?=null
    while(events.hasNextEvent()){
     val candidate=UsageEvents.Event()
     events.getNextEvent(candidate)
     if(candidate.eventType==UsageEvents.Event.MOVE_TO_FOREGROUND&&candidate.timeStamp>=wakeAt)resumed=candidate
    }
    pausedAt=0L
    resumed?.let{handleUsageEvent(it)}
    ignoreBackgroundBefore=now
    waking=false
   }else{
    while(events.hasNextEvent()){events.getNextEvent(event);handleUsageEvent(event)}
   }
   // Allow an ordinary in-app activity switch to finish before treating a lone pause as departure.
   if(pausedAt!=0L&&now-pausedAt>=500){leaveForeground();hide()}
   val locked=prefs.getStringSet("locked",emptySet())?:emptySet()
   val pkg=foreground
   when{
    pkg==null->{hide();diagnostic="正在等待系统返回前台应用"}
    pkg==packageName||pkg !in locked->{hide();diagnostic="已识别前台应用：$pkg（未锁定）"}
    pkg==granted->{hide();diagnostic="当前应用已通过验证：$pkg"}
    else->{
     lastLockedApp=pkg
     if(overlay==null){
      if(!Core.ready(materials.tiles())){fail("验证素材不足，应用锁已停止");return}
      show(pkg)
     }
     diagnostic="已请求显示验证窗口：$pkg"
    }
   }
  }catch(e:Exception){fail("应用锁异常："+e.javaClass.simpleName+"："+(e.message?:"无详细信息"),e);return}
  handler.postDelayed(this,250)
 }}
 override fun onCreate(){super.onCreate();usage=getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager;materials=Materials(this)
  val display=(getSystemService(DISPLAY_SERVICE) as DisplayManager).getDisplay(Display.DEFAULT_DISPLAY)
  val windowContext=if(Build.VERSION.SDK_INT>=30&&display!=null)
   createDisplayContext(display).createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,null)
   else this
  overlayContext=ContextThemeWrapper(windowContext,android.R.style.Theme_Material_Light_NoActionBar)
  wm=windowContext.getSystemService(WINDOW_SERVICE) as WindowManager
  val f=IntentFilter().apply{addAction(Intent.ACTION_SCREEN_OFF);addAction(Intent.ACTION_SCREEN_ON);addAction(Intent.ACTION_USER_PRESENT)}
  if(Build.VERSION.SDK_INT>=33)registerReceiver(screenReceiver,f,RECEIVER_NOT_EXPORTED)else registerReceiver(screenReceiver,f)
 }
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  if(intent?.action=="stop"){setEnabled(this,false);diagnostic="用户关闭应用锁";stopSelf();return START_NOT_STICKY}
  val manager=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
  manager.createNotificationChannel(NotificationChannel("lock","应用锁",NotificationManager.IMPORTANCE_LOW))
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
  val stop=PendingIntent.getService(this,1,Intent(this,LockService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
  val n=Notification.Builder(this,"lock").setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("拼图应用锁运行中").setContentText("点击设置或关闭").setContentIntent(open).addAction(Notification.Action.Builder(null,"关闭",stop).build()).setOngoing(true).build()
  if(Build.VERSION.SDK_INT>=34)startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)else startForeground(1,n)
  if(!hasUsage(this)||!Settings.canDrawOverlays(this)){fail("启动失败：缺少应用使用情况或悬浮窗权限");return START_NOT_STICKY}
  diagnostic="正在启动前台应用监听";lastLockedApp=null;captureDiagnostic="尚未创建窗口";publishRunning(true)
  resetForeground();screenOn=(getSystemService(POWER_SERVICE) as PowerManager).isInteractive;handler.removeCallbacks(tick);handler.post(tick);return START_NOT_STICKY
 }
 private fun show(pkg:String){
  val container=ScrollView(overlayContext).apply{setBackgroundColor(android.graphics.Color.WHITE);isFillViewport=true}
  val challenge=ChallengeView(overlayContext,materials,{granted=pkg;hide()},{hide();try{startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}catch(e:Exception){stopSelf()}})
  // ScrollView fills the viewport when content is short; gravity centers the whole challenge.
  // If content exceeds the viewport, retain its natural height and allow scrolling.
  challenge.gravity=Gravity.CENTER_VERTICAL
  container.addView(challenge,FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT))
  val p=WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,PixelFormat.OPAQUE)
  try{wm.addView(container,p)}catch(e:Exception){diagnostic="验证窗口添加失败："+(e.message?:e.javaClass.simpleName);throw e}
  overlay=container;shownFor=pkg
  captureDiagnostic=if(p.flags and WindowManager.LayoutParams.FLAG_SECURE!=0)"本窗口禁止截图" else "本窗口未禁止截图"
 }
 private fun hide(){val view=overlay;overlay=null;shownFor=null;if(view!=null)wm.removeViewImmediate(view)}
 private fun publishRunning(running:Boolean){isRunning=running;sendBroadcast(Intent(STATE_CHANGED).setPackage(packageName))}
 override fun onDestroy(){handler.removeCallbacks(tick);hide();unregisterReceiver(screenReceiver);publishRunning(false);super.onDestroy()}
 override fun onBind(intent:Intent?)=null
 companion object{
  const val STATE_CHANGED="dev.puzzle.applock.LOCK_STATE_CHANGED"
  fun enabled(c:Context)=c.getSharedPreferences("settings",MODE_PRIVATE).getBoolean("lock_enabled",false)
  fun setEnabled(c:Context,value:Boolean){c.getSharedPreferences("settings",MODE_PRIVATE).edit().putBoolean("lock_enabled",value).apply()}
  @Volatile var captureDiagnostic="尚未创建窗口"
   private set
  @Volatile var diagnostic="尚未启动应用锁"
   private set
  @Volatile var lastLockedApp:String?=null
   private set
  @Volatile var isRunning=false
   private set
  fun hasUsage(c:Context):Boolean{val a=c.getSystemService(APP_OPS_SERVICE) as AppOpsManager;return a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),c.packageName)==AppOpsManager.MODE_ALLOWED}}
}
