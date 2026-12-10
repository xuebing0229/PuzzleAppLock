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
 private fun connect(path:String):HttpsURLConnection {
  var url=URL(path)
  repeat(6){
   require(url.protocol=="https"&&(url.host=="api.github.com"||url.host=="github.com"||url.host.endsWith(".githubusercontent.com"))){"更新地址不受信任"}
   val c=(url.openConnection() as HttpsURLConnection).apply{
    instanceFollowRedirects=false;connectTimeout=15000;readTimeout=30000
    setRequestProperty("User-Agent","PuzzleAppLock-Test-Updater/1");setRequestProperty("Cache-Control","no-cache")
    if(url.host=="api.github.com"){setRequestProperty("Accept","application/vnd.github+json");setRequestProperty("X-GitHub-Api-Version","2022-11-28")}
   }
   val code=c.responseCode
   if(code in 300..399){val location=c.getHeaderField("Location");c.disconnect();require(!location.isNullOrBlank()){"更新地址重定向失败"};url=URL(url,location)}
   else if(code in 200..299)return c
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
 private fun check(current:Int):Update?{
  try{val latest=staticManifest();return if(latest.build>current)latest else null}
  catch(staticError:Exception){
   try{return checkApi(current)}
   catch(apiError:Exception){error("更新清单和备用接口均不可用：${staticError.message}；${apiError.message}")}
  }
 }
 private fun checkApi(current:Int):Update?{
  val c=connect("$API/releases?per_page=100")
  val json=try{JSONArray(c.inputStream.bufferedReader().use{it.readText()})}finally{c.disconnect()}
  var best:Update?=null
  for(i in 0 until json.length()){
   val r=json.getJSONObject(i);if(r.optBoolean("draft"))continue
   val m=Regex("^test-android-b(\\d+)-r(\\d+)$").matchEntire(r.optString("tag_name"))?:continue
   val build=m.groupValues[1].toIntOrNull()?:continue
   if(build<=current||build<=(best?.build?:0))continue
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
 private fun download(c:Context,u:Update,progress:(Int)->Unit):File{
  val dir=File(c.filesDir,"updates").apply{mkdirs()}
  val target=File(dir,"PuzzleAppLock-"+u.build+".apk");val part=File(dir,target.name+".part")
  try{
   val connection=connect(u.url)
   val sha=MessageDigest.getInstance("SHA-256");var total=0L
   try{connection.inputStream.use{input->part.outputStream().use{output->
    val buffer=ByteArray(32768);while(true){val n=input.read(buffer);if(n<0)break;total+=n;check(total<=u.size){"更新文件大小不符"};sha.update(buffer,0,n);output.write(buffer,0,n);progress((total*100/u.size).toInt())}
   }}}finally{connection.disconnect()}
   check(total==u.size){"更新下载不完整"}
   val hex=sha.digest().joinToString(""){"%02x".format(it.toInt() and 255)}
   check(hex.equals(u.hash,true)){"更新文件完整性校验失败"}
   if(target.exists())target.delete()
   check(part.renameTo(target)){"无法保存更新文件"}
   return target
  }catch(e:Exception){part.delete();throw e}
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
   a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.packageName)))
   Toast.makeText(a,"请允许安装未知应用，返回后点击安装已下载更新",Toast.LENGTH_LONG).show();return
  }
  a.stopService(Intent(a,LockService::class.java))
  val uri=FileProvider.getUriForFile(a,a.packageName+".updates",f)
  a.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
 }
 fun show(a:Activity){
  val p=LinearLayout(a).apply{orientation=LinearLayout.VERTICAL;setPadding(24,16,24,16)}
  p.addView(TextView(a).apply{text="当前测试构建："+currentBuild(a)})
  val status=TextView(a);val progress=ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal).apply{max=100}
  val checkButton=Button(a).apply{text="检查更新"};val downloadButton=Button(a).apply{text="下载并安装";isEnabled=false}
  p.addView(checkButton);p.addView(status);p.addView(progress);p.addView(downloadButton)
  var info:Update?=null;var downloaded:File?=null;var busy=false
  val dialog=AlertDialog.Builder(a).setTitle("测试版更新").setView(p).setNegativeButton("关闭",null).create()
  dialog.show()
  fun state(v:Boolean){busy=v;dialog.setCancelable(!v);dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isEnabled=!v;checkButton.isEnabled=!v;downloadButton.isEnabled=!v&&info!=null}
  fun report(t:String){if(!a.isFinishing&&!a.isDestroyed)status.text=t}
  checkButton.setOnClickListener{
   info=null;downloaded=null;downloadButton.text="下载并安装";progress.progress=0;state(true);report("正在检查…")
   Thread{try{val latest=check(currentBuild(a));a.runOnUiThread{info=latest;report(if(latest==null)"已经是最新测试版，或暂无已发布的新构建" else "发现测试版 "+latest.build);state(false)}}catch(e:Exception){a.runOnUiThread{report("检查失败："+e.message);state(false)}}}.start()
  }
  downloadButton.setOnClickListener{
   val u=info?:return@setOnClickListener
   downloaded?.let{try{install(a,it,u.build)}catch(e:Exception){report(e.message?:"安装失败")};return@setOnClickListener}
   state(true);report("正在下载…")
   Thread{try{val f=download(a,u){n->a.runOnUiThread{progress.progress=n}}
    a.runOnUiThread{downloaded=f;downloadButton.text="安装已下载更新";state(false);report("下载校验通过");try{install(a,f,u.build)}catch(e:Exception){report(e.message?:"安装失败")}}
   }catch(e:Exception){a.runOnUiThread{report("更新失败："+e.message);state(false)}}}.start()
  }
 }
}
