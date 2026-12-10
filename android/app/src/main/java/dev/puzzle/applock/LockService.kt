package dev.puzzle.applock
import android.app.*
import android.app.usage.*
import android.content.*
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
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
 private lateinit var materials:Materials
 private val prefs by lazy{getSharedPreferences("settings",MODE_PRIVATE)}
 private var cursor=0L
 private var foreground:String?=null
 private var granted:String?=null
 private var shownFor:String?=null
 private var overlay:View?=null
 private var screenOn=true
 private var lastPermissionCheck=0L
 private val screenReceiver=object:BroadcastReceiver(){override fun onReceive(c:Context,i:Intent){when(i.action){
  Intent.ACTION_SCREEN_OFF->{screenOn=false;granted=null;hide();handler.removeCallbacks(tick)}
  Intent.ACTION_SCREEN_ON,Intent.ACTION_USER_PRESENT->{screenOn=true;cursor=System.currentTimeMillis()-60_000;foreground=null;handler.removeCallbacks(tick);handler.post(tick)}
 }}}
 private val tick=object:Runnable{override fun run(){
  if(!screenOn)return
  try{
   val now=System.currentTimeMillis()
   if(now-lastPermissionCheck>=5000){lastPermissionCheck=now;if(!hasUsage(this@LockService)||!Settings.canDrawOverlays(this@LockService)){stopSelf();return}}
   if(now<cursor)cursor=now-60_000
   val events=usage.queryEvents(cursor,now);val event=UsageEvents.Event()
   var latest:String?=null
   while(events.hasNextEvent()){events.getNextEvent(event);cursor=maxOf(cursor,event.timeStamp);if(event.eventType==UsageEvents.Event.MOVE_TO_FOREGROUND)latest=event.packageName}
   if(latest!=null&&latest!=foreground){foreground=latest;if(granted!=latest)granted=null;if(shownFor!=latest)hide()}
   val locked=prefs.getStringSet("locked",emptySet())?:emptySet()
   val pkg=foreground
   if(pkg==null||pkg==packageName||pkg !in locked||pkg==granted)hide()
   else if(overlay==null&&Core.ready(materials.tiles()))show(pkg)
  }catch(e:Exception){hide();stopSelf();return}
  handler.postDelayed(this,250)
 }}
 override fun onCreate(){super.onCreate();usage=getSystemService(USAGE_STATS_SERVICE) as UsageStatsManager;wm=getSystemService(WINDOW_SERVICE) as WindowManager;materials=Materials(this)
  val f=IntentFilter().apply{addAction(Intent.ACTION_SCREEN_OFF);addAction(Intent.ACTION_SCREEN_ON);addAction(Intent.ACTION_USER_PRESENT)}
  if(Build.VERSION.SDK_INT>=33)registerReceiver(screenReceiver,f,RECEIVER_NOT_EXPORTED)else registerReceiver(screenReceiver,f)
 }
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  if(intent?.action=="stop"){stopSelf();return START_NOT_STICKY}
  val manager=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
  manager.createNotificationChannel(NotificationChannel("lock","应用锁",NotificationManager.IMPORTANCE_LOW))
  val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
  val stop=PendingIntent.getService(this,1,Intent(this,LockService::class.java).setAction("stop"),PendingIntent.FLAG_IMMUTABLE)
  val n=Notification.Builder(this,"lock").setSmallIcon(android.R.drawable.ic_lock_lock).setContentTitle("拼图应用锁运行中").setContentText("点击设置或关闭").setContentIntent(open).addAction(Notification.Action.Builder(null,"关闭",stop).build()).setOngoing(true).build()
  if(Build.VERSION.SDK_INT>=34)startForeground(1,n,ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)else startForeground(1,n)
  if(!hasUsage(this)||!Settings.canDrawOverlays(this)){stopSelf();return START_NOT_STICKY}
  publishRunning(true)
  cursor=System.currentTimeMillis()-60_000;screenOn=(getSystemService(POWER_SERVICE) as PowerManager).isInteractive;handler.removeCallbacks(tick);handler.post(tick);return START_NOT_STICKY
 }
 private fun show(pkg:String){
  val container=ScrollView(this).apply{setBackgroundColor(android.graphics.Color.WHITE);isFillViewport=true}
  container.addView(ChallengeView(this,materials,{granted=pkg;hide()},{hide();try{startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))}catch(e:Exception){stopSelf()}}))
  val p=WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_SECURE,PixelFormat.OPAQUE)
  wm.addView(container,p);overlay=container;shownFor=pkg
 }
 private fun hide(){overlay?.let{wm.removeView(it)};overlay=null;shownFor=null}
 private fun publishRunning(running:Boolean){isRunning=running;sendBroadcast(Intent(STATE_CHANGED).setPackage(packageName))}
 override fun onDestroy(){handler.removeCallbacks(tick);hide();unregisterReceiver(screenReceiver);publishRunning(false);super.onDestroy()}
 override fun onBind(intent:Intent?)=null
 companion object{
  const val STATE_CHANGED="dev.puzzle.applock.LOCK_STATE_CHANGED"
  @Volatile var isRunning=false
   private set
  fun hasUsage(c:Context):Boolean{val a=c.getSystemService(APP_OPS_SERVICE) as AppOpsManager;return a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,android.os.Process.myUid(),c.packageName)==AppOpsManager.MODE_ALLOWED}}
}
