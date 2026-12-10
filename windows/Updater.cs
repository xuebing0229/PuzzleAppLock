using System;
using System.Collections;
using System.Collections.Generic;
using System.Diagnostics;
using System.IO;
using System.Linq;
using System.Net.Http;
using System.Net.Http.Headers;
using System.Reflection;
using System.Security.Cryptography;
using System.Text.RegularExpressions;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using System.Windows;
using System.Windows.Controls;
namespace PuzzleAppLock {
 internal sealed class UpdateInfo {
  internal int Build; internal long Size; internal string Hash,Url;
 }
 internal static class Updater {
  const string Manifest="https://raw.githubusercontent.com/xuebing0229/PuzzleAppLock/update-manifest/latest.json";
  const string Api="https://api.github.com/repos/xuebing0229/PuzzleAppLock";
  internal static int CurrentBuild=>Assembly.GetExecutingAssembly().GetName().Version.Build;
  static readonly HttpClient Client=new HttpClient(new HttpClientHandler{AllowAutoRedirect=false}){Timeout=TimeSpan.FromSeconds(45)};
  static bool Allowed(Uri u)=>u.Scheme=="https"&&(u.Host=="api.github.com"||u.Host=="github.com"||u.Host.EndsWith(".githubusercontent.com",StringComparison.OrdinalIgnoreCase));
  static async Task<HttpResponseMessage> Get(string url,long offset=0){
   var uri=new Uri(url);
   for(int i=0;i<6;i++){
    if(!Allowed(uri))throw new InvalidOperationException("更新地址不受信任。");
    using(var req=new HttpRequestMessage(HttpMethod.Get,uri)){
     req.Headers.UserAgent.ParseAdd("PuzzleAppLock-Test-Updater/1");
     req.Headers.CacheControl=new CacheControlHeaderValue{NoCache=true};
     if(offset>0)req.Headers.Range=new RangeHeaderValue(offset,null);
     if(uri.Host=="api.github.com"){
      req.Headers.Accept.ParseAdd("application/vnd.github+json");
      req.Headers.Add("X-GitHub-Api-Version","2022-11-28");
     }
     var res=await Client.SendAsync(req,HttpCompletionOption.ResponseHeadersRead);
     if((int)res.StatusCode>=300&&(int)res.StatusCode<400&&res.Headers.Location!=null){uri=new Uri(uri,res.Headers.Location);res.Dispose();continue;}
     if(!res.IsSuccessStatusCode&&!(offset>0&&(int)res.StatusCode==416)){var status=(int)res.StatusCode;bool limited=res.Headers.TryGetValues("X-RateLimit-Remaining",out var remaining)&&remaining.Contains("0");res.Dispose();throw new InvalidOperationException(limited?"GitHub 查询额度暂时耗尽。":"更新服务返回 HTTP "+status+"，请检查网络连接。");}
     return res;
    }
   }
   throw new InvalidOperationException("更新地址重定向过多。");
  }
  static async Task<UpdateInfo> StaticManifest(){
   using(var r=await Get(Manifest)){
    var json=new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(await r.Content.ReadAsStringAsync());
    if(Convert.ToInt32(json["schema"])!=1||(string)json["channel"]!="test")throw new IOException("更新清单格式错误。");
    int build=Convert.ToInt32(json["build"]);
    var a=(Dictionary<string,object>)json["windows"];
    string tag=(string)a["tag"],hash=(string)a["sha256"];
    var m=Regex.Match(tag,@"^test-windows-b(\d+)-r(\d+)$");
    long size=Convert.ToInt64(a["size_bytes"]);
    if(!m.Success||build<=0||int.Parse(m.Groups[1].Value)!=build||size<=0||size>50*1024*1024||!Regex.IsMatch(hash,@"^[0-9a-fA-F]{64}$"))throw new IOException("更新清单校验失败。");
    string name="PuzzleAppLock-Windows-Setup-"+m.Groups[2].Value+".exe";
    string url="https://github.com/xuebing0229/PuzzleAppLock/releases/download/"+tag+"/"+name;
    if((string)a["name"]!=name||(string)a["download_url"]!=url)throw new IOException("更新下载地址错误。");
    return new UpdateInfo{Build=build,Url=url,Size=size,Hash=hash};
   }
  }
  internal static async Task<UpdateInfo> Check(){
   try{var latest=await StaticManifest();return latest;}
   catch(Exception staticError){
    try{return await CheckApi();}
    catch(Exception apiError){throw new IOException("更新清单和备用接口均不可用："+staticError.Message+"；"+apiError.Message);}
   }
  }
  static async Task<UpdateInfo> CheckApi(){
   using(var r=await Get(Api+"/releases?per_page=100")){
    var data=new JavaScriptSerializer().DeserializeObject(await r.Content.ReadAsStringAsync()) as object[];
    UpdateInfo best=null;
    foreach(var raw in data??new object[0]){
     var release=(Dictionary<string,object>)raw;
     if(Convert.ToBoolean(release["draft"]))continue;
     var m=Regex.Match((string)release["tag_name"],@"^test-windows-b(\d+)-r(\d+)$");
     if(!m.Success||!int.TryParse(m.Groups[1].Value,out int build)||(best!=null&&build<=best.Build))continue;
     var assets=release["assets"] as object[];
     foreach(var a in assets??new object[0]){
      var asset=(Dictionary<string,object>)a;
      if((string)asset["name"]!="PuzzleAppLock-Windows-Setup-"+m.Groups[2].Value+".exe")continue;
      var digest=asset.ContainsKey("digest")?asset["digest"] as string:null;
      if(digest==null||!Regex.IsMatch(digest,@"^sha256:[0-9a-fA-F]{64}$"))continue;
      long size=Convert.ToInt64(asset["size"]);if(size<=0||size>50*1024*1024)continue;
      best=new UpdateInfo{Build=build,Url="https://github.com/xuebing0229/PuzzleAppLock/releases/download/"+release["tag_name"]+"/"+asset["name"],Size=size,Hash=digest.Substring(7)};
     }
    }
    return best;
   }
  }
  static string Target(UpdateInfo info)=>Path.Combine(Materials.Root,"updates","PuzzleAppLock-Setup-"+info.Build+".exe");
  static bool Valid(string path,UpdateInfo info){
   if(!File.Exists(path)||new FileInfo(path).Length!=info.Size)return false;
   using(var input=File.OpenRead(path))using(var sha=SHA256.Create())return BitConverter.ToString(sha.ComputeHash(input)).Replace("-","").Equals(info.Hash,StringComparison.OrdinalIgnoreCase);
  }
  internal static bool Ready(UpdateInfo info)=>Valid(Target(info),info);
  internal static long Partial(UpdateInfo info){var p=Target(info)+".part";return File.Exists(p)?new FileInfo(p).Length:0;}
  internal static async Task<string> Download(UpdateInfo info,Action<long> progress,Func<bool> pause){
   var target=Target(info);var dir=Path.GetDirectoryName(target);Directory.CreateDirectory(dir);
   var part=target+".part";
   if(Valid(target,info)){progress(info.Size);return target;}
   if(File.Exists(target))File.Delete(target);
   foreach(var p in Directory.GetFiles(dir,"PuzzleAppLock-Setup-*"))if(p!=target&&p!=part&&Regex.IsMatch(Path.GetFileName(p),@"^PuzzleAppLock-Setup-\d+\.exe(\.part)?$"))File.Delete(p);
   long offset=Partial(info);if(offset>info.Size){File.Delete(part);offset=0;}
   if(offset<info.Size){
    using(var r=await Get(info.Url,offset)){
     int code=(int)r.StatusCode;
     if(code==416){File.Delete(part);throw new IOException("服务器拒绝当前断点，请重新下载。");}
     bool append=offset>0&&code==206;
     if(append){
      var range=r.Content.Headers.ContentRange;
      if(range==null||range.From!=offset||range.To!=info.Size-1||range.Length!=info.Size){File.Delete(part);throw new IOException("下载断点不匹配，请重新下载。");}
     }else{if(code!=200)throw new IOException("下载响应无效。");offset=0;}
     using(var input=await r.Content.ReadAsStreamAsync())
     using(var output=new FileStream(part,append?FileMode.Append:FileMode.Create,FileAccess.Write,FileShare.None)){
      var buf=new byte[32768];long total=offset;progress(total);
      while(!pause()){
       var read=input.ReadAsync(buf,0,buf.Length);if(await Task.WhenAny(read,Task.Delay(12000))!=read)throw new IOException("下载超时。");
       int n=await read;if(n==0)break;
       total+=n;if(total>info.Size)throw new IOException("更新文件大小不符。");
       await output.WriteAsync(buf,0,n);progress(total);
      }
      if(pause())return null;
      if(total!=info.Size)throw new IOException("更新下载提前结束，已保留断点。");
     }
    }
   }
   if(!Valid(part,info)){if(File.Exists(part))File.Delete(part);throw new IOException("更新包完整性校验失败，请重新下载。");}
   File.Move(part,target);progress(info.Size);return target;
  }
 }
 // Main-window card, with the Guild's single-action update state flow.
 internal sealed class UpdateCard:Border{
  readonly TextBlock version=new TextBlock{Margin=new Thickness(0,6,0,0)};
  readonly TextBlock status=new TextBlock{TextWrapping=TextWrapping.Wrap,Margin=new Thickness(0,10,0,0),Foreground=System.Windows.Media.Brushes.DimGray};
  readonly ProgressBar progress=new ProgressBar{Height=8,Minimum=0,Maximum=100,Margin=new Thickness(0,12,0,0)};
  readonly TextBlock detail=new TextBlock{Margin=new Thickness(0,6,0,0)};
  readonly Button action=new Button{Height=36,Margin=new Thickness(0,16,0,0)};
  readonly Window owner;readonly Action exit;
  UpdateInfo info;bool busy,downloading,paused,ready,pauseRequested;long received;string message="尚未检查";
  internal UpdateCard(Window owner,Action exit){
   this.owner=owner;this.exit=exit;
   CornerRadius=new CornerRadius(12);Padding=new Thickness(16);Margin=new Thickness(0,12,0,0);
   Background=System.Windows.Media.Brushes.White;BorderBrush=System.Windows.Media.Brushes.LightGray;BorderThickness=new Thickness(1);
   var panel=new StackPanel();Child=panel;
   panel.Children.Add(new TextBlock{Text="应用更新",FontSize=20,FontWeight=FontWeights.Bold,Margin=new Thickness(0,0,0,12)});
   panel.Children.Add(new TextBlock{Text="当前：0.1."+Updater.CurrentBuild+" ("+Updater.CurrentBuild+")"});
   panel.Children.Add(version);panel.Children.Add(status);panel.Children.Add(progress);panel.Children.Add(detail);panel.Children.Add(action);
   action.Click+=async(s,e)=>{
    if(downloading){pauseRequested=true;message="正在暂停…";Render();return;}
    if(busy)return;
    if(HasUpdate)await Download();else await Check();
   };
   Loaded+=async(s,e)=>await Check();Render();
  }
  bool HasUpdate=>info!=null&&info.Build>Updater.CurrentBuild;
  static string Bytes(long n)=>n>=1048576?(n/1048576.0).ToString("0.0")+" MB":n>=1024?(n/1024.0).ToString("0")+" KB":n+" B";
  void Render(){
   version.Text=info==null?"最新：尚未获取":"最新：0.1."+info.Build+" ("+info.Build+")";
   status.Text=message;
   progress.Visibility=detail.Visibility=downloading||paused?Visibility.Visible:Visibility.Collapsed;
   progress.Value=info==null?0:Math.Min(100,received*100.0/info.Size);
   detail.Text=progress.Value.ToString("0")+"% · "+Bytes(received)+" / "+Bytes(info?.Size??0);
   action.Content=downloading?(pauseRequested?"正在暂停…":"暂停下载"):busy?"检查中…":HasUpdate?(ready?"安装已下载版本":paused?"继续下载":"下载并自动更新"):"检查更新";
   action.IsEnabled=downloading?!pauseRequested:!busy;
  }
  async Task Check(){
   if(busy)return;busy=true;message="正在检查…";Render();
   try{
    info=await Updater.Check();if(info==null)throw new IOException("尚未找到已发布的测试版");
    ready=HasUpdate&&Updater.Ready(info);received=HasUpdate?(ready?info.Size:Math.Min(info.Size,Updater.Partial(info))):0;
    paused=HasUpdate&&!ready&&received>0;
    message=ready?"更新包已下载，点击安装":paused?"发现未完成下载，可继续下载":HasUpdate?"发现新的测试版":"已经是最新测试版";
   }catch(Exception ex){info=null;ready=paused=false;message="检查失败："+ex.Message;}
   finally{busy=false;Render();}
  }
  async Task Download(){
   if(!HasUpdate||busy)return;
   busy=true;downloading=!ready;paused=pauseRequested=false;message=ready?"正在打开安装页面…":"正在下载新版…";Render();
   try{
    var file=await Updater.Download(info,n=>{received=n;Render();},()=>pauseRequested);
    if(file==null){paused=true;message="已暂停，可继续下载";return;}
    ready=true;message="下载完成，校验通过";
    if(MessageBox.Show(owner,"更新将退出应用锁并打开安装向导，是否继续？","安装更新",MessageBoxButton.YesNo)==MessageBoxResult.Yes){
     Process.Start(new ProcessStartInfo(file){UseShellExecute=true});exit();return;
    }
   }catch(Exception ex){received=Updater.Partial(info);paused=received>0;ready=false;message=paused?"下载中断，已保留断点："+ex.Message:"更新失败："+ex.Message;}
   finally{busy=downloading=pauseRequested=false;Render();}
  }
 }
}
