package dev.puzzle.applock
import android.Manifest
import android.app.*
import android.app.usage.UsageStatsManager
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
import android.os.*
import android.provider.Settings
import android.widget.*
import android.view.ViewGroup
class MainActivity:Activity(){
 private lateinit var materials:Materials
 private lateinit var panel:LinearLayout
 private lateinit var summary:TextView
 private val prefs by lazy{getSharedPreferences("settings",MODE_PRIVATE)}
 private var importing=-1
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);materials=Materials(this)
  panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(24,24,24,24)}
  setContentView(ScrollView(this).apply{addView(panel)})
  heading("验证素材");summary=TextView(this);panel.addView(summary)
  listOf("人像","小物","固定素材").forEachIndexed{i,name->button("导入"+name){importing=i;startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply{type="image/*";addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)},100+i)}}
  button("清空素材"){AlertDialog.Builder(this).setMessage("确定清空所有素材？").setNegativeButton("取消",null).setPositiveButton("清空"){_,_->stopService(Intent(this,LockService::class.java));materials.clear();refresh()}.show()}
  button("预览验证"){try{val dialog=Dialog(this);dialog.setContentView(ChallengeView(this,materials,{dialog.dismiss();toast("验证通过")},{dialog.dismiss()}));dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);dialog.show();dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT)}catch(e:Exception){toast(e.message?:"无法出题")}}
  heading("选择锁定应用")
  val own=packageName
  val homes=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0).map{it.activityInfo.packageName}.toSet()
  val apps=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0).distinctBy{it.activityInfo.packageName}.filter{val p=it.activityInfo.packageName;p!=own&&p !in homes&&p!="com.android.settings"&&!p.contains("packageinstaller")&&!p.contains("permissioncontroller")}.sortedBy{it.loadLabel(packageManager).toString()}
  apps.forEach{info->val p=info.activityInfo.packageName;panel.addView(CheckBox(this).apply{text=info.loadLabel(packageManager).toString();isChecked=p in selected();setOnCheckedChangeListener{_,on->val s=selected().toMutableSet();if(on)s.add(p)else s.remove(p);prefs.edit().putStringSet("locked",s).apply()}})}
  heading("测试版更新")
  button("检查更新 · "+TestUpdater.currentBuild(this)){TestUpdater.show(this)}
  heading("应用锁控制")
  button("授权应用使用情况"){startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}
  button("授权悬浮窗"){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")))}
  button("开启应用锁"){if(materials.tiles().size<9||selected().isEmpty()){toast("请先导入至少9个图块并选择应用");return@button};if(!LockService.hasUsage(this)||!Settings.canDrawOverlays(this)){toast("请先授予使用情况访问和悬浮窗权限");return@button}
   if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),1)
   else startLock()}
  button("关闭应用锁"){stopService(Intent(this,LockService::class.java));toast("应用锁已关闭")}
  refresh()
 }
 private fun selected()=prefs.getStringSet("locked",emptySet())?:emptySet()
 private fun heading(t:String){panel.addView(TextView(this).apply{text=t;textSize=22f;setPadding(0,20,0,6)})}
 private fun button(t:String,f:()->Unit){panel.addView(Button(this).apply{text=t;setOnClickListener{f()}})}
 private fun toast(t:String)=Toast.makeText(this,t,Toast.LENGTH_SHORT).show()
 private fun refresh(){val t=materials.tiles();summary.text="人像碎片 ${t.count{it.category==0}} · 小物 ${t.count{it.category==1}} · 固定素材 ${t.count{it.category==2}}"}
 private fun startLock(){try{startForegroundService(Intent(this,LockService::class.java));toast("应用锁已启动")}catch(e:Exception){toast("启动失败：${e.message}")}}
 override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==1)startLock()}
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode !in 100..102||resultCode!=RESULT_OK||data==null)return
  val uris=if(data.clipData!=null)(0 until data.clipData!!.itemCount).map{data.clipData!!.getItemAt(it).uri}else listOfNotNull(data.data)
  val c=requestCode-100
  Thread{var errors=0;uris.forEach{try{materials.import(it,c)}catch(e:Exception){errors++}};runOnUiThread{refresh();toast("导入完成，成功 ${uris.size-errors}，失败 $errors")}}.start()
 }
}
