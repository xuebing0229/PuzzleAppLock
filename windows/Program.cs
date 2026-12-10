using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Windows;
using System.Windows.Controls;
using Microsoft.Win32;
using WinEventHook;
using Forms=System.Windows.Forms;
namespace PuzzleAppLock {
 internal static class Program{
  [STAThread] static void Main(){using(var mutex=new System.Threading.Mutex(true,"PuzzleAppLock.Test",out bool first)){if(!first)return;var app=new Application{ShutdownMode=ShutdownMode.OnExplicitShutdown};app.Run(new MainWindow());}}
 }
 internal sealed class MainWindow:Window{
  [DllImport("user32.dll")]static extern IntPtr GetForegroundWindow();
  [DllImport("user32.dll")]static extern uint GetWindowThreadProcessId(IntPtr h,out uint id);
  [DllImport("user32.dll")]static extern bool ShowWindowAsync(IntPtr h,int command);
  readonly HashSet<string> locked=new HashSet<string>(StringComparer.OrdinalIgnoreCase);
  readonly Dictionary<string,string> apps=new Dictionary<string,string>(StringComparer.OrdinalIgnoreCase);
  readonly ListBox list=new ListBox{Height=220};readonly TextBlock status=new TextBlock{TextWrapping=TextWrapping.Wrap};
  readonly TextBlock counts=new TextBlock();readonly CheckBox enabled=new CheckBox{Content="启用应用锁",Margin=new Thickness(0,8,0,8)};
  readonly WindowEventHook hook=new WindowEventHook(WindowEvent.EVENT_SYSTEM_FOREGROUND);
  readonly Forms.NotifyIcon tray=new Forms.NotifyIcon();Challenge active;string granted;bool exiting;readonly string config=Path.Combine(Materials.Root,"locked.txt");
  public MainWindow(){
   Title="拼图应用锁 · 测试版";Width=480;Height=650;WindowStartupLocation=WindowStartupLocation.CenterScreen;
   Directory.CreateDirectory(Materials.Root);if(File.Exists(config))foreach(var p in File.ReadAllLines(config))locked.Add(p);
   var panel=new StackPanel{Margin=new Thickness(16)};Content=new ScrollViewer{Content=panel,VerticalScrollBarVisibility=ScrollBarVisibility.Auto};
   panel.Children.Add(new TextBlock{Text="验证素材",FontSize=20});panel.Children.Add(counts);
   for(int i=0;i<3;i++){int category=i;Add(panel,"导入"+new[]{"人像","小物","固定素材"}[i],()=>Import(category));}
   Add(panel,"清空素材",()=>{if(MessageBox.Show("确定清空所有素材？","确认",MessageBoxButton.YesNo)==MessageBoxResult.Yes){enabled.IsChecked=false;foreach(var name in Materials.Names){var d=Path.Combine(Materials.Root,name);if(Directory.Exists(d))Directory.Delete(d,true);}RefreshCounts();}});
   Add(panel,"预览验证",()=>{try{new Challenge("验证预览").ShowDialog();}catch(Exception ex){status.Text=ex.Message;}});
   panel.Children.Add(new TextBlock{Text="选择需要锁定的应用",FontSize=20,Margin=new Thickness(0,10,0,0)});
   Add(panel,"刷新运行中的应用",RefreshApps);
   Add(panel,"添加其他 EXE",()=>{var d=new OpenFileDialog{Filter="应用程序|*.exe"};if(d.ShowDialog()==true){apps[d.FileName]=Path.GetFileNameWithoutExtension(d.FileName);RenderApps();}});
   panel.Children.Add(list);panel.Children.Add(enabled);panel.Children.Add(status);
   Add(panel,"检查更新 · "+Updater.CurrentBuild,()=>new UpdateWindow(this,ExitApp).ShowDialog());
   enabled.Checked+=(s,e)=>{if(Materials.Tiles().Count<9||locked.Count==0){enabled.IsChecked=false;status.Text="请先导入至少9个图块并选择应用。";return;}if(!hook.Hooked&&!hook.TryHookGlobal()){enabled.IsChecked=false;status.Text="无法开启窗口监听。";return;}status.Text="应用锁已启用";};
   enabled.Unchecked+=(s,e)=>{granted=null;active?.Close();hook.TryUnhook();status.Text="应用锁已关闭";};
   hook.EventReceived+=(s,e)=>Dispatcher.BeginInvoke(new Action(()=>Foreground(e.WindowHandle)));
   tray.Icon=System.Drawing.SystemIcons.Application;tray.Text="拼图应用锁";tray.Visible=true;
   var menu=new Forms.ContextMenuStrip();menu.Items.Add("打开",null,(s,e)=>{Show();Activate();});menu.Items.Add("暂停",null,(s,e)=>enabled.IsChecked=false);menu.Items.Add("退出",null,(s,e)=>ExitApp());tray.ContextMenuStrip=menu;tray.DoubleClick+=(s,e)=>{Show();Activate();};
   Closing+=(s,e)=>{if(!exiting){e.Cancel=true;Hide();}};RefreshApps();RefreshCounts();
  }
  void ExitApp(){exiting=true;enabled.IsChecked=false;hook.Dispose();tray.Dispose();Application.Current.Shutdown();}
  void Add(Panel p,string text,Action action){var b=new Button{Content=text,Margin=new Thickness(0,3,0,3),Height=32};b.Click+=(s,e)=>action();p.Children.Add(b);}
  void Import(int c){var d=new OpenFileDialog{Multiselect=true,Filter="图片|*.png;*.jpg;*.jpeg;*.bmp"};if(d.ShowDialog()!=true)return;foreach(var path in d.FileNames)try{Materials.Import(path,c);}catch(Exception e){MessageBox.Show(Path.GetFileName(path)+"：导入失败："+e.Message);}RefreshCounts();}
  void RefreshCounts(){var t=Materials.Tiles();counts.Text=$"人像碎片 {t.Count(x=>x.Category==0)} · 小物 {t.Count(x=>x.Category==1)} · 固定素材 {t.Count(x=>x.Category==2)}";}
  void RefreshApps(){foreach(var p in Process.GetProcesses())using(p){try{if(p.Id!=Process.GetCurrentProcess().Id&&p.MainWindowHandle!=IntPtr.Zero){var path=p.MainModule.FileName;apps[path]=p.ProcessName;}}catch{}}foreach(var p in locked)if(!apps.ContainsKey(p))apps[p]=Path.GetFileNameWithoutExtension(p);RenderApps();}
  void RenderApps(){list.Items.Clear();foreach(var a in apps.OrderBy(x=>x.Value)){var path=a.Key;var b=new CheckBox{Content=a.Value,ToolTip=path,IsChecked=locked.Contains(path)};b.Checked+=(s,e)=>{locked.Add(path);Save();};b.Unchecked+=(s,e)=>{locked.Remove(path);Save();if(active!=null&&StringComparer.OrdinalIgnoreCase.Equals(active.Tag,path))active.Close();};list.Items.Add(b);}}
  void Save()=>File.WriteAllLines(config,locked);
  void Foreground(IntPtr h){
   if(enabled.IsChecked!=true||h==IntPtr.Zero||h!=GetForegroundWindow())return;
   GetWindowThreadProcessId(h,out uint id);if(id==0||id==Process.GetCurrentProcess().Id)return;
   string path;try{using(var p=Process.GetProcessById((int)id))path=p.MainModule.FileName;}catch{active?.Close();granted=null;return;}
   if(!StringComparer.OrdinalIgnoreCase.Equals(granted,path))granted=null;
   if(active!=null){if(StringComparer.OrdinalIgnoreCase.Equals(active.Tag,path)){active.Activate();return;}active.Close();}
   if(!locked.Contains(path)||granted!=null)return;
   try{var challenge=new Challenge("应用验证 · "+Path.GetFileNameWithoutExtension(path)){Tag=path};active=challenge;challenge.Closed+=(s,e)=>{if(active!=challenge)return;active=null;if(challenge.Passed)granted=path;else if(enabled.IsChecked==true&&locked.Contains(path)&&GetForegroundWindow()==h)ShowWindowAsync(h,6);};challenge.Show();challenge.Activate();}
   catch(Exception ex){enabled.IsChecked=false;status.Text="验证窗口异常，已暂停："+ex.Message;}
  }
 }
}
