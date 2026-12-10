package dev.puzzle.applock

import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.content.*
import android.content.pm.ResolveInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.*
import android.os.ext.SdkExtensions
import android.provider.MediaStore
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.text.Collator

class MainActivity:Activity(){
 private lateinit var materials:Materials
 private lateinit var root:LinearLayout
 private lateinit var content:FrameLayout
 private lateinit var summary:TextView
 private lateinit var selectedCount:TextView
 private lateinit var search:EditText
 private lateinit var list:ListView
 private lateinit var appAdapter:AppAdapter
 private lateinit var masterSwitch:Switch
 private lateinit var masterLabel:TextView
 private lateinit var usageButton:Button
 private lateinit var overlayButton:Button
 private lateinit var batteryButton:Button
 private val pages=mutableMapOf<String,View>()
 private val nav=mutableMapOf<String,TextView>()
 private val prefs by lazy{getSharedPreferences("settings",MODE_PRIVATE)}
 private var currentPage="应用"
 private var syncingSwitch=false
 private var importBusy=false
 private val importButtons=mutableListOf<Button>()
 private var permissionDialog:AlertDialog?=null
 private val prompted=mutableSetOf<String>()
 private val green=0xff238254.toInt()
 private val ink=0xff202522.toInt()
 private val muted=0xff666d69.toInt()
 private val surface=0xfff5f6f5.toInt()
 private val serviceState=object:BroadcastReceiver(){
  override fun onReceive(context:Context,intent:Intent){refreshSettings()}
 }

 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  materials=Materials(this)
  savedInstanceState?.getStringArrayList("prompted")?.let{prompted.addAll(it)}
  root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setBackgroundColor(surface)}
  content=FrameLayout(this)
  root.addView(content,LinearLayout.LayoutParams(-1,0,1f))
  val navigation=LinearLayout(this).apply{
   orientation=LinearLayout.HORIZONTAL;setPadding(dp(12),dp(8),dp(12),dp(8));setBackgroundColor(Color.WHITE)
   elevation=dp(3).toFloat()
  }
  val tabs=if(BuildConfig.TEST_TOOLS)listOf("应用","设置","测试") else listOf("应用","设置")
  tabs.forEach{tab->
   val item=TextView(this).apply{
    text=tab;textSize=16f;gravity=Gravity.CENTER;setTypeface(null,Typeface.BOLD)
    setOnClickListener{showPage(tab)}
   }
   nav[tab]=item
   navigation.addView(item,LinearLayout.LayoutParams(0,dp(48),1f).apply{setMargins(dp(4),0,dp(4),0)})
  }
  root.addView(navigation,LinearLayout.LayoutParams(-1,-2))
  setContentView(root)
  WindowInsetsControllerCompat(window,root).apply{isAppearanceLightStatusBars=true;isAppearanceLightNavigationBars=true}
  ViewCompat.setOnApplyWindowInsetsListener(root){view,insets->
   val bars=insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
   val keyboard=insets.getInsets(WindowInsetsCompat.Type.ime())
   view.setPadding(bars.left,bars.top,bars.right,maxOf(bars.bottom,keyboard.bottom));insets
  }
  ViewCompat.requestApplyInsets(root)
  ContextCompat.registerReceiver(this,serviceState,IntentFilter(LockService.STATE_CHANGED),ContextCompat.RECEIVER_NOT_EXPORTED)
  val restored=savedInstanceState?.getString("page")
  showPage(if(restored!=null&&restored in tabs)restored else "应用")
  if(::search.isInitialized)search.setText(savedInstanceState?.getString("query").orEmpty())
 }
 override fun onSaveInstanceState(outState:Bundle){
  super.onSaveInstanceState(outState)
  outState.putString("page",currentPage);outState.putStringArrayList("prompted",ArrayList(prompted))
  if(::search.isInitialized)outState.putString("query",search.text.toString())
 }
 override fun onResume(){
  super.onResume()
  TestUpdater.onResume(this)
  restoreLockIfEnabled()
  refreshSettings()
  if(::root.isInitialized)root.post{guidePermissions()}
 }
 override fun onPause(){TestUpdater.onPause();super.onPause()}
 override fun onDestroy(){
  permissionDialog?.dismiss()
  unregisterReceiver(serviceState)
  TestUpdater.detach(this)
  super.onDestroy()
 }

 private fun showPage(name:String){
  if(name!="应用"&&::search.isInitialized){
   search.clearFocus()
   (getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken,0)
  }
  val page=pages.getOrPut(name){when(name){
   "应用"->applicationsPage()
   "设置"->settingsPage()
   else->testPage()
  }}
  if(content.getChildAt(0)!==page){content.removeAllViews();content.addView(page,FrameLayout.LayoutParams(-1,-1))}
  val enteringTest=name=="测试"&&currentPage!="测试"
  currentPage=name
  if(enteringTest)TestUpdater.refresh(this)
  nav.forEach{(key,item)->
   val active=key==name
   item.isSelected=active;item.setTextColor(if(active)green else muted)
   item.background=rounded(if(active)0xffe6f2e9.toInt() else Color.TRANSPARENT,24)
  }
  refreshSettings()
  refreshMaterials()
 }

 private fun applicationsPage():View{
  val panel=pagePanel()
  panel.addView(title("应用锁"))
  selectedCount=label("")
  panel.addView(selectedCount,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(12)})
  search=EditText(this).apply{
   hint="搜索应用";textSize=16f;isSingleLine=true;setPadding(dp(16),0,dp(16),0)
   inputType=android.text.InputType.TYPE_CLASS_TEXT
   imeOptions=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
   background=rounded(Color.WHITE,14);setTextColor(ink);setHintTextColor(muted)
  }
  panel.addView(search,LinearLayout.LayoutParams(-1,dp(48)).apply{bottomMargin=dp(12)})
  val homes=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),0).map{it.activityInfo.packageName}.toSet()
  val all=packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),0)
   .distinctBy{it.activityInfo.packageName}
   .filter{val p=it.activityInfo.packageName;p!=packageName&&p !in homes&&p!="com.android.settings"&&!p.contains("packageinstaller")&&!p.contains("permissioncontroller")}
   .map{AppEntry(it.activityInfo.packageName,it.loadLabel(packageManager).toString(),it)}
   .sortedWith(Comparator{a,b->Collator.getInstance().compare(a.label,b.label)})
  appAdapter=AppAdapter(all)
  val empty=label("没有找到匹配的应用").apply{gravity=Gravity.CENTER;visibility=View.GONE}
  val results=FrameLayout(this).apply{background=rounded(Color.WHITE,18);clipToOutline=true}
  list=ListView(this).apply{
   adapter=appAdapter;divider=null;dividerHeight=0;isVerticalScrollBarEnabled=true
  }
  results.addView(list,FrameLayout.LayoutParams(-1,-1))
  results.addView(empty,FrameLayout.LayoutParams(-1,-1))
  list.emptyView=empty
  panel.addView(results,LinearLayout.LayoutParams(-1,0,1f))
  search.addTextChangedListener(object:TextWatcher{
   override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
   override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){appAdapter.filter(s.toString())}
   override fun afterTextChanged(s:Editable?){}
  })
  updateCount()
  return panel
 }

 private data class AppEntry(val id:String,val label:String,val info:ResolveInfo)
 private inner class AppAdapter(private val all:List<AppEntry>):BaseAdapter(){
  private fun selectedFirst(entries:List<AppEntry>):List<AppEntry>{
   val locked=selected()
   val (enabled,disabled)=entries.partition{it.id in locked}
   return enabled+disabled
  }
  private var visible=selectedFirst(all)
  fun filter(query:String){
   val q=query.trim()
   visible=selectedFirst(if(q.isEmpty())all else all.filter{it.label.contains(q,true)||it.id.contains(q,true)})
   notifyDataSetChanged()
  }
  override fun getCount()=visible.size
  override fun getItem(position:Int)=visible[position]
  override fun getItemId(position:Int)=position.toLong()
  override fun getView(position:Int,convertView:View?,parent:ViewGroup?):View{
   val row=convertView as? AppRow ?: AppRow()
   row.bind(getItem(position))
   return row
  }
 }
 private inner class AppRow:LinearLayout(this@MainActivity){
  private val icon=ImageView(this@MainActivity).apply{scaleType=ImageView.ScaleType.FIT_CENTER;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO}
  private val name=TextView(this@MainActivity).apply{textSize=17f;setTextColor(ink);maxLines=2}
  private val toggle=newSwitch()
  init{
   orientation=HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(16),0,dp(16),0)
   minimumHeight=dp(72)
   addView(icon,LayoutParams(dp(44),dp(44)).apply{rightMargin=dp(14)})
   addView(name,LayoutParams(0,-2,1f))
   addView(toggle,LayoutParams(-2,dp(52)))
  }
  fun bind(entry:AppEntry){
   toggle.setOnCheckedChangeListener(null)
   name.text=entry.label
   icon.setImageDrawable(entry.info.loadIcon(packageManager))
   toggle.contentDescription="锁定"+entry.label
   toggle.isChecked=entry.id in selected()
   toggle.setOnCheckedChangeListener{_,on->
    val set=selected().toMutableSet()
    if(on)set.add(entry.id)else set.remove(entry.id)
    prefs.edit().putStringSet("locked",set).apply()
    updateCount()
    appAdapter.filter(search.text.toString())
   }
   setOnClickListener{toggle.isChecked=!toggle.isChecked}
  }
 }
 private fun updateCount(){if(::selectedCount.isInitialized)selectedCount.text="已选择 ${selected().size} 个应用"}

 private fun settingsPage():View{
  val panel=pagePanel()
  panel.addView(title("设置"))
  val master=LinearLayout(this).apply{
   orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL;background=rounded(Color.WHITE,18)
   setPadding(dp(16),dp(12),dp(16),dp(12));minimumHeight=dp(74)
  }
  masterLabel=TextView(this).apply{text="启用应用锁";textSize=18f;setTextColor(ink)}
  master.addView(masterLabel,LinearLayout.LayoutParams(0,-2,1f))
  masterSwitch=newSwitch().apply{contentDescription="一键开启或关闭全部应用锁"}
  master.addView(masterSwitch,LinearLayout.LayoutParams(-2,dp(52)))
  panel.addView(master,LinearLayout.LayoutParams(-1,-2).apply{bottomMargin=dp(12)})
  masterSwitch.setOnCheckedChangeListener{_,on->
   if(syncingSwitch)return@setOnCheckedChangeListener
   if(on)requestStartLock()else{
    LockService.setEnabled(this,false)
    stopService(Intent(this,LockService::class.java))
    refreshSettings()
    toast("应用锁已关闭")
   }
  }
  usageButton=button(panel,"授权应用使用情况"){openPermission("usage")}
  overlayButton=button(panel,"授权悬浮窗"){openPermission("overlay")}
  batteryButton=button(panel,"后台运行设置"){showBatteryGuide()}
  refreshSettings()
  return ScrollView(this).apply{isFillViewport=true;addView(panel)}
 }
 private fun refreshSettings(){
  if(::masterSwitch.isInitialized){
   syncingSwitch=true
   val enabled=LockService.enabled(this)
   masterSwitch.isChecked=enabled
   masterLabel.text=if(enabled&&!LockService.isRunning)"启用应用锁（未运行）" else "启用应用锁"
   syncingSwitch=false
  }
  if(::usageButton.isInitialized)usageButton.text=if(LockService.hasUsage(this))"应用使用情况 · 已授权" else "授权应用使用情况"
  if(::overlayButton.isInitialized)overlayButton.text=if(Settings.canDrawOverlays(this))"悬浮窗 · 已授权" else "授权悬浮窗"
  if(::batteryButton.isInitialized)batteryButton.text=if(ignoresBatteryOptimization())"后台运行 · 已关闭系统电池优化" else "后台运行 · 建议关闭智能省电"
 }
 private fun requestStartLock(){
  if(!Core.ready(materials.tiles())||selected().isEmpty()){
   refreshSettings();toast("请先导入至少1张人像和2张小物，并选择应用");return
  }
  LockService.setEnabled(this,true)
  if(!LockService.hasUsage(this)||!Settings.canDrawOverlays(this)){
   refreshSettings();prompted.clear();guidePermissions();return
  }
  startLock()
 }
 private fun restoreLockIfEnabled(){
  if(!LockService.enabled(this)||LockService.isRunning)return
  if(selected().isEmpty()||!Core.ready(materials.tiles()))return
  if(!LockService.hasUsage(this)||!Settings.canDrawOverlays(this))return
  startLock()
 }
 private fun startLock(){
  if(!LockService.hasUsage(this)||!Settings.canDrawOverlays(this)){
   refreshSettings();toast("请先完成授权");return
  }
  try{startForegroundService(Intent(this,LockService::class.java))}
  catch(e:Exception){refreshSettings();toast("启动应用锁失败")}
 }

 private fun guidePermissions(){
  if(isFinishing||isDestroyed||permissionDialog?.isShowing==true)return
  val kind=when{
   !LockService.hasUsage(this)&&"usage" !in prompted->"usage"
   !Settings.canDrawOverlays(this)&&"overlay" !in prompted->"overlay"
   LockService.hasUsage(this)&&Settings.canDrawOverlays(this)&&!ignoresBatteryOptimization()&&!prefs.getBoolean("battery_guide_shown",false)->"battery"
   else->return
  }
  if(kind=="battery"){showBatteryGuide();return}
  prompted.add(kind)
  val usage=kind=="usage"
  permissionDialog=AlertDialog.Builder(this)
   .setTitle(if(usage)"授权应用使用情况" else "授权悬浮窗")
   .setMessage(if(usage)"应用锁需要此权限判断你打开了哪个应用。请在系统设置中开启拼图应用锁的使用情况访问权限。" else "应用锁需要此权限在选中的应用上显示验证界面。请在系统设置中允许显示在其他应用上层。")
   .setNegativeButton("稍后"){_,_->root.post{guidePermissions()}}
   .setPositiveButton("去授权"){_,_->openPermission(kind)}
   .setOnCancelListener{root.post{guidePermissions()}}
   .create().apply{show()}
 }
 private fun ignoresBatteryOptimization()=(getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
 private fun showBatteryGuide(){
  if(isFinishing||isDestroyed||permissionDialog?.isShowing==true)return
  prefs.edit().putBoolean("battery_guide_shown",true).apply()
  permissionDialog=AlertDialog.Builder(this)
   .setTitle("后台运行设置")
   .setMessage("为避免应用锁在后台被系统省电功能停止，建议仅为拼图应用锁关闭智能省电或电池优化。\n\n在应用信息的电池或耗电管理中选择「不限制」「允许后台运行」或类似选项；也可在系统电池优化列表中选择不优化。不同手机的名称可能不同。无需关闭整部手机的省电功能。")
   .setNegativeButton("稍后",null)
   .setNeutralButton("电池优化列表"){_,_->openBatterySettings(true)}
   .setPositiveButton("应用信息"){_,_->openBatterySettings(false)}
   .create().apply{show()}
 }
 private fun openBatterySettings(optimizationList:Boolean){
  val details=Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName"))
  val intent=if(optimizationList)Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)else details
  try{startActivity(intent)}
  catch(_:ActivityNotFoundException){
   if(optimizationList)try{startActivity(details);return}catch(_:ActivityNotFoundException){}
   toast("请在手机设置中找到拼图应用锁，调整电池或后台运行设置")
  }
 }
 private fun openPermission(kind:String){
  val intent=if(kind=="usage")Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
   else Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName"))
  try{startActivity(intent)}
  catch(e:ActivityNotFoundException){
   if(kind=="overlay")try{startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION));return}catch(_:ActivityNotFoundException){}
   toast("无法打开系统授权页面")
   root.post{guidePermissions()}
  }
 }

 private fun testPage():View{
  val panel=pagePanel()
  panel.addView(title("测试"))
  panel.addView(section("验证素材"))
  summary=label("");panel.addView(summary)
  listOf("人像","小物").forEachIndexed{i,name->importButtons.add(button(panel,"导入"+name){pickImages(i)})}
  importButtons.add(button(panel,"清空素材"){
   AlertDialog.Builder(this).setMessage("确定清空所有素材？").setNegativeButton("取消",null)
    .setPositiveButton("清空"){_,_->LockService.setEnabled(this,false);stopService(Intent(this,LockService::class.java));materials.clear();refreshMaterials();refreshSettings()}.show()
  })
  importButtons.add(button(panel,"预览验证"){
   try{
    val dialog=Dialog(this)
    dialog.setContentView(ChallengeView(this,materials,{dialog.dismiss();toast("验证通过")},{dialog.dismiss()}))
    dialog.show();dialog.window?.setLayout(-1,-2)
   }catch(e:Exception){toast(e.message?:"无法出题")}
  })
  button(panel,"应用锁运行诊断"){showLockDiagnostic()}
  panel.addView(TestUpdater.card(this),LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(16)})
  refreshMaterials()
  return ScrollView(this).apply{isFillViewport=true;addView(panel)}
 }
 private fun showLockDiagnostic(){
  val last=LockService.lastLockedApp
  val app=last?.let{pkg->runCatching{packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg,0)).toString()}.getOrDefault(pkg)}
  val text=listOf(
   "启用设置："+if(LockService.enabled(this))"开启" else "关闭",
   "后台服务："+if(LockService.isRunning)"运行中" else "未运行",
   "应用使用情况："+if(LockService.hasUsage(this))"已授权" else "未授权",
   "悬浮窗："+if(Settings.canDrawOverlays(this))"已授权" else "未授权",
   "系统电池优化："+if(ignoresBatteryOptimization())"已豁免" else "未豁免（建议检查智能省电）",
   "已选应用："+selected().size,
   "验证素材："+if(Core.ready(materials.tiles()))"就绪" else "不足",
   "最近一次识别的锁定应用："+(app?:"尚未识别"),
   "最近验证窗口截图标记："+LockService.captureDiagnostic,
   "监听状态："+LockService.diagnostic
  ).joinToString("\n")
  AlertDialog.Builder(this).setTitle("应用锁运行诊断").setMessage(text).setPositiveButton("关闭",null).show()
 }
 private fun refreshMaterials(){
  if(!::summary.isInitialized)return
  val t=materials.tiles()
  summary.text="人像碎片 ${t.count{it.category==0}} · 小物 ${t.count{it.category==1}}"
  importButtons.forEach{it.isEnabled=!importBusy}
 }
 private fun pickImages(category:Int){
  val request=100+category
  // Use the platform photo picker, including its Android 11/12 backport.
  val supportsPhotoPicker=Build.VERSION.SDK_INT>=33 ||
   (Build.VERSION.SDK_INT>=30 && SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R)>=2)
  if(supportsPhotoPicker){
   try{
    startActivityForResult(Intent(MediaStore.ACTION_PICK_IMAGES).apply{
     type="image/*"
     putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX,MediaStore.getPickImagesMaxLimit())
    },request)
    return
   }catch(_:ActivityNotFoundException){ /* Older/vendor builds may not expose the picker. */ }
  }
  // Use a gallery app rather than opening a general document browser.
  try{
   startActivityForResult(Intent(Intent.ACTION_PICK).apply{
    setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image/*")
    putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
   },request)
  }catch(_:ActivityNotFoundException){toast("此设备没有可用的图库选择器")}
 }

 private fun selected()=prefs.getStringSet("locked",emptySet())?:emptySet()
 private fun dp(n:Int)=(n*resources.displayMetrics.density+0.5f).toInt()
 private fun rounded(color:Int,radius:Int)=GradientDrawable().apply{setColor(color);cornerRadius=dp(radius).toFloat()}
 private fun pagePanel()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(dp(16),dp(16),dp(16),dp(12))}
 private fun title(t:String)=TextView(this).apply{text=t;textSize=28f;setTypeface(null,Typeface.BOLD);setTextColor(ink);setPadding(0,0,0,dp(12))}
 private fun section(t:String)=TextView(this).apply{text=t;textSize=20f;setTypeface(null,Typeface.BOLD);setTextColor(ink);setPadding(0,dp(16),0,dp(8))}
 private fun label(t:String)=TextView(this).apply{text=t;textSize=15f;setTextColor(muted)}
 private fun newSwitch()=Switch(this).apply{
  showText=false;switchMinWidth=dp(52)
  thumbTintList=ColorStateList.valueOf(Color.WHITE)
  trackTintList=ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked),intArrayOf()),intArrayOf(green,0xff9b9d9b.toInt()))
 }
 private fun button(panel:LinearLayout,t:String,f:()->Unit):Button{
  val b=Button(this).apply{text=t;isAllCaps=false;textSize=16f;setTextColor(ink);background=rounded(Color.WHITE,14);setOnClickListener{f()}}
  panel.addView(b,LinearLayout.LayoutParams(-1,dp(52)).apply{topMargin=dp(4);bottomMargin=dp(4)})
  return b
 }
 private fun toast(t:String)=Toast.makeText(this,t,Toast.LENGTH_SHORT).show()
 override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
  super.onActivityResult(requestCode,resultCode,data)
  if(requestCode !in 100..101||resultCode!=RESULT_OK||data==null||importBusy)return
  val uris=if(data.clipData!=null)(0 until data.clipData!!.itemCount).map{data.clipData!!.getItemAt(it).uri}else listOfNotNull(data.data)
  val category=requestCode-100
  importBusy=true;refreshMaterials()
  Thread{
   var errors=0
   uris.forEach{try{materials.import(it,category)}catch(e:Exception){errors++}}
   runOnUiThread{importBusy=false;refreshMaterials();toast("导入完成，成功 ${uris.size-errors}，失败 $errors")}
  }.start()
 }
}
