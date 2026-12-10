package dev.puzzle.applock
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.os.Build
import android.widget.*
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import java.security.MessageDigest
internal object TestUpdater {
 private const val MANIFEST="https://raw.githubusercontent.com/xuebing0229/PuzzleAppLock/update-manifest/latest.json"
 private const val API="https://api.github.com/repos/xuebing0229/PuzzleAppLock"
 private data class Update(val build:Int,val url:String,val size:Long,val hash:String)
 @Suppress("DEPRECATION")
 fun currentBuild(c:Context)=c.packageManager.getPackageInfo(c.packageName,0).versionCode
 private fun connect(path:String,offset:Long=0):HttpsURLConnection {
  var url=URL(path)
  repeat(6){
   require(url.protocol=="https"&&(url.host=="api.github.com"||url.host=="github.com"||url.host.endsWith(".githubusercontent.com"))){"更新地址不受信任"}
   val c=(url.openConnection() as HttpsURLConnection).apply{
    instanceFollowRedirects=false;connectTimeout=12000;readTimeout=12000;useCaches=false
    if(offset>0)setRequestProperty("Range","bytes="+offset+"-")
    setRequestProperty("User-Agent","PuzzleAppLock-Test-Updater/1");setRequestProperty("Cache-Control","no-cache")
    if(url.host=="api.github.com"){setRequestProperty("Accept","application/vnd.github+json");setRequestProperty("X-GitHub-Api-Version","2022-11-28")}
   }
   val code=c.responseCode
   if(code in 300..399){val location=c.getHeaderField("Location");c.disconnect();require(!location.isNullOrBlank()){"更新地址重定向失败"};url=URL(url,location)}
   else if(code in 200..299||code==416&&offset>0)return c
   else{val limited=c.getHeaderField("X-RateLimit-Remaining")=="0";c.disconnect();error(if(limited)"GitHub 查询额度暂时耗尽" else "更新服务返回 HTTP $code，请检查网络连接")}
  }
  error("更新地址重定向过多")
 }
 private fun staticManifest():Update{
  val c=connect(MANIFEST)
  val json=try{JSONObject(c.inputStream.bufferedReader().use{it.readText()})}finally{c.disconnect()}
  require(json.getInt("schema")==1&&json.getString("channel")=="test"){"更新清单格式错误"}
  val build=json.getInt("build");require(build>0){"更新版本号错误"}
  val a=json.getJSONObject("android")
  val tag=a.getString("tag")
  val m=Regex("^test-android-b(\\d+)-r(\\d+)$").matchEntire(tag)?:error("更新标签错误")
  val name="PuzzleAppLock-Android-test-"+m.groupValues[2]+".apk"
  val url="https://github.com/xuebing0229/PuzzleAppLock/releases/download/$tag/$name"
  val hash=a.getString("sha256");val size=a.getLong("size_bytes")
  require(m.groupValues[1].toInt()==build&&a.getString("name")==name&&a.getString("download_url")==url&&Regex("^[0-9a-fA-F]{64}$").matches(hash)&&size in 1L..50L*1024*1024){"更新清单校验失败"}
  return Update(build,url,size,hash)
 }
 private fun check():Update?{
  try{val latest=staticManifest();return latest}
  catch(staticError:Exception){
   try{return checkApi()}
   catch(apiError:Exception){error("更新清单和备用接口均不可用：${staticError.message}；${apiError.message}")}
  }
 }
 private fun checkApi():Update?{
  val c=connect("$API/releases?per_page=100")
  val json=try{JSONArray(c.inputStream.bufferedReader().use{it.readText()})}finally{c.disconnect()}
  var best:Update?=null
  for(i in 0 until json.length()){
   val r=json.getJSONObject(i);if(r.optBoolean("draft"))continue
   val m=Regex("^test-android-b(\\d+)-r(\\d+)$").matchEntire(r.optString("tag_name"))?:continue
   val build=m.groupValues[1].toIntOrNull()?:continue
   if(build<=(best?.build?:0))continue
   val assets=r.getJSONArray("assets")
   for(j in 0 until assets.length()){
    val a=assets.getJSONObject(j);if(a.optString("name")!="PuzzleAppLock-Android-test-"+m.groupValues[2]+".apk")continue
    val digest=a.optString("digest");if(!Regex("^sha256:[0-9a-fA-F]{64}$").matches(digest))continue
    val size=a.optLong("size");if(size<=0||size>50L*1024*1024)continue
    best=Update(build,"https://github.com/xuebing0229/PuzzleAppLock/releases/download/"+r.optString("tag_name")+"/"+a.optString("name"),size,digest.substring(7))
   }
  }
  return best
 }
 private fun target(c:Context,u:Update)=File(File(c.filesDir,"updates").apply{mkdirs()},"PuzzleAppLock-"+u.build+".apk")
 private fun partial(c:Context,u:Update)=File(target(c,u).path+".part")
 private fun valid(file:File,u:Update):Boolean{
  if(!file.isFile||file.length()!=u.size)return false
  val sha=MessageDigest.getInstance("SHA-256")
  file.inputStream().use{input->val b=ByteArray(32768);while(true){val n=input.read(b);if(n<0)break;sha.update(b,0,n)}}
  return sha.digest().joinToString(""){"%02x".format(it.toInt() and 255)}.equals(u.hash,true)
 }
 // Guild updater: persistent .part, Range, pause and verified install.
 private fun download(c:Context,u:Update,progress:(Long)->Unit):File?{
  val target=target(c,u);val part=partial(c,u)
  if(valid(target,u)){progress(u.size);return target}
  target.delete()
  target.parentFile?.listFiles()?.filter{it!=target&&it!=part&&it.name.matches(Regex("PuzzleAppLock-\\d+\\.apk(\\.part)?"))}?.forEach{it.delete()}
  var offset=part.length()
  if(offset>u.size){part.delete();offset=0}
  if(offset<u.size){
   val connection=connect(u.url,offset)
   try{
    val code=connection.responseCode
    if(code==416){part.delete();error("服务器拒绝当前断点，请重新下载")}
    val append=offset>0&&code==206
    if(append){
     if(connection.getHeaderField("Content-Range")!="bytes "+offset+"-"+(u.size-1)+"/"+u.size){part.delete();error("下载断点不匹配，请重新下载")}
    }else{check(code==200){"下载响应无效"};offset=0}
    var total=offset
    java.io.FileOutputStream(part,append).use{output->connection.inputStream.use{input->
     val buffer=ByteArray(32768);progress(total)
     while(!pauseRequested){
      val n=input.read(buffer);if(n<0)break
      total+=n
      check(total<=u.size){"更新文件大小不符"}
      output.write(buffer,0,n);progress(total)
     }
    }}
    if(pauseRequested)return null
    check(total==u.size){"更新下载提前结束，已保留断点"}
   }finally{connection.disconnect()}
  }
  if(!valid(part,u)){part.delete();error("更新包完整性校验失败，请重新下载")}
  check(part.renameTo(target)){"无法保存更新文件"}
  progress(u.size);return target
 }
 @Suppress("DEPRECATION")
 private fun verifyApk(c:Context,file:File,expectedBuild:Int){
  val pm=c.packageManager
  val flags=if(Build.VERSION.SDK_INT>=28)PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
  val installed=pm.getPackageInfo(c.packageName,flags)
  val incoming=pm.getPackageArchiveInfo(file.path,flags)?:error("无法读取安装包")
  check(incoming.packageName==c.packageName&&incoming.versionCode==expectedBuild&&incoming.versionCode>installed.versionCode){"安装包身份或版本不匹配"}
  val old=if(Build.VERSION.SDK_INT>=28)installed.signingInfo?.apkContentsSigners else installed.signatures
  val next=if(Build.VERSION.SDK_INT>=28)incoming.signingInfo?.apkContentsSigners else incoming.signatures
  check(old!=null&&next!=null&&old.toSet()==next.toSet()){"新旧测试版签名不同，不能覆盖安装。请使用固定签名构建；不要直接卸载有素材的旧版。"}
 }
 private fun install(a:Activity,f:File,build:Int){
  verifyApk(a,f,build)
  if(!a.packageManager.canRequestPackageInstalls()){
   pendingInstall=true
   status="请允许安装未知应用；返回后会自动继续安装";notifyView()
   a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.packageName)));return
  }
  pendingInstall=false
  a.stopService(Intent(a,LockService::class.java))
  val uri=FileProvider.getUriForFile(a,a.packageName+".updates",f)
  a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
  status="下载完成，已打开安装页面";notifyView()
 }
 // Application-lifetime session, adapted from Guild BetaUpdateSession.
 private val main=android.os.Handler(android.os.Looper.getMainLooper())
 private var activity=java.lang.ref.WeakReference<Activity>(null)
 private var render:(()->Unit)?=null
 private var latest:Update?=null
 private var busy=false
 private var downloading=false
 private var paused=false
 private var installReady=false
 @Volatile private var pauseRequested=false
 private var pendingInstall=false
 private var received=0L
 private var status="尚未检查"
 private fun notifyView(){render?.invoke()}
 private fun bytes(n:Long)=if(n>=1048576)String.format(java.util.Locale.ROOT,"%.1f MB",n/1048576.0) else if(n>=1024)""+Math.round(n/1024.0)+" KB" else "$n B"
 private fun checkForUpdate(c:Context){
  if(busy||pendingInstall)return
  busy=true;status="正在检查…";notifyView()
  Thread{
   try{
    val u=check()?:error("尚未找到已发布的测试版")
    val newer=u.build>currentBuild(c)
    val ready=newer&&valid(target(c,u),u)
    val count=if(newer)if(ready)u.size else partial(c,u).length().coerceAtMost(u.size) else 0L
    main.post{
     latest=u;received=count;installReady=ready;paused=newer&&!ready&&count>0
     status=when{ready->"更新包已下载，点击安装";paused->"发现未完成下载，可继续下载";newer->"发现新的测试版";else->"已经是最新测试版"}
     busy=false;notifyView()
    }
   }catch(e:Exception){main.post{latest=null;paused=false;installReady=false;busy=false;status="检查失败："+e.message;notifyView()}}
  }.start()
 }
 private fun startDownload(c:Context){
  val u=latest?:return
  if(busy||u.build<=currentBuild(c))return
  val wasReady=installReady
  busy=true;downloading=!wasReady;pauseRequested=false;paused=false
  status=if(wasReady)"正在打开安装页面…" else "正在下载新版…";notifyView()
  Thread{
   try{
    val file=download(c,u){n->main.post{received=n;notifyView()}}
    main.post{
     busy=false;downloading=false;pauseRequested=false
     if(file==null){paused=true;status="已暂停，可继续下载";notifyView()}
     else {
      installReady=true;received=u.size;status="下载完成，正在准备更新…";notifyView()
      val a=activity.get()
      if(a!=null&&!a.isDestroyed&&!a.isFinishing&&foreground)try{install(a,file,u.build)}catch(e:Exception){status="安装未完成："+e.message;notifyView()}
      else{status="更新包已下载，点击安装";notifyView()}
     }
    }
   }catch(e:Exception){main.post{
    busy=false;downloading=false;pauseRequested=false;received=partial(c,u).length();paused=received>0;installReady=false
    status=if(paused)"下载中断，已保留断点，点击继续下载："+e.message else "更新失败："+e.message
    notifyView()
   }}
  }.start()
 }
 private var foreground=false
 fun onResume(a:Activity){
  activity=java.lang.ref.WeakReference(a);foreground=true
  val u=latest
  if(pendingInstall&&u!=null&&a.packageManager.canRequestPackageInstalls()){
   try{install(a,target(a,u),u.build)}catch(e:Exception){pendingInstall=false;status="安装未完成："+e.message;notifyView()}
  }
 }
 fun onPause(){foreground=false}
 fun detach(a:Activity){if(activity.get()===a){activity.clear();render=null}}
 fun refresh(a:Activity){activity=java.lang.ref.WeakReference(a);checkForUpdate(a.applicationContext)}
 fun card(a:Activity):LinearLayout{
  activity=java.lang.ref.WeakReference(a)
  fun dp(n:Int)=(n*a.resources.displayMetrics.density+0.5f).toInt()
  fun label(t:String)=TextView(a).apply{text=t;textSize=15f;setTextColor(0xff202522.toInt())}
  fun bg(color:Int,r:Int)=android.graphics.drawable.GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
  val p=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(16),dp(16),dp(16));background=bg(android.graphics.Color.WHITE,18)}
  p.addView(label("应用更新").apply{textSize=20f;setTypeface(null,android.graphics.Typeface.BOLD);setPadding(0,0,0,dp(12))})
  p.addView(label("当前：0.1."+currentBuild(a)+" ("+currentBuild(a)+")"))
  val version=label("");p.addView(version,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(6)})
  val statusView=label("").apply{setTextColor(0xff666d69.toInt())};p.addView(statusView,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(10)})
  val progress=ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal).apply{max=100;progressTintList=android.content.res.ColorStateList.valueOf(0xff238254.toInt())}
  p.addView(progress,LinearLayout.LayoutParams(-1,dp(8)).apply{topMargin=dp(12)})
  val detail=label("");p.addView(detail)
  val button=Button(a).apply{isAllCaps=false;textSize=16f}
  p.addView(button,LinearLayout.LayoutParams(-1,dp(48)).apply{topMargin=dp(16)})
  render={
   val u=latest;val has=u!=null&&u.build>currentBuild(a)
   version.text=if(u==null)"最新：尚未获取" else "最新：0.1."+u.build+" ("+u.build+")"
   statusView.text=status
   val show=downloading||paused
   progress.visibility=if(show)android.view.View.VISIBLE else android.view.View.GONE
   detail.visibility=progress.visibility
   val percent=if(u==null)0 else (received*100/u.size).toInt().coerceIn(0,100)
   progress.progress=percent;detail.text="$percent% · "+bytes(received)+" / "+bytes(u?.size?:0)
   button.text=when{downloading->if(pauseRequested)"正在暂停…" else "暂停下载";busy->"检查中…";has&&installReady->"安装已下载版本";has&&paused->"继续下载";has->"下载并更新";else->"检查更新"}
   button.isEnabled=if(downloading)!pauseRequested else !busy
   button.background=bg(if(has)0xff238254.toInt() else 0xffe6f2e9.toInt(),24)
   button.setTextColor(if(has)android.graphics.Color.WHITE else 0xff238254.toInt())
  }
  button.setOnClickListener{
   if(downloading){pauseRequested=true;status="正在暂停…";notifyView()}
   else if(latest?.let{it.build>currentBuild(a)}==true)startDownload(a.applicationContext)
   else checkForUpdate(a.applicationContext)
  }
  notifyView();return p
 }
}
